package com.example.adb

import android.content.Context
import android.util.Base64
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.conscrypt.Conscrypt
import java.io.ByteArrayInputStream
import java.io.File
import java.math.BigInteger
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Security
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAKeyGenParameterSpec
import java.util.Date
import javax.crypto.Cipher
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/**
 * Manages the persistent RSA-2048 keypair, X.509 certificate, ADB public-key wire encoding,
 * and Conscrypt TLS 1.3 SSLContext used for Wireless Debugging pairing & connections.
 */
class AdbKeyManager(private val context: Context) {

    private val privateKeyFile = File(context.filesDir, "shellbridge_adb.pk8")
    private val certFile = File(context.filesDir, "shellbridge_adb.der")

    @Volatile
    private var cachedPrivateKey: PrivateKey? = null

    @Volatile
    private var cachedCert: X509Certificate? = null

    companion object {
        private const val KEY_SIZE_BITS = 2048
        private const val KEY_WORDS = KEY_SIZE_BITS / 32 // 64
        private const val KEY_BYTES = KEY_SIZE_BITS / 8  // 256
        private const val ADB_RSA_STRUCT_BYTES = 4 + 4 + KEY_BYTES + KEY_BYTES + 4 // 524 bytes
        private const val ADB_USER_LABEL = "MizzxPRIME@android"

        // ASN.1 DigestInfo prefix for SHA-1 (RFC 3447) used by ADB AUTH_SIGNATURE
        private val SHA1_DIGEST_INFO_PREFIX = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
        )

        @Volatile
        private var providersInitialized = false

        fun ensureProviders() {
            if (!providersInitialized) {
                synchronized(this) {
                    if (!providersInitialized) {
                        if (Security.getProvider("BC") == null) {
                            Security.addProvider(BouncyCastleProvider())
                        }
                        if (Security.getProvider("Conscrypt") == null) {
                            Security.insertProviderAt(Conscrypt.newProvider(), 1)
                        }
                        providersInitialized = true
                    }
                }
            }
        }
    }

    init {
        ensureProviders()
    }

    @Synchronized
    fun getOrCreateIdentity(): Pair<PrivateKey, X509Certificate> {
        val existingKey = cachedPrivateKey
        val existingCert = cachedCert
        if (existingKey != null && existingCert != null) {
            return existingKey to existingCert
        }

        if (privateKeyFile.exists() && certFile.exists()) {
            try {
                val keyBytes = privateKeyFile.readBytes()
                val kf = KeyFactory.getInstance("RSA")
                val privKey = kf.generatePrivate(PKCS8EncodedKeySpec(keyBytes))
                val cf = CertificateFactory.getInstance("X.509")
                val cert = cf.generateCertificate(ByteArrayInputStream(certFile.readBytes())) as X509Certificate
                cachedPrivateKey = privKey
                cachedCert = cert
                return privKey to cert
            } catch (_: Exception) {
                // Regenerate corrupted key files
            }
        }

        val keyPairGenerator = KeyPairGenerator.getInstance("RSA")
        keyPairGenerator.initialize(
            RSAKeyGenParameterSpec(KEY_SIZE_BITS, RSAKeyGenParameterSpec.F4),
            SecureRandom()
        )
        val keyPair: KeyPair = keyPairGenerator.generateKeyPair()
        val cert = buildSelfSignedCertificate(keyPair)

        privateKeyFile.writeBytes(keyPair.private.encoded)
        certFile.writeBytes(cert.encoded)

        cachedPrivateKey = keyPair.private
        cachedCert = cert
        return keyPair.private to cert
    }

    private fun buildSelfSignedCertificate(keyPair: KeyPair): X509Certificate {
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 60_000L)
        val notAfter = Date(now + 10L * 365L * 24L * 60L * 60L * 1000L)
        val subject = X500Name("CN=Mizzx PRIME, O=Android, C=ID")
        val serial = BigInteger(64, SecureRandom()).abs().max(BigInteger.ONE)

        val builder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .build(keyPair.private)
        val holder = builder.build(signer)
        return JcaX509CertificateConverter().getCertificate(holder)
    }

    /**
     * Encodes the RSA public key in AOSP RSAPublicKey wire format, Base64-encoded,
     * followed by " ShellBridge@android\0".
     */
    fun getAdbPublicKeyPayload(): ByteArray {
        val (_, cert) = getOrCreateIdentity()
        val pubKey = cert.publicKey as RSAPublicKey
        val structBytes = encodeAdbRsaPublicKey(pubKey)
        val b64 = Base64.encodeToString(structBytes, Base64.NO_WRAP)
        return ("$b64 $ADB_USER_LABEL\u0000").toByteArray(Charsets.UTF_8)
    }

    fun encodeAdbRsaPublicKey(publicKey: RSAPublicKey): ByteArray {
        val n = publicKey.modulus
        val r = BigInteger.valueOf(2).pow(32)
        val rSquared = BigInteger.valueOf(2).pow(KEY_SIZE_BITS * 2)
        val rr = rSquared.mod(n)
        // n0inv = - (N^-1 mod 2^32) mod 2^32
        val n0inv = n.modInverse(r).negate().mod(r).toLong().toInt()

        val buffer = ByteBuffer.allocate(ADB_RSA_STRUCT_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(KEY_WORDS)
        buffer.putInt(n0inv)
        buffer.put(toLittleEndianUnsigned(n, KEY_BYTES))
        buffer.put(toLittleEndianUnsigned(rr, KEY_BYTES))
        buffer.putInt(publicKey.publicExponent.toInt())
        return buffer.array()
    }

    private fun toLittleEndianUnsigned(value: BigInteger, size: Int): ByteArray {
        val bigEndian = value.toByteArray()
        val out = ByteArray(size)
        // Copy from least-significant end of bigEndian into out[0..size-1]
        var srcIdx = bigEndian.size - 1
        var dstIdx = 0
        while (srcIdx >= 0 && dstIdx < size) {
            out[dstIdx++] = bigEndian[srcIdx--]
        }
        return out
    }

    /**
     * Signs a 20-byte ADB AUTH token using PKCS#1 v1.5 RSA signature with SHA-1 DigestInfo prefix.
     */
    fun signAuthToken(token: ByteArray): ByteArray {
        val (privKey, _) = getOrCreateIdentity()
        val digestInfo = ByteArray(SHA1_DIGEST_INFO_PREFIX.size + token.size)
        System.arraycopy(SHA1_DIGEST_INFO_PREFIX, 0, digestInfo, 0, SHA1_DIGEST_INFO_PREFIX.size)
        System.arraycopy(token, 0, digestInfo, SHA1_DIGEST_INFO_PREFIX.size, token.size)

        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, privKey)
        return cipher.doFinal(digestInfo)
    }

    fun getCertificateFingerprint(): String {
        val (_, cert) = getOrCreateIdentity()
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.take(12).joinToString(":") { "%02X".format(it) }
    }

    fun createTlsContext(): SSLContext {
        ensureProviders()
        val (privateKey, cert) = getOrCreateIdentity()

        val keyManager = object : X509ExtendedKeyManager() {
            private val alias = "shellbridge-adb"
            override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> =
                arrayOf(alias)

            override fun chooseClientAlias(
                keyType: Array<out String>?,
                issuers: Array<out Principal>?,
                socket: Socket?
            ): String = alias

            override fun chooseEngineClientAlias(
                keyType: Array<out String>?,
                issuers: Array<out Principal>?,
                engine: SSLEngine?
            ): String = alias

            override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
            override fun chooseServerAlias(
                keyType: String?,
                issuers: Array<out Principal>?,
                socket: Socket?
            ): String? = null

            override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(cert)
            override fun getPrivateKey(alias: String?): PrivateKey = privateKey
        }

        val trustAllLocalAdb = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        val sslContext = SSLContext.getInstance("TLSv1.3", Conscrypt.newProvider())
        sslContext.init(arrayOf<KeyManager>(keyManager), arrayOf<TrustManager>(trustAllLocalAdb), SecureRandom())
        return sslContext
    }

    @Synchronized
    fun resetIdentity() {
        cachedPrivateKey = null
        cachedCert = null
        if (privateKeyFile.exists()) privateKeyFile.delete()
        if (certFile.exists()) certFile.delete()
        getOrCreateIdentity()
    }
}
