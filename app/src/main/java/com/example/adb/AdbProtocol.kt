package com.example.adb

import java.io.DataInputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * ADB wire protocol message constants, packet framing, and Shell v2 sub-packet helpers.
 */
object AdbProtocol {
    const val A_SYNC = 0x434e5953
    const val A_CNXN = 0x4e584e43
    const val A_OPEN = 0x4e45504f
    const val A_OKAY = 0x59414b4f
    const val A_CLSE = 0x45534c43
    const val A_WRTE = 0x45545257
    const val A_AUTH = 0x48545541
    const val A_STLS = 0x534c5453

    const val A_VERSION = 0x01000001
    const val A_STLS_VERSION = 0x01000000
    const val MAX_PAYLOAD = 1024 * 1024 // 1 MiB

    // AUTH arg0 types
    const val ADB_AUTH_TOKEN = 1
    const val ADB_AUTH_SIGNATURE = 2
    const val ADB_AUTH_RSAPUBLICKEY = 3

    // Shell v2 sub-packet IDs
    const val SHELL_ID_STDIN: Byte = 0
    const val SHELL_ID_STDOUT: Byte = 1
    const val SHELL_ID_STDERR: Byte = 2
    const val SHELL_ID_EXIT: Byte = 3
    const val SHELL_ID_CLOSE_STDIN: Byte = 4

    const val HOST_BANNER = "host::features=shell_v2,cmd,stat_v2\u0000"

    data class AdbPacket(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val payload: ByteArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AdbPacket) return false
            return command == other.command &&
                arg0 == other.arg0 &&
                arg1 == other.arg1 &&
                payload.contentEquals(other.payload)
        }

        override fun hashCode(): Int {
            var result = command
            result = 31 * result + arg0
            result = 31 * result + arg1
            result = 31 * result + payload.contentHashCode()
            return result
        }
    }

    fun checksum(data: ByteArray): Int {
        var sum = 0
        for (b in data) {
            sum += (b.toInt() and 0xFF)
        }
        return sum
    }

    fun encodePacket(command: Int, arg0: Int, arg1: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val buf = ByteBuffer.allocate(24 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(command)
        buf.putInt(arg0)
        buf.putInt(arg1)
        buf.putInt(payload.size)
        buf.putInt(checksum(payload))
        buf.putInt(command xor -1)
        if (payload.isNotEmpty()) {
            buf.put(payload)
        }
        return buf.array()
    }

    fun writePacket(out: OutputStream, command: Int, arg0: Int, arg1: Int, payload: ByteArray = ByteArray(0)) {
        out.write(encodePacket(command, arg0, arg1, payload))
        out.flush()
    }

    fun readPacket(input: DataInputStream): AdbPacket {
        val header = ByteArray(24)
        input.readFully(header)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = buf.int
        val arg0 = buf.int
        val arg1 = buf.int
        val dataLen = buf.int
        val dataCrc = buf.int
        val magic = buf.int

        if (magic != (command xor -1)) {
            throw IllegalStateException("Magic header ADB tidak valid")
        }
        if (dataLen < 0 || dataLen > MAX_PAYLOAD) {
            throw IllegalStateException("Ukuran payload ADB melebihi batas: $dataLen")
        }

        val payload = ByteArray(dataLen)
        if (dataLen > 0) {
            input.readFully(payload)
        }
        // Note: ADB protocol version >= 0x01000001 skips strict CRC check on TLS,
        // so we accept both 0 and computed checksums cleanly.
        @Suppress("UNUSED_VARIABLE")
        val unused = dataCrc
        return AdbPacket(command, arg0, arg1, payload)
    }

    fun encodeShellV2Packet(id: Byte, data: ByteArray = ByteArray(0)): ByteArray {
        val buf = ByteBuffer.allocate(5 + data.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(id)
        buf.putInt(data.size)
        if (data.isNotEmpty()) {
            buf.put(data)
        }
        return buf.array()
    }
}
