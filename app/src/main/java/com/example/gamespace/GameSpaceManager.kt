package com.example.gamespace

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.example.data.GamePerformanceProfile
import kotlin.math.roundToInt

data class InstalledGameApp(
    val packageName: String,
    val appName: String,
    val isDetectedGame: Boolean,
    val isPinned: Boolean,
    val icon: Drawable? = null
)

data class GameHardwareTelemetry(
    val totalRamMb: Long = 0L,
    val availableRamMb: Long = 0L,
    val usedRamMb: Long = 0L,
    val usedRamPercent: Int = 0,
    val batteryPercent: Int = 0,
    val batteryTempC: Float = 0f,
    val isCharging: Boolean = false,
    val hasDndAccess: Boolean = false,
    val isDndActive: Boolean = false,
    val mediaVolume: Int = 0,
    val mediaMaxVolume: Int = 15
)

class GameSpaceManager(private val context: Context) {

    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun readTelemetry(): GameHardwareTelemetry {
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availMb = (memInfo.availMem / (1024L * 1024L)).coerceIn(0L, totalMb)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val usedPct = ((usedMb * 100f) / totalMb).roundToInt().coerceIn(0, 100)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 0
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = rawTemp / 10f
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val hasDnd = hasDndPermission()
        val isDndActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && notificationManager != null) {
            notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            false
        }

        val vol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)

        return GameHardwareTelemetry(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            usedRamMb = usedMb,
            usedRamPercent = usedPct,
            batteryPercent = batteryPct,
            batteryTempC = tempC,
            isCharging = isCharging,
            hasDndAccess = hasDnd,
            isDndActive = isDndActive,
            mediaVolume = vol,
            mediaMaxVolume = maxVol
        )
    }

    fun hasDndPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            notificationManager?.isNotificationPolicyAccessGranted == true
        } else {
            true
        }
    }

    fun openDndPermissionSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun setDoNotDisturb(enabled: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val nm = notificationManager ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        return runCatching {
            nm.setInterruptionFilter(
                if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            true
        }.getOrDefault(false)
    }

    fun setMediaVolume(volume: Int): Int {
        val am = audioManager ?: return 0
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val clamped = volume.coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0) }
        return clamped
    }

    /**
     * Loads launcher-visible apps using Play-compliant MAIN+LAUNCHER query and prioritizes
     * detected Android games plus user-pinned apps.
     */
    fun loadLauncherApps(pinnedPackages: Set<String>): List<InstalledGameApp> {
        val pm = context.packageManager
        val queryIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(queryIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(queryIntent, 0)
        }

        val seen = HashSet<String>()
        val results = mutableListOf<InstalledGameApp>()

        for (info in resolveInfos) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue

            val appInfo = activityInfo.applicationInfo
            val isGame = isGameApplication(appInfo, pkg)
            val isPinned = pinnedPackages.contains(pkg)
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()

            results.add(
                InstalledGameApp(
                    packageName = pkg,
                    appName = label,
                    isDetectedGame = isGame,
                    isPinned = isPinned,
                    icon = icon
                )
            )
        }

        return results.sortedWith(
            compareByDescending<InstalledGameApp> { it.isPinned || it.isDetectedGame }
                .thenByDescending { it.isPinned }
                .thenBy { it.appName.lowercase() }
        )
    }

    fun launchApp(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Performs a local memory cleanup pass on background cached processes.
     */
    fun trimLocalBackgroundRam(targetPackages: List<String>): Long {
        val beforeAvail = readTelemetry().availableRamMb
        val am = activityManager ?: return 0L
        for (pkg in targetPackages) {
            if (pkg != context.packageName) {
                runCatching { am.killBackgroundProcesses(pkg) }
            }
        }
        val afterAvail = readTelemetry().availableRamMb
        return (afterAvail - beforeAvail).coerceAtLeast(0L)
    }

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(): Boolean {
        val specificIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedSpecific = runCatching {
            context.startActivity(specificIntent)
            true
        }.getOrDefault(false)
        if (launchedSpecific) return true

        val generalIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(generalIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Queries UsageStatsManager for the most recent foreground resumed package within [windowMs].
     */
    fun detectForegroundPackage(windowMs: Long = 15_000L): String? {
        if (!hasUsageStatsPermission()) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - windowMs, now) }.getOrNull() ?: return null
        val event = UsageEvents.Event()
        var latestPackage: String? = null
        var latestTimestamp = -1L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isResumed && event.timeStamp >= latestTimestamp) {
                latestTimestamp = event.timeStamp
                latestPackage = event.packageName
            }
        }
        return latestPackage
    }

    /**
     * Returns the display label if [packageName] is a detected game or user-pinned app in Game Space.
     */
    fun resolveTargetGameLabel(packageName: String, pinnedPackages: Set<String>): String? {
        if (packageName.isBlank() || packageName == context.packageName) return null
        val pm = context.packageManager
        val appInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
        }.getOrNull()

        val isTarget = pinnedPackages.contains(packageName) || isGameApplication(appInfo, packageName)
        if (!isTarget) return null

        return if (appInfo != null) {
            runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(packageName)
        } else {
            packageName
        }
    }

    companion object {
        fun isGameApplication(appInfo: ApplicationInfo?, packageName: String): Boolean {
            if (appInfo != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    appInfo.category == ApplicationInfo.CATEGORY_GAME
                ) {
                    return true
                }
                @Suppress("DEPRECATION")
                if ((appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0) {
                    return true
                }
            }
            val lower = packageName.lowercase()
            return KNOWN_GAME_HINTS.any { lower.contains(it) }
        }

        /**
         * Generates a shell script for ADB/Shizuku tuning based on the selected Game Space profile.
         */
        fun buildTuningScript(
            profile: GamePerformanceProfile,
            fastAnimations: Boolean,
            targetGamePackage: String? = null,
            enableGameMode: Boolean = true
        ): String {
            val animScale = when {
                !enableGameMode -> "1.0"
                fastAnimations && profile == GamePerformanceProfile.PRO_GAMING -> "0.5"
                fastAnimations && profile == GamePerformanceProfile.BALANCED -> "0.75"
                else -> "1.0"
            }
            val fixedPerf = if (enableGameMode && profile == GamePerformanceProfile.PRO_GAMING) "true" else "false"
            val gameModeValue = when {
                !enableGameMode -> "standard"
                profile == GamePerformanceProfile.PRO_GAMING -> "performance"
                profile == GamePerformanceProfile.BATTERY_SAVER -> "battery"
                else -> "standard"
            }

            return buildString {
                appendLine("#!/system/bin/sh")
                appendLine("echo \"=== Mizzx PRIME Game Space (${profile.label}) ===\"")
                appendLine("cmd power set-fixed-performance-mode-enabled $fixedPerf 2>/dev/null || true")
                appendLine("settings put global window_animation_scale $animScale 2>/dev/null || true")
                appendLine("settings put global transition_animation_scale $animScale 2>/dev/null || true")
                appendLine("settings put global animator_duration_scale $animScale 2>/dev/null || true")
                if (!targetGamePackage.isNullOrBlank()) {
                    appendLine("cmd game mode $gameModeValue \"$targetGamePackage\" 2>/dev/null || true")
                }
                if (enableGameMode && profile == GamePerformanceProfile.PRO_GAMING) {
                    appendLine("am kill-all 2>/dev/null || true")
                    appendLine("pm trim-caches 256M 2>/dev/null || true")
                }
                appendLine("echo \"Tuning selesai: anim=${animScale}x, fixedPerf=$fixedPerf, gameMode=$gameModeValue\"")
            }
        }

        fun buildRamBoostScript(): String = """
            #!/system/bin/sh
            echo "=== Mizzx PRIME Game RAM Boost ==="
            am kill-all 2>/dev/null || true
            pm trim-caches 512M 2>/dev/null || true
            grep -E "MemTotal|MemAvailable" /proc/meminfo
            echo "RAM Boost selesai."
        """.trimIndent()

        private val KNOWN_GAME_HINTS = listOf(
            "mobile.legends",
            "pubg",
            "freefire",
            "genshin",
            "honkai",
            "codm",
            "callofduty",
            "roblox",
            "minecraft",
            "valorant",
            "wildrift",
            "arenaofvalor",
            "efootball",
            "fc24",
            "brawlstars",
            "clashroyale",
            "clashofclans"
        )
    }
}
