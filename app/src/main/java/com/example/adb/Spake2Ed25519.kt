package com.example.adb

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * BoringSSL-compatible SPAKE2 over Edwards25519 (spake25519.cc) for Android 11+
 * Wireless Debugging pairing (`adb pair`).
 *
 * Uses client role ("adb pair client\0") and server role ("adb pair server\0")
 * with BoringSSL's fixed group blinding points kM and kN.
 */
class Spake2Ed25519(
    password: ByteArray,
    private val myName: ByteArray = CLIENT_NAME,
    private val theirName: ByteArray = SERVER_NAME,
    randomScalarSeed: ByteArray? = null
) {

    companion object {
        val CLIENT_NAME = "adb pair client\u0000".toByteArray(Charsets.UTF_8)
        val SERVER_NAME = "adb pair server\u0000".toByteArray(Charsets.UTF_8)
        private val HKDF_INFO = "adb pairing_auth aes-128-gcm key".toByteArray(Charsets.UTF_8)

        // Edwards25519 field prime p = 2^255 - 19
        private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))

        // Group order L = 2^252 + 27742317777372353535851937790883648493
        private val L: BigInteger = BigInteger.ONE.shiftLeft(252)
            .add(BigInteger("27742317777372353535851937790883648493"))

        // Curve constant d = -121665 / 121666 mod p
        private val D: BigInteger = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(P))
            .mod(P)

        // sqrt(-1) mod p = 2^((p-1)/4) mod p
        private val SQRT_M1: BigInteger = BigInteger.valueOf(2)
            .modPow(P.subtract(BigInteger.ONE).shiftRight(2), P)

        // RFC 8032 base point B
        private val BASE_Y: BigInteger = BigInteger.valueOf(4)
            .multiply(BigInteger.valueOf(5).modInverse(P))
            .mod(P)
        private val BASE_X: BigInteger = recoverX(BASE_Y, 0)
            ?: error("Invalid Edwards25519 base point")
        private val B = EdwardsPoint.fromAffine(BASE_X, BASE_Y)

        // BoringSSL kM and kN compressed 32-byte little-endian Edwards25519 points
        private val KM_BYTES = hexToBytes("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")
        private val KN_BYTES = hexToBytes("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778")

        private val M_POINT = decodePoint(KM_BYTES) ?: error("Invalid kM point")
        private val N_POINT = decodePoint(KN_BYTES) ?: error("Invalid kN point")

        fun hexToBytes(hex: String): ByteArray {
            val out = ByteArray(hex.length / 2)
            for (i in out.indices) {
                out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            return out
        }

        private fun recoverX(y: BigInteger, xSign: Int): BigInteger? {
            if (y >= P) return null
            val y2 = y.multiply(y).mod(P)
            val u = y2.subtract(BigInteger.ONE).mod(P)
            val v = D.multiply(y2).add(BigInteger.ONE).mod(P)
            if (v == BigInteger.ZERO) return null
            val v3 = v.pow(3).mod(P)
            val v7 = v3.multiply(v3).multiply(v).mod(P)
            val uv7 = u.multiply(v7).mod(P)
            val exp = P.subtract(BigInteger.valueOf(5)).shiftRight(3)
            var x = u.multiply(v3).multiply(uv7.modPow(exp, P)).mod(P)

            val vx2 = v.multiply(x).multiply(x).mod(P)
            if (vx2 != u) {
                if (vx2 == u.negate().mod(P)) {
                    x = x.multiply(SQRT_M1).mod(P)
                } else {
                    return null
                }
            }
            if (x == BigInteger.ZERO && xSign != 0) return null
            if (x.testBit(0) != (xSign != 0)) {
                x = P.subtract(x)
            }
            return x
        }

        fun decodePoint(encoded: ByteArray): EdwardsPoint? {
            if (encoded.size != 32) return null
            val copy = encoded.copyOf()
            val xSign = (copy[31].toInt() ushr 7) and 1
            copy[31] = (copy[31].toInt() and 0x7F).toByte()
            val y = fromLittleEndian(copy)
            val x = recoverX(y, xSign) ?: return null
            return EdwardsPoint.fromAffine(x, y)
        }

        private fun fromLittleEndian(bytes: ByteArray): BigInteger {
            val bigEndian = ByteArray(bytes.size + 1)
            for (i in bytes.indices) {
                bigEndian[bytes.size - i] = bytes[i]
            }
            return BigInteger(1, bigEndian)
        }

        private fun toLittleEndian32(value: BigInteger): ByteArray {
            val out = ByteArray(32)
            val be = value.mod(P).toByteArray()
            var src = be.size - 1
            var dst = 0
            while (src >= 0 && dst < 32) {
                out[dst++] = be[src--]
            }
            return out
        }

        private fun reduceScalarModL(littleEndian64: ByteArray): BigInteger {
            return fromLittleEndian(littleEndian64).mod(L)
        }

        /**
         * Derives a 16-byte AES-128-GCM key from SPAKE2 output using HKDF-SHA256.
         */
        fun deriveAes128Key(spake2KeyMaterial: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            // HKDF-Extract(salt = zero 32 bytes, ikm = spake2KeyMaterial)
            mac.init(SecretKeySpec(ByteArray(32), "HmacSHA256"))
            val prk = mac.doFinal(spake2KeyMaterial)
            // HKDF-Expand(prk, info = HKDF_INFO, L = 16)
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(HKDF_INFO)
            mac.update(0x01.toByte())
            return mac.doFinal().copyOf(16)
        }
    }

    data class EdwardsPoint(
        val x: BigInteger,
        val y: BigInteger,
        val z: BigInteger,
        val t: BigInteger
    ) {
        companion object {
            val IDENTITY = EdwardsPoint(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

            fun fromAffine(x: BigInteger, y: BigInteger): EdwardsPoint {
                return EdwardsPoint(x.mod(P), y.mod(P), BigInteger.ONE, x.multiply(y).mod(P))
            }
        }

        fun negate(): EdwardsPoint = EdwardsPoint(P.subtract(x).mod(P), y, z, P.subtract(t).mod(P))

        fun add(other: EdwardsPoint): EdwardsPoint {
            val a = y.subtract(x).multiply(other.y.subtract(other.x)).mod(P)
            val b = y.add(x).multiply(other.y.add(other.x)).mod(P)
            val c = t.multiply(BigInteger.valueOf(2)).multiply(D).multiply(other.t).mod(P)
            val d = z.multiply(BigInteger.valueOf(2)).multiply(other.z).mod(P)
            val e = b.subtract(a).mod(P)
            val f = d.subtract(c).mod(P)
            val g = d.add(c).mod(P)
            val h = b.add(a).mod(P)
            return EdwardsPoint(
                x = e.multiply(f).mod(P),
                y = g.multiply(h).mod(P),
                z = f.multiply(g).mod(P),
                t = e.multiply(h).mod(P)
            )
        }

        fun multiply(scalar: BigInteger): EdwardsPoint {
            var result = IDENTITY
            var addend = this
            val bits = scalar.bitLength()
            for (i in 0 until bits) {
                if (scalar.testBit(i)) {
                    result = result.add(addend)
                }
                addend = addend.add(addend)
            }
            return result
        }

        fun encode(): ByteArray {
            val zInv = z.modInverse(P)
            val ax = x.multiply(zInv).mod(P)
            val ay = y.multiply(zInv).mod(P)
            val out = toLittleEndian32(ay)
            if (ax.testBit(0)) {
                out[31] = (out[31].toInt() or 0x80).toByte()
            }
            return out
        }
    }

    private val passwordScalarBytes: ByteArray
    private val passwordScalar: BigInteger
    private val privateScalar: BigInteger
    private val myMsg: ByteArray

    init {
        val sha512 = MessageDigest.getInstance("SHA-512")
        val pwdHash = sha512.digest(password)
        passwordScalar = reduceScalarModL(pwdHash)
        passwordScalarBytes = toLittleEndian32(passwordScalar)

        val privBytes = (randomScalarSeed?.copyOf(32) ?: ByteArray(32).also { SecureRandom().nextBytes(it) })
        privBytes[0] = (privBytes[0].toInt() and 248).toByte()
        privBytes[31] = (privBytes[31].toInt() and 63).toByte()
        privBytes[31] = (privBytes[31].toInt() or 64).toByte()
        privateScalar = fromLittleEndian(privBytes)

        // Alice (client) computes X = x*B + w*M
        val xB = B.multiply(privateScalar)
        val wM = M_POINT.multiply(passwordScalar)
        myMsg = xB.add(wM).encode()
    }

    fun generateMessage(): ByteArray = myMsg.copyOf()

    /**
     * Processes the server's 32-byte SPAKE2 message and returns the 64-byte shared secret
     * (SHA-512 transcript digest).
     */
    fun processMessage(theirMsg: ByteArray): ByteArray {
        require(theirMsg.size == 32) { "Pesan SPAKE2 harus 32 byte, diterima ${theirMsg.size}" }
        val yPoint = decodePoint(theirMsg)
            ?: throw IllegalArgumentException("Titik kurva SPAKE2 dari perangkat tidak valid")

        // K = x * (Y - w * N)
        val wN = N_POINT.multiply(passwordScalar)
        val yMinusWN = yPoint.add(wN.negate())
        val kBytes = yMinusWN.multiply(privateScalar).encode()

        // BoringSSL spake25519 transcript hash:
        // SHA-512(len64(aliceName)||aliceName || len64(bobName)||bobName || len64(msgA)||msgA || len64(msgB)||msgB || len64(K)||K || len64(w)||w)
        val sha512 = MessageDigest.getInstance("SHA-512")
        fun updateWithLengthPrefix(data: ByteArray) {
            val lenBuf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            lenBuf.putLong(data.size.toLong())
            sha512.update(lenBuf.array())
            sha512.update(data)
        }

        updateWithLengthPrefix(myName)
        updateWithLengthPrefix(theirName)
        updateWithLengthPrefix(myMsg)
        updateWithLengthPrefix(theirMsg)
        updateWithLengthPrefix(kBytes)
        updateWithLengthPrefix(passwordScalarBytes)
        return sha512.digest()
    }
}
