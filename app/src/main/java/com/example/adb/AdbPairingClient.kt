package com.example.adb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.conscrypt.Conscrypt
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket

/**
 * Implements Android 11+ ADB Wireless Pairing (`_adb-tls-pairing._tcp`):
 * TLS 1.3 handshake -> exportKeyingMaterial("adb-label\0") -> SPAKE2-Ed25519 -> AES-128-GCM PeerInfo exchange.
 */
class AdbPairingClient(private val keyManager: AdbKeyManager) {

    sealed class PairingResult {
        data class Success(val peerGuid: String) : PairingResult()
        data class Failure(val reason: String) : PairingResult()
    }

    companion object {
        private const val PROTOCOL_VERSION: Byte = 1
        private const val TYPE_SPAKE2_MSG: Byte = 0
        private const val TYPE_PEER_INFO: Byte = 1

        private const val PEER_INFO_SIZE = 8192
        private const val PEER_TYPE_ADB_RSA_PUB_KEY: Byte = 0
        private const val GCM_TAG_BITS = 128
        private const val TLS_EXPORT_LABEL = "adb-label\u0000"
        private const val TLS_EXPORT_LEN = 64
        private const val CONNECT_TIMEOUT_MS = 8000
    }

    suspend fun pair(host: String, port: Int, pairingCode: String): PairingResult = withContext(Dispatchers.IO) {
        val cleanCode = pairingCode.trim()
        if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
            return@withContext PairingResult.Failure("Kode pairing harus berupa 6 digit angka")
        }

        var sslSocket: SSLSocket? = null
        try {
            val sslContext = keyManager.createTlsContext()
            val rawSocket = sslContext.socketFactory.createSocket() as SSLSocket
            rawSocket.soTimeout = 15_000
            rawSocket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            rawSocket.enabledProtocols = rawSocket.supportedProtocols
                .filter { it == "TLSv1.3" || it == "TLSv1.2" }
                .toTypedArray()
            rawSocket.startHandshake()
            sslSocket = rawSocket

            val keyingMaterial = Conscrypt.exportKeyingMaterial(
                rawSocket,
                TLS_EXPORT_LABEL,
                null,
                TLS_EXPORT_LEN
            ) ?: return@withContext PairingResult.Failure("Gagal mengekspor TLS keying material dari sesi pairing")

            val codeBytes = cleanCode.toByteArray(Charsets.UTF_8)
            val password = ByteArray(codeBytes.size + keyingMaterial.size)
            System.arraycopy(codeBytes, 0, password, 0, codeBytes.size)
            System.arraycopy(keyingMaterial, 0, password, codeBytes.size, keyingMaterial.size)

            val spake2 = Spake2Ed25519(password)
            val ourSpakeMsg = spake2.generateMessage()

            val output = DataOutputStream(rawSocket.outputStream)
            val input = DataInputStream(rawSocket.inputStream)

            // 1. Exchange SPAKE2 messages
            writePacket(output, TYPE_SPAKE2_MSG, ourSpakeMsg)
            val (peerType, theirSpakeMsg) = readPacket(input)
            if (peerType != TYPE_SPAKE2_MSG) {
                return@withContext PairingResult.Failure("Protokol tidak sesuai: mengharapkan SPAKE2_MSG")
            }

            val sharedSecret = spake2.processMessage(theirSpakeMsg)
            val aesKey = Spake2Ed25519.deriveAes128Key(sharedSecret)
            val aesKeySpec = SecretKeySpec(aesKey, "AES")

            // 2. Build PeerInfo (8192 bytes) containing ADB RSA public key
            val peerInfoOut = ByteArray(PEER_INFO_SIZE)
            peerInfoOut[0] = PEER_TYPE_ADB_RSA_PUB_KEY
            val pubKeyBytes = keyManager.getAdbPublicKeyPayload()
            val copyLen = minOf(pubKeyBytes.size, PEER_INFO_SIZE - 1)
            System.arraycopy(pubKeyBytes, 0, peerInfoOut, 1, copyLen)

            // Encrypt with AES-128-GCM (sequence nonce 0)
            val encryptedPeerInfo = encryptGcm(aesKeySpec, sequence = 0L, plaintext = peerInfoOut)
            writePacket(output, TYPE_PEER_INFO, encryptedPeerInfo)

            // 3. Receive & decrypt server's PeerInfo
            val (infoType, encryptedServerPeerInfo) = readPacket(input)
            if (infoType != TYPE_PEER_INFO) {
                return@withContext PairingResult.Failure("Protokol tidak sesuai: mengharapkan PEER_INFO")
            }

            val decryptedServerInfo = try {
                decryptGcm(aesKeySpec, sequence = 0L, ciphertext = encryptedServerPeerInfo)
            } catch (e: Exception) {
                return@withContext PairingResult.Failure("Kode pairing salah atau otentikasi GCM gagal")
            }

            val guidOrKey = extractPeerDescriptor(decryptedServerInfo)
            PairingResult.Success(guidOrKey)
        } catch (e: Exception) {
            PairingResult.Failure(e.message ?: "Gagal melakukan pairing nirkabel")
        } finally {
            try {
                sslSocket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun writePacket(out: DataOutputStream, type: Byte, payload: ByteArray) {
        val header = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
        header.put(PROTOCOL_VERSION)
        header.put(type)
        header.putInt(payload.size)
        out.write(header.array())
        out.write(payload)
        out.flush()
    }

    private fun readPacket(input: DataInputStream): Pair<Byte, ByteArray> {
        val headerBytes = ByteArray(6)
        input.readFully(headerBytes)
        val buf = ByteBuffer.wrap(headerBytes).order(ByteOrder.BIG_ENDIAN)
        val version = buf.get()
        if (version != PROTOCOL_VERSION) {
            throw IllegalStateException("Versi paket pairing tidak didukung: $version")
        }
        val type = buf.get()
        val payloadLen = buf.int
        if (payloadLen < 0 || payloadLen > 65536) {
            throw IllegalStateException("Ukuran payload pairing tidak valid: $payloadLen")
        }
        val payload = ByteArray(payloadLen)
        input.readFully(payload)
        return type to payload
    }

    private fun buildNonce(sequence: Long): ByteArray {
        val nonce = ByteArray(12)
        val buf = ByteBuffer.wrap(nonce).order(ByteOrder.LITTLE_ENDIAN)
        buf.putLong(sequence)
        return nonce
    }

    private fun encryptGcm(key: SecretKeySpec, sequence: Long, plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, buildNonce(sequence)))
        return cipher.doFinal(plaintext)
    }

    private fun decryptGcm(key: SecretKeySpec, sequence: Long, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, buildNonce(sequence)))
        return cipher.doFinal(ciphertext)
    }

    private fun extractPeerDescriptor(peerInfo: ByteArray): String {
        if (peerInfo.isEmpty()) return "Perangkat Terpercaya"
        val raw = peerInfo.copyOfRange(1, peerInfo.size)
        val zeroIdx = raw.indexOf(0.toByte())
        val slice = if (zeroIdx >= 0) raw.copyOf(zeroIdx) else raw
        val decoded = String(slice, Charsets.UTF_8).trim()
        return decoded.ifEmpty { "Perangkat Android Terpercaya" }
    }
}
