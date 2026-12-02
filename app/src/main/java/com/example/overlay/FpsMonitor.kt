package com.example.overlay

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Display
import com.example.adb.AdbClient
import com.example.adb.AdbConnectionState
import com.example.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class FpsSourceMode(val label: String) {
    AUTO("Otomatis"),
    SYSTEM_SURFACE("SurfaceFlinger"),
    CHOREOGRAPHER("Frame UI")
}

data class FpsMetrics(
    val fps: Int = 0,
    val frameTimeMs: Float = 0f,
    val refreshRateHz: Int = 60,
    val sourceLabel: String = "UI",
    val history: List<Int> = emptyList()
)

/**
 * Measures real-time FPS using Android Choreographer frame callbacks and, when ADB/Shizuku
 * is active, polls SurfaceFlinger frame presentation timestamps for system-wide FPS.
 */
class FpsMonitor(
    private val context: Context,
    private val adbClient: AdbClient? = null,
    private val shizukuManager: ShizukuManager? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _metrics = MutableStateFlow(FpsMetrics(refreshRateHz = readDisplayRefreshRate()))
    val metrics: StateFlow<FpsMetrics> = _metrics.asStateFlow()

    @Volatile
    private var sourceMode: FpsSourceMode = FpsSourceMode.AUTO

    @Volatile
    private var isRunning = false

    private var systemPollJob: Job? = null
    private val frameTimestampsNs = ArrayDeque<Long>(160)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isRunning) return

            synchronized(frameTimestampsNs) {
                frameTimestampsNs.addLast(frameTimeNanos)
                val cutoff = frameTimeNanos - 1_000_000_000L
                while (frameTimestampsNs.isNotEmpty() && frameTimestampsNs.first() < cutoff) {
                    frameTimestampsNs.removeFirst()
                }
                if (frameTimestampsNs.size >= 2) {
                    val spanNs = frameTimestampsNs.last() - frameTimestampsNs.first()
                    if (spanNs > 0L) {
                        val count = frameTimestampsNs.size - 1
                        val fpsFloat = (count * 1_000_000_000.0 / spanNs).toFloat()
                        val avgFrameMs = (spanNs / 1_000_000.0 / count).toFloat()
                        val shouldPublishUi = sourceMode == FpsSourceMode.CHOREOGRAPHER ||
                            (sourceMode == FpsSourceMode.AUTO && !isPrivilegedBridgeReady())

                        if (shouldPublishUi) {
                            publishMetrics(
                                fps = fpsFloat.roundToInt().coerceAtLeast(1),
                                frameTimeMs = avgFrameMs,
                                sourceLabel = "UI"
                            )
                        }
                    }
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun setSourceMode(mode: FpsSourceMode) {
        sourceMode = mode
    }

    @Synchronized
    fun start() {
        if (isRunning) return
        isRunning = true
        mainHandler.post {
            synchronized(frameTimestampsNs) { frameTimestampsNs.clear() }
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
        startSystemPolling()
    }

    @Synchronized
    fun stop() {
        if (!isRunning) return
        isRunning = false
        systemPollJob?.cancel()
        systemPollJob = null
        mainHandler.post {
            runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
        }
    }

    private fun isPrivilegedBridgeReady(): Boolean {
        val adbConnected = adbClient?.connectionState?.value is AdbConnectionState.Connected
        val shizukuReady = shizukuManager?.status?.value?.isReady == true
        return adbConnected || shizukuReady
    }

    private fun startSystemPolling() {
        systemPollJob?.cancel()
        systemPollJob = scope.launch {
            while (isActive && isRunning) {
                if (sourceMode != FpsSourceMode.CHOREOGRAPHER && isPrivilegedBridgeReady()) {
                    val measured = pollSystemFpsOnce()
                    if (measured != null) {
                        publishMetrics(
                            fps = measured.first,
                            frameTimeMs = measured.second,
                            sourceLabel = measured.third
                        )
                    }
                }
                delay(1000L)
            }
        }
    }

    private suspend fun pollSystemFpsOnce(): Triple<Int, Float, String>? {
        val cmd = "dumpsys SurfaceFlinger --latency 2>/dev/null | tail -n 128"
        val adb = adbClient
        val adbConnected = adb?.connectionState?.value is AdbConnectionState.Connected
        if (adbConnected && adb != null) {
            val raw = runCatching { adb.executeCommandToString(cmd) }.getOrNull()
            val parsed = raw?.let { parseSurfaceFlingerLatency(it) }
            if (parsed != null) return Triple(parsed.first, parsed.second, "ADB")
        }

        val shizuku = shizukuManager
        val shizukuReady = shizuku?.status?.value?.isReady == true
        if (shizukuReady && shizuku != null) {
            val sb = StringBuilder()
            runCatching {
                shizuku.executeCommand(cmd).collect { evt ->
                    if (evt is com.example.adb.ShellStreamEvent.Stdout) {
                        sb.append(evt.text)
                    }
                }
            }
            val parsed = parseSurfaceFlingerLatency(sb.toString())
            if (parsed != null) return Triple(parsed.first, parsed.second, "SHZ")
        }
        return null
    }

    private fun publishMetrics(fps: Int, frameTimeMs: Float, sourceLabel: String) {
        val prevHistory = _metrics.value.history
        val nextHistory = (prevHistory + fps).takeLast(18)
        _metrics.value = FpsMetrics(
            fps = fps,
            frameTimeMs = frameTimeMs,
            refreshRateHz = readDisplayRefreshRate(),
            sourceLabel = sourceLabel,
            history = nextHistory
        )
    }

    private fun readDisplayRefreshRate(): Int {
        return runCatching {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && display != null) {
                display.mode.refreshRate.roundToInt()
            } else {
                @Suppress("DEPRECATION")
                display?.refreshRate?.roundToInt() ?: 60
            }
        }.getOrDefault(60).coerceAtLeast(30)
    }

    companion object {
        /**
         * Parses `dumpsys SurfaceFlinger --latency` output and returns Pair(fps, avgFrameTimeMs).
         */
        fun parseSurfaceFlingerLatency(output: String): Pair<Int, Float>? {
            val timestamps = mutableListOf<Long>()
            for (rawLine in output.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 3) {
                    val presentNs = parts[1].toLongOrNull() ?: continue
                    if (presentNs > 0L && presentNs < Long.MAX_VALUE / 2) {
                        timestamps.add(presentNs)
                    }
                }
            }
            if (timestamps.size < 2) return null
            val sorted = timestamps.sorted()
            val spanNs = sorted.last() - sorted.first()
            if (spanNs <= 0L) return null
            val frames = sorted.size - 1
            val fps = (frames * 1_000_000_000.0 / spanNs).roundToInt().coerceIn(1, 240)
            val avgFrameMs = (spanNs / 1_000_000.0 / frames).toFloat()
            return fps to avgFrameMs
        }
    }
}
