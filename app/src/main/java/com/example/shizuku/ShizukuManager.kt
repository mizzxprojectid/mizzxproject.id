package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import com.example.BuildConfig
import com.example.adb.ShellStreamEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

data class ShizukuStatus(
    val isInstalled: Boolean = false,
    val isBinderAlive: Boolean = false,
    val hasPermission: Boolean = false,
    val version: Int = -1,
    val uid: Int = -1,
    val isServiceBound: Boolean = false
) {
    val isReady: Boolean get() = isBinderAlive && hasPermission
    val privilegeLabel: String
        get() = when (uid) {
            0 -> "Root (UID 0)"
            2000 -> "ADB Shell (UID 2000)"
            else -> if (uid >= 0) "UID $uid" else "Tidak aktif"
        }
}

/**
 * Manages Shizuku Binder lifecycle, permission prompts, UserService binding,
 * shell script execution via Shizuku, and ADB Wireless Debugging activation scripts.
 */
class ShizukuManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val PERMISSION_REQUEST_CODE = 9021
        private const val USER_SERVICE_TAG = "shellbridge_shizuku_runner"
    }

    private val _status = MutableStateFlow(readInitialStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var userService: IShellUserService? = null

    @Volatile
    private var pendingBindDeferred: CompletableDeferred<IShellUserService?>? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val stub = if (service != null && service.pingBinder()) {
                IShellUserService.Stub.asInterface(service)
            } else {
                null
            }
            userService = stub
            pendingBindDeferred?.complete(stub)
            refreshStatus()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            pendingBindDeferred?.complete(null)
            refreshStatus()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        userService = null
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == PERMISSION_REQUEST_CODE) {
                refreshStatus()
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    // Ready for UserService binding on demand
                }
            }
        }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshStatus()
    }

    private fun readInitialStatus(): ShizukuStatus {
        val installed = isShizukuInstalled()
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val permission = if (alive) {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        } else {
            false
        }
        val ver = if (alive) runCatching { Shizuku.getVersion() }.getOrDefault(-1) else -1
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        return ShizukuStatus(
            isInstalled = installed,
            isBinderAlive = alive,
            hasPermission = permission,
            version = ver,
            uid = uid,
            isServiceBound = userService != null
        )
    }

    fun refreshStatus() {
        _status.value = readInitialStatus()
    }

    fun isShizukuInstalled(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun requestPermission(): Boolean {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            refreshStatus()
            return false
        }
        if (Shizuku.isPreV11()) {
            return false
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            refreshStatus()
            return true
        }
        Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
        return true
    }

    fun openShizukuApp(): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private suspend fun getOrBindUserService(): IShellUserService? {
        userService?.let { existing ->
            if (runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
                return existing
            }
            userService = null
        }

        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return null
        if (runCatching { Shizuku.checkSelfPermission() }.getOrNull() != PackageManager.PERMISSION_GRANTED) {
            return null
        }

        val deferred = CompletableDeferred<IShellUserService?>()
        pendingBindDeferred = deferred

        withContext(Dispatchers.Main) {
            runCatching {
                Shizuku.bindUserService(userServiceArgs, userServiceConnection)
            }.onFailure {
                deferred.complete(null)
            }
        }

        val bound = withTimeoutOrNull(6000L) { deferred.await() }
        pendingBindDeferred = null
        refreshStatus()
        return bound
    }

    fun executeCommand(command: String): Flow<ShellStreamEvent> = executeViaShizuku(command, isScriptFile = false)

    fun executeScript(scriptContent: String): Flow<ShellStreamEvent> = executeViaShizuku(scriptContent, isScriptFile = true)

    private fun executeViaShizuku(payload: String, isScriptFile: Boolean): Flow<ShellStreamEvent> = channelFlow {
        val current = readInitialStatus()
        if (!current.isBinderAlive) {
            send(ShellStreamEvent.Stderr("Layanan Shizuku belum aktif. Aktifkan Shizuku melalui Wireless Debugging ADB terlebih dahulu."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }
        if (!current.hasPermission) {
            send(ShellStreamEvent.Stderr("Izin Shizuku belum diberikan. Ketuk 'Minta Izin Shizuku' di tab Koneksi."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }

        val service = getOrBindUserService()
        if (service == null) {
            send(ShellStreamEvent.Stderr("Gagal mengikat Shizuku UserService."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }

        val bundle = withContext(Dispatchers.IO) {
            runCatching { service.executeShell(payload, isScriptFile) }.getOrNull()
        }

        if (bundle == null) {
            userService = null
            refreshStatus()
            send(ShellStreamEvent.Stderr("Koneksi Binder ke Shizuku UserService terputus."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }

        val stdout = bundle.getString(ShellUserService.KEY_STDOUT).orEmpty()
        val stderr = bundle.getString(ShellUserService.KEY_STDERR).orEmpty()
        val exitCode = bundle.getInt(ShellUserService.KEY_EXIT_CODE, -1)

        if (stdout.isNotEmpty()) send(ShellStreamEvent.Stdout(stdout))
        if (stderr.isNotEmpty()) send(ShellStreamEvent.Stderr(stderr))
        send(ShellStreamEvent.Completed(exitCode))
    }

    fun buildActivationScript(): String {
        return """
            #!/system/bin/sh
            echo "=== Aktivasi Shizuku via Wireless ADB ==="
            if [ -f /sdcard/Android/data/moe.shizuku.privileged.api/start.sh ]; then
              echo "Menjalankan start.sh resmi Shizuku..."
              sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh
              EXIT=${'$'}?
              echo "Status aktivasi Shizuku: exit=${'$'}EXIT"
              exit ${'$'}EXIT
            fi
            APK_PATH=$(pm path moe.shizuku.privileged.api 2>/dev/null | head -n 1 | cut -d: -f2)
            if [ -z "${'$'}APK_PATH" ]; then
              echo "Paket Shizuku (moe.shizuku.privileged.api) tidak terpasang di perangkat."
              exit 1
            fi
            APP_DIR=$(dirname "${'$'}APK_PATH")
            LIB_SHIZUKU=$(find "${'$'}APP_DIR/lib" -name "libshizuku.so" 2>/dev/null | head -n 1)
            if [ -n "${'$'}LIB_SHIZUKU" ]; then
              echo "Menjalankan Shizuku binary: ${'$'}LIB_SHIZUKU"
              "${'$'}LIB_SHIZUKU"
              exit ${'$'}?
            else
              echo "File start.sh / libshizuku.so tidak ditemukan. Buka aplikasi Shizuku sekali lalu coba lagi."
              exit 2
            fi
        """.trimIndent()
    }

    fun dispose() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        runCatching { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true) }
        userService = null
    }
}
