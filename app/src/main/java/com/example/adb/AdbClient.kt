package com.example.adb

import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket

sealed class AdbConnectionState {
    data object Disconnected : AdbConnectionState()
    data class Connecting(val host: String, val port: Int) : AdbConnectionState()
    data class Connected(
        val host: String,
        val port: Int,
        val isTls: Boolean,
        val deviceBanner: String,
        val supportsShellV2: Boolean,
        val deviceModel: String = "",
        val androidVersion: String = ""
    ) : AdbConnectionState()
    data class Error(val message: String) : AdbConnectionState()
}

sealed class ShellStreamEvent {
    data class Stdout(val text: String) : ShellStreamEvent()
    data class Stderr(val text: String) : ShellStreamEvent()
    data class Info(val text: String) : ShellStreamEvent()
    data class Completed(val exitCode: Int) : ShellStreamEvent()
}

/**
 * Full-duplex multiplexed ADB client supporting Android 11+ Wireless Debugging (STLS -> TLS 1.3)
 * and legacy TCP/IP ADB (AUTH signature / pubkey), with Shell v2 streaming and .sh script execution.
 */
class AdbClient(private val keyManager: AdbKeyManager) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow<AdbConnectionState>(AdbConnectionState.Disconnected)
    val connectionState: StateFlow<AdbConnectionState> = _connectionState.asStateFlow()

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var outputStream: OutputStream? = null

    @Volatile
    private var readerJob: Job? = null

    private val writeLock = Any()
    private val nextLocalId = AtomicInteger(1)

    private data class StreamSession(
        val localId: Int,
        val openedDeferred: CompletableDeferred<Int> = CompletableDeferred(),
        val incoming: Channel<StreamPacket> = Channel(Channel.UNLIMITED)
    )

    private sealed class StreamPacket {
        data class Data(val bytes: ByteArray) : StreamPacket()
        data object Closed : StreamPacket()
    }

    private val activeStreams = ConcurrentHashMap<Int, StreamSession>()

    suspend fun connect(host: String, port: Int): Result<AdbConnectionState.Connected> = withContext(Dispatchers.IO) {
        disconnect()
        _connectionState.value = AdbConnectionState.Connecting(host, port)

        try {
            val rawSocket = Socket()
            rawSocket.tcpNoDelay = true
            rawSocket.soTimeout = 15_000
            rawSocket.connect(InetSocketAddress(host, port), 8000)

            var activeSocket: Socket = rawSocket
            var input = DataInputStream(activeSocket.getInputStream())
            var output = activeSocket.getOutputStream()
            var isTls = false
            var sentPubKey = false

            // Initiate CNXN handshake
            AdbProtocol.writePacket(
                output,
                AdbProtocol.A_CNXN,
                AdbProtocol.A_VERSION,
                AdbProtocol.MAX_PAYLOAD,
                AdbProtocol.HOST_BANNER.toByteArray(Charsets.UTF_8)
            )

            var deviceBanner = ""
            while (true) {
                val packet = AdbProtocol.readPacket(input)
                when (packet.command) {
                    AdbProtocol.A_STLS -> {
                        // Acknowledge STLS and upgrade raw socket to TLS 1.3
                        AdbProtocol.writePacket(
                            output,
                            AdbProtocol.A_STLS,
                            AdbProtocol.A_STLS_VERSION,
                            0
                        )
                        val sslContext = keyManager.createTlsContext()
                        val sslSocket = sslContext.socketFactory.createSocket(
                            rawSocket,
                            host,
                            port,
                            true
                        ) as SSLSocket
                        sslSocket.useClientMode = true
                        sslSocket.enabledProtocols = sslSocket.supportedProtocols
                            .filter { it == "TLSv1.3" || it == "TLSv1.2" }
                            .toTypedArray()
                        sslSocket.startHandshake()

                        activeSocket = sslSocket
                        input = DataInputStream(sslSocket.getInputStream())
                        output = sslSocket.getOutputStream()
                        isTls = true
                    }

                    AdbProtocol.A_AUTH -> {
                        if (packet.arg0 == AdbProtocol.ADB_AUTH_TOKEN) {
                            if (!sentPubKey) {
                                val signature = keyManager.signAuthToken(packet.payload)
                                AdbProtocol.writePacket(
                                    output,
                                    AdbProtocol.A_AUTH,
                                    AdbProtocol.ADB_AUTH_SIGNATURE,
                                    0,
                                    signature
                                )
                                sentPubKey = true
                            } else {
                                val pubKey = keyManager.getAdbPublicKeyPayload()
                                AdbProtocol.writePacket(
                                    output,
                                    AdbProtocol.A_AUTH,
                                    AdbProtocol.ADB_AUTH_RSAPUBLICKEY,
                                    0,
                                    pubKey
                                )
                            }
                        }
                    }

                    AdbProtocol.A_CNXN -> {
                        deviceBanner = String(packet.payload, Charsets.UTF_8).trimEnd('\u0000')
                        break
                    }

                    else -> {
                        throw IllegalStateException("Respons handshake ADB tidak terduga: 0x${packet.command.toString(16)}")
                    }
                }
            }

            // Connected! Clear read timeout for long-lived multiplexed stream reader
            activeSocket.soTimeout = 0
            socket = activeSocket
            outputStream = output

            val supportsShellV2 = deviceBanner.contains("shell_v2")
            var connectedState = AdbConnectionState.Connected(
                host = host,
                port = port,
                isTls = isTls,
                deviceBanner = deviceBanner,
                supportsShellV2 = supportsShellV2
            )
            _connectionState.value = connectedState

            startReaderLoop(input)

            // Fetch device model & Android version safely
            val probe = runCatching {
                executeCommandToString("getprop ro.product.model; getprop ro.build.version.release")
            }.getOrNull()
            if (!probe.isNullOrBlank()) {
                val lines = probe.lines().map { it.trim() }.filter { it.isNotEmpty() }
                connectedState = connectedState.copy(
                    deviceModel = lines.getOrNull(0).orEmpty(),
                    androidVersion = lines.getOrNull(1).orEmpty()
                )
                _connectionState.value = connectedState
            }

            Result.success(connectedState)
        } catch (e: Exception) {
            disconnectInternal(AdbConnectionState.Error(e.message ?: "Gagal terhubung ke Wireless Debugging ADB"))
            Result.failure(e)
        }
    }

    private fun startReaderLoop(input: DataInputStream) {
        readerJob?.cancel()
        readerJob = scope.launch {
            try {
                while (true) {
                    val packet = AdbProtocol.readPacket(input)
                    when (packet.command) {
                        AdbProtocol.A_OKAY -> {
                            val localId = packet.arg1
                            val remoteId = packet.arg0
                            activeStreams[localId]?.openedDeferred?.complete(remoteId)
                        }

                        AdbProtocol.A_WRTE -> {
                            val localId = packet.arg1
                            val remoteId = packet.arg0
                            val session = activeStreams[localId]
                            if (session != null) {
                                session.incoming.trySend(StreamPacket.Data(packet.payload))
                                writeSynchronized(AdbProtocol.A_OKAY, localId, remoteId)
                            }
                        }

                        AdbProtocol.A_CLSE -> {
                            val localId = packet.arg1
                            val remoteId = packet.arg0
                            val session = activeStreams.remove(localId)
                            if (session != null) {
                                session.openedDeferred.cancel()
                                session.incoming.trySend(StreamPacket.Closed)
                                session.incoming.close()
                                runCatching {
                                    writeSynchronized(AdbProtocol.A_CLSE, localId, remoteId)
                                }
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                // Normal shutdown
            } catch (e: Exception) {
                disconnectInternal(
                    if (_connectionState.value is AdbConnectionState.Connected) {
                        AdbConnectionState.Disconnected
                    } else {
                        AdbConnectionState.Error(e.message ?: "Koneksi ADB terputus")
                    }
                )
            }
        }
    }

    private fun writeSynchronized(command: Int, arg0: Int, arg1: Int, payload: ByteArray = ByteArray(0)) {
        val out = outputStream ?: throw IllegalStateException("ADB belum terhubung")
        synchronized(writeLock) {
            AdbProtocol.writePacket(out, command, arg0, arg1, payload)
        }
    }

    fun executeCommand(command: String): Flow<ShellStreamEvent> = channelFlow {
        val state = _connectionState.value
        if (state !is AdbConnectionState.Connected) {
            send(ShellStreamEvent.Stderr("ADB belum terhubung. Silakan sambungkan Wireless Debugging terlebih dahulu."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }

        val localId = nextLocalId.getAndIncrement()
        val session = StreamSession(localId)
        activeStreams[localId] = session

        try {
            val useV2 = state.supportsShellV2
            val service = if (useV2) {
                "shell,v2,TERM=xterm-256color,raw:$command\u0000"
            } else {
                "shell:$command\u0000"
            }
            writeSynchronized(AdbProtocol.A_OPEN, localId, 0, service.toByteArray(Charsets.UTF_8))
            val remoteId = session.openedDeferred.await()

            var exitCode = 0
            val v2Buffer = ByteBufferList()

            for (pkt in session.incoming) {
                when (pkt) {
                    is StreamPacket.Data -> {
                        if (!useV2) {
                            val text = String(pkt.bytes, Charsets.UTF_8)
                            if (text.isNotEmpty()) send(ShellStreamEvent.Stdout(text))
                        } else {
                            v2Buffer.append(pkt.bytes)
                            while (v2Buffer.available() >= 5) {
                                val id = v2Buffer.peekByte(0)
                                val len = v2Buffer.peekIntLE(1)
                                if (len < 0 || len > AdbProtocol.MAX_PAYLOAD) {
                                    throw IllegalStateException("Frame shell_v2 tidak valid: $len")
                                }
                                if (v2Buffer.available() < 5 + len) break
                                v2Buffer.consume(5)
                                val payload = v2Buffer.readBytes(len)
                                when (id) {
                                    AdbProtocol.SHELL_ID_STDOUT -> {
                                        val txt = String(payload, Charsets.UTF_8)
                                        if (txt.isNotEmpty()) send(ShellStreamEvent.Stdout(txt))
                                    }
                                    AdbProtocol.SHELL_ID_STDERR -> {
                                        val txt = String(payload, Charsets.UTF_8)
                                        if (txt.isNotEmpty()) send(ShellStreamEvent.Stderr(txt))
                                    }
                                    AdbProtocol.SHELL_ID_EXIT -> {
                                        if (payload.isNotEmpty()) {
                                            exitCode = payload[0].toInt() and 0xFF
                                        }
                                    }
                                }
                            }
                        }
                    }

                    StreamPacket.Closed -> break
                }
            }

            runCatching { writeSynchronized(AdbProtocol.A_CLSE, localId, remoteId) }
            send(ShellStreamEvent.Completed(exitCode))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(ShellStreamEvent.Stderr("Kesalahan eksekusi: ${e.message ?: "Tidak diketahui"}"))
            send(ShellStreamEvent.Completed(-1))
        } finally {
            activeStreams.remove(localId)
            session.incoming.close()
        }
    }

    /**
     * Executes a full `.sh` shell script safely over the secure ADB connection.
     * Uses `shell_v2` STDIN streaming (`sh -s`) when available, or base64-decoded pipe fallback.
     */
    fun executeScript(scriptContent: String): Flow<ShellStreamEvent> = channelFlow {
        val state = _connectionState.value
        if (state !is AdbConnectionState.Connected) {
            send(ShellStreamEvent.Stderr("ADB belum terhubung. Aktifkan Wireless Debugging & sambungkan perangkat."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }

        val normalizedScript = scriptContent.replace("\r\n", "\n").let {
            if (it.endsWith("\n")) it else "$it\n"
        }

        if (!state.supportsShellV2) {
            val encoded = Base64.encodeToString(normalizedScript.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            executeCommand("echo '$encoded' | base64 -d | sh").collect { send(it) }
            return@channelFlow
        }

        val localId = nextLocalId.getAndIncrement()
        val session = StreamSession(localId)
        activeStreams[localId] = session

        try {
            val service = "shell,v2,TERM=xterm-256color,raw:sh -s\u0000"
            writeSynchronized(AdbProtocol.A_OPEN, localId, 0, service.toByteArray(Charsets.UTF_8))
            val remoteId = session.openedDeferred.await()

            // Stream script bytes via SHELL_ID_STDIN in safe 32 KiB chunks, then send SHELL_ID_CLOSE_STDIN
            val scriptBytes = normalizedScript.toByteArray(Charsets.UTF_8)
            var offset = 0
            val chunkLimit = 32 * 1024
            while (offset < scriptBytes.size) {
                val end = minOf(offset + chunkLimit, scriptBytes.size)
                val chunk = scriptBytes.copyOfRange(offset, end)
                val framed = AdbProtocol.encodeShellV2Packet(AdbProtocol.SHELL_ID_STDIN, chunk)
                writeSynchronized(AdbProtocol.A_WRTE, localId, remoteId, framed)
                offset = end
            }
            val closeStdin = AdbProtocol.encodeShellV2Packet(AdbProtocol.SHELL_ID_CLOSE_STDIN)
            writeSynchronized(AdbProtocol.A_WRTE, localId, remoteId, closeStdin)

            var exitCode = 0
            val v2Buffer = ByteBufferList()
            for (pkt in session.incoming) {
                when (pkt) {
                    is StreamPacket.Data -> {
                        v2Buffer.append(pkt.bytes)
                        while (v2Buffer.available() >= 5) {
                            val id = v2Buffer.peekByte(0)
                            val len = v2Buffer.peekIntLE(1)
                            if (len < 0 || len > AdbProtocol.MAX_PAYLOAD) {
                                throw IllegalStateException("Frame shell_v2 tidak valid: $len")
                            }
                            if (v2Buffer.available() < 5 + len) break
                            v2Buffer.consume(5)
                            val payload = v2Buffer.readBytes(len)
                            when (id) {
                                AdbProtocol.SHELL_ID_STDOUT -> {
                                    val txt = String(payload, Charsets.UTF_8)
                                    if (txt.isNotEmpty()) send(ShellStreamEvent.Stdout(txt))
                                }
                                AdbProtocol.SHELL_ID_STDERR -> {
                                    val txt = String(payload, Charsets.UTF_8)
                                    if (txt.isNotEmpty()) send(ShellStreamEvent.Stderr(txt))
                                }
                                AdbProtocol.SHELL_ID_EXIT -> {
                                    if (payload.isNotEmpty()) {
                                        exitCode = payload[0].toInt() and 0xFF
                                    }
                                }
                            }
                        }
                    }

                    StreamPacket.Closed -> break
                }
            }
            runCatching { writeSynchronized(AdbProtocol.A_CLSE, localId, remoteId) }
            send(ShellStreamEvent.Completed(exitCode))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(ShellStreamEvent.Stderr("Gagal menjalankan skrip: ${e.message ?: "Tidak diketahui"}"))
            send(ShellStreamEvent.Completed(-1))
        } finally {
            activeStreams.remove(localId)
            session.incoming.close()
        }
    }

    suspend fun executeCommandToString(command: String): String {
        val sb = StringBuilder()
        executeCommand(command).collect { event ->
            when (event) {
                is ShellStreamEvent.Stdout -> sb.append(event.text)
                is ShellStreamEvent.Stderr -> sb.append(event.text)
                is ShellStreamEvent.Info, is ShellStreamEvent.Completed -> Unit
            }
        }
        return sb.toString()
    }

    fun disconnect() {
        disconnectInternal(AdbConnectionState.Disconnected)
    }

    private fun disconnectInternal(targetState: AdbConnectionState) {
        readerJob?.cancel()
        readerJob = null
        activeStreams.values.forEach { session ->
            session.openedDeferred.cancel()
            session.incoming.close()
        }
        activeStreams.clear()
        runCatching { socket?.close() }
        socket = null
        outputStream = null
        _connectionState.value = targetState
    }

    private class ByteBufferList {
        private var data = ByteArray(0)

        fun append(chunk: ByteArray) {
            if (chunk.isEmpty()) return
            val merged = ByteArray(data.size + chunk.size)
            System.arraycopy(data, 0, merged, 0, data.size)
            System.arraycopy(chunk, 0, merged, data.size, chunk.size)
            data = merged
        }

        fun available(): Int = data.size

        fun peekByte(offset: Int): Byte = data[offset]

        fun peekIntLE(offset: Int): Int {
            return ByteBuffer.wrap(data, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int
        }

        fun consume(count: Int) {
            data = if (count >= data.size) ByteArray(0) else data.copyOfRange(count, data.size)
        }

        fun readBytes(count: Int): ByteArray {
            if (count == 0) return ByteArray(0)
            val slice = data.copyOfRange(0, count)
            consume(count)
            return slice
        }
    }
}
