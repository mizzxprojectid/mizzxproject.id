package com.example.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Foreground Service rendering a draggable system-wide floating FPS overlay pill
 * above all apps using WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY.
 */
class FpsOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var fpsTextView: TextView? = null
    private var detailTextView: TextView? = null
    private var pillDrawable: GradientDrawable? = null
    private var collectJob: Job? = null
    private var fpsMonitor: FpsMonitor? = null

    companion object {
        private const val CHANNEL_ID = "mizzx_fps_overlay_channel"
        private const val NOTIFICATION_ID = 4208
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP_FPS"

        private val _isOverlayRunning = MutableStateFlow(false)
        val isOverlayRunning: StateFlow<Boolean> = _isOverlayRunning.asStateFlow()

        private var sharedMonitorProvider: (() -> FpsMonitor)? = null

        fun attachSharedMonitorProvider(provider: () -> FpsMonitor) {
            sharedMonitorProvider = provider
        }

        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, FpsOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            return true
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FpsOverlayService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        fpsMonitor = sharedMonitorProvider?.invoke() ?: FpsMonitor(applicationContext).also { it.start() }
        attachOverlayWindow()
        _isOverlayRunning.value = true

        collectJob = serviceScope.launch {
            fpsMonitor?.metrics?.collect { metrics ->
                updateOverlayMetrics(metrics)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FPS Overlay Mizzx PRIME",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menampilkan FPS overlay mengambang di atas aplikasi lain"
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FpsOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Mizzx PRIME • FPS Overlay Aktif")
            .setContentText("Ketuk untuk membuka kontrol atau hentikan overlay.")
            .setContentIntent(openAppIntent)
            .addAction(0, "Hentikan", stopIntent)
            .setOngoing(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun attachOverlayWindow() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val density = resources.displayMetrics.density
        val padH = (12 * density).roundToInt()
        val padV = (7 * density).roundToInt()

        val background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 14 * density
            setColor(Color.argb(232, 11, 15, 20))
            setStroke((1.5f * density).roundToInt(), Color.rgb(46, 229, 157))
        }
        pillDrawable = background

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            this.background = background
            elevation = 8 * density
        }

        val fpsLabel = TextView(this).apply {
            text = "-- FPS"
            setTextColor(Color.rgb(46, 229, 157))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }

        val detailLabel = TextView(this).apply {
            text = "  -- ms • 60Hz"
            setTextColor(Color.rgb(203, 213, 225))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
        }

        val closeLabel = TextView(this).apply {
            text = "  ×"
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding((6 * density).roundToInt(), 0, 0, 0)
            setOnClickListener { stopSelf() }
        }

        container.addView(fpsLabel)
        container.addView(detailLabel)
        container.addView(closeLabel)

        fpsTextView = fpsLabel
        detailTextView = detailLabel
        overlayView = container

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).roundToInt()
            y = (120 * density).roundToInt()
        }

        container.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).roundToInt()
                        val dy = (event.rawY - touchY).roundToInt()
                        if (abs(dx) > 4 || abs(dy) > 4) moved = true
                        params.x = startX + dx
                        params.y = startY + dy
                        runCatching { windowManager?.updateViewLayout(container, params) }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) v?.performClick()
                        return true
                    }
                }
                return false
            }
        })

        runCatching { windowManager?.addView(container, params) }
    }

    private fun updateOverlayMetrics(metrics: FpsMetrics) {
        val fps = metrics.fps
        val target = metrics.refreshRateHz.coerceAtLeast(30)
        val accentColor = when {
            fps == 0 -> Color.rgb(56, 189, 248)
            fps >= (target * 0.85f) -> Color.rgb(46, 229, 157)
            fps >= (target * 0.55f) -> Color.rgb(245, 158, 11)
            else -> Color.rgb(248, 113, 113)
        }

        fpsTextView?.apply {
            text = if (fps > 0) "$fps FPS" else "-- FPS"
            setTextColor(accentColor)
        }
        detailTextView?.text = "  ${"%.1f".format(metrics.frameTimeMs)}ms • ${metrics.sourceLabel}"
        val density = resources.displayMetrics.density
        pillDrawable?.setStroke((1.5f * density).roundToInt(), accentColor)
    }

    override fun onDestroy() {
        super.onDestroy()
        _isOverlayRunning.value = false
        collectJob?.cancel()
        serviceScope.cancel()
        overlayView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        overlayView = null
        if (sharedMonitorProvider == null) {
            fpsMonitor?.stop()
        }
    }
}
