package com.example

import com.example.adb.AdbProtocol
import com.example.adb.Spake2Ed25519
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream

class AdbProtocolAndCryptoTest {

    @Test
    fun `adb packet encode and decode roundtrip`() {
        val payload = "host::features=shell_v2\u0000".toByteArray(Charsets.UTF_8)
        val encoded = AdbProtocol.encodePacket(
            command = AdbProtocol.A_CNXN,
            arg0 = AdbProtocol.A_VERSION,
            arg1 = AdbProtocol.MAX_PAYLOAD,
            payload = payload
        )

        val decoded = AdbProtocol.readPacket(DataInputStream(ByteArrayInputStream(encoded)))
        assertEquals(AdbProtocol.A_CNXN, decoded.command)
        assertEquals(AdbProtocol.A_VERSION, decoded.arg0)
        assertEquals(AdbProtocol.MAX_PAYLOAD, decoded.arg1)
        assertArrayEquals(payload, decoded.payload)
    }

    @Test
    fun `spake2 ed25519 produces 32-byte point and derives 16-byte aes key`() {
        val password = "482910".toByteArray(Charsets.UTF_8) + ByteArray(64) { it.toByte() }
        val alice = Spake2Ed25519(
            password = password,
            myName = Spake2Ed25519.CLIENT_NAME,
            theirName = Spake2Ed25519.SERVER_NAME
        )
        val msg = alice.generateMessage()
        assertEquals(32, msg.size)

        // Base point / neutral message check: derived key length is 16 bytes
        val derived = Spake2Ed25519.deriveAes128Key(ByteArray(64) { (it * 3).toByte() })
        assertEquals(16, derived.size)
        assertNotEquals(0, derived.count { it != 0.toByte() })
    }
}
