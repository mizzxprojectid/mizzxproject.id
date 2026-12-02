package com.example.ui

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.adb.AdbClient
import com.example.adb.AdbConnectionState
import com.example.adb.AdbKeyManager
import com.example.adb.AdbMdnsDiscovery
import com.example.adb.AdbPairingClient
import com.example.adb.DiscoveredAdbService
import com.example.adb.PairingNotificationHelper
import com.example.adb.ShellStreamEvent
import com.example.data.ExecutionBackend
import com.example.data.ExecutionLogEntity
import com.example.data.GamePerformanceProfile
import com.example.data.PreferencesManager
import com.example.data.ScriptCategory
import com.example.data.ShellBridgeDatabase
import com.example.data.ShellBridgeRepository
import com.example.data.ShellLoadResult
import com.example.data.ShellPackageLoader
import com.example.data.ShellScriptEntity
import com.example.data.WirelessPreferences
import com.example.gamespace.GameHardwareTelemetry
import com.example.gamespace.GameSpaceManager
import com.example.gamespace.GameTurboService
import com.example.gamespace.InstalledGameApp
import com.example.overlay.FpsMetrics
import com.example.overlay.FpsMonitor
import com.example.overlay.FpsOverlayService
import com.example.overlay.FpsSourceMode
import com.example.shizuku.ShizukuManager
import com.example.shizuku.ShizukuStatus
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TerminalLine(
    val id: Long,
    val text: String,
    val kind: Kind
) {
    enum class Kind {
        COMMAND,
        STDOUT,
        STDERR,
        INFO
    }
}

sealed class PairingUiState {
    data object Idle : PairingUiState()
    data class Pairing(val host: String, val port: Int) : PairingUiState()
    data class Success(val message: String) : PairingUiState()
    data class Error(val message: String) : PairingUiState()
}

class ShellBridgeViewModel(application: Application) : AndroidViewModel(application) {

    private val keyManager = AdbKeyManager(application)
    private val pairingClient = AdbPairingClient(keyManager)
    private val adbClient = AdbClient(keyManager)
    private val mdnsDiscovery = AdbMdnsDiscovery(application)
    private val shizukuManager = ShizukuManager(application)
    private val fpsMonitor = FpsMonitor(application, adbClient, shizukuManager)
    private val gameSpaceManager = GameSpaceManager(application)
    private val preferencesManager = PreferencesManager(application)
    private val repository: ShellBridgeRepository

    val connectionState: StateFlow<AdbConnectionState> = adbClient.connectionState
    val discoveredServices: StateFlow<List<DiscoveredAdbService>> = mdnsDiscovery.services
    val isDiscovering: StateFlow<Boolean> = mdnsDiscovery.isDiscovering
    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuManager.status
    val fpsMetrics: StateFlow<FpsMetrics> = fpsMonitor.metrics
    val isSystemFpsOverlayRunning: StateFlow<Boolean> = FpsOverlayService.isOverlayRunning
    val isGameTurboRunning: StateFlow<Boolean> = GameTurboService.isServiceRunning
    val activeTurboGameName: StateFlow<String?> = GameTurboService.activeGameName

    private val _hasOverlayPermission = MutableStateFlow(Settings.canDrawOverlays(application))
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    private val _hasUsageStatsPermission = MutableStateFlow(gameSpaceManager.hasUsageStatsPermission())
    val hasUsageStatsPermission: StateFlow<Boolean> = _hasUsageStatsPermission.asStateFlow()

    private val _gameTelemetry = MutableStateFlow(gameSpaceManager.readTelemetry())
    val gameTelemetry: StateFlow<GameHardwareTelemetry> = _gameTelemetry.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledGameApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledGameApp>> = _installedApps.asStateFlow()

    private val _isBoostingRam = MutableStateFlow(false)
    val isBoostingRam: StateFlow<Boolean> = _isBoostingRam.asStateFlow()

    val scripts: StateFlow<List<ShellScriptEntity>>
    val logs: StateFlow<List<ExecutionLogEntity>>
    val preferences: StateFlow<WirelessPreferences> = preferencesManager.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, WirelessPreferences())

    private val _pairingState = MutableStateFlow<PairingUiState>(PairingUiState.Idle)
    val pairingState: StateFlow<PairingUiState> = _pairingState.asStateFlow()

    private val _terminalLines = MutableStateFlow<List<TerminalLine>>(
        listOf(
            TerminalLine(
                id = 1L,
                text = "Mizzx PRIME Engine siap (Wireless ADB TLS + Shizuku Bridge). Hubungkan ADB atau aktifkan Shizuku untuk menjalankan skrip .sh.",
                kind = TerminalLine.Kind.INFO
            )
        )
    )
    val terminalLines: StateFlow<List<TerminalLine>> = _terminalLines.asStateFlow()

    private val _isExecuting = MutableStateFlow(false)
    val isExecuting: StateFlow<Boolean> = _isExecuting.asStateFlow()

    private val _lastExitCode = MutableStateFlow<Int?>(null)
    val lastExitCode: StateFlow<Int?> = _lastExitCode.asStateFlow()

    private val _lastDurationMs = MutableStateFlow<Long?>(null)
    val lastDurationMs: StateFlow<Long?> = _lastDurationMs.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _pendingShellLoad = MutableStateFlow<ShellLoadResult?>(null)
    val pendingShellLoad: StateFlow<ShellLoadResult?> = _pendingShellLoad.asStateFlow()

    val keyFingerprint: String = keyManager.getCertificateFingerprint()

    private var lineIdCounter = 2L
    private var executionJob: Job? = null
    private var autoConnectedEndpoint: String? = null
    private var autoRanForCurrentConnection = false

    init {
        val dao = ShellBridgeDatabase.getInstance(application).shellBridgeDao()
        repository = ShellBridgeRepository(dao)

        scripts = repository.scripts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        logs = repository.logs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        viewModelScope.launch {
            repository.seedDefaultScriptsIfEmpty()
        }

        FpsOverlayService.attachSharedMonitorProvider { fpsMonitor }
        GameTurboService.attachRuntimeHooks(
            monitorProvider = { fpsMonitor },
            tuningHandler = { profile, targetPkg, enable ->
                val isBridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
                    shizukuStatus.value.isReady
                if (isBridgeReady && !_isExecuting.value) {
                    val script = GameSpaceManager.buildTuningScript(
                        profile = profile,
                        fastAnimations = preferences.value.gameFastAnimations,
                        targetGamePackage = targetPkg,
                        enableGameMode = enable
                    )
                    runSilentBridgeScript(
                        scriptName = "Game Turbo (${profile.label})",
                        commandPreview = if (targetPkg != null) "cmd game mode ... $targetPkg" else "game_turbo.sh",
                        scriptContent = script
                    )
                }
            },
            ramBoostHandler = {
                val isBridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
                    shizukuStatus.value.isReady
                if (isBridgeReady && !_isExecuting.value) {
                    runSilentBridgeScript(
                        scriptName = "Game Turbo RAM Boost",
                        commandPreview = "am kill-all && pm trim-caches 512M",
                        scriptContent = GameSpaceManager.buildRamBoostScript()
                    )
                }
            }
        )
        fpsMonitor.start()
        viewModelScope.launch {
            preferences.collect { prefs ->
                fpsMonitor.setSourceMode(prefs.fpsSourceMode)
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            refreshInstalledGamesInternal()
            while (isActive) {
                _gameTelemetry.value = gameSpaceManager.readTelemetry()
                delay(2000L)
            }
        }

        mdnsDiscovery.startDiscovery()

        viewModelScope.launch {
            PairingNotificationHelper.pairingFeedback.collect { (success, message) ->
                _pairingState.value = if (success) {
                    PairingUiState.Success(message)
                } else {
                    PairingUiState.Error(message)
                }
                _snackbarEvents.tryEmit(message)
            }
        }

        // Auto-connect mDNS _adb-tls-connect._tcp if enabled and disconnected
        viewModelScope.launch {
            discoveredServices.collect { services ->
                val prefs = preferences.value
                val conn = connectionState.value
                if (prefs.autoConnectMdns && conn is AdbConnectionState.Disconnected) {
                    val connectTarget = services.firstOrNull {
                        it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
                    }
                    if (connectTarget != null) {
                        val endpoint = "${connectTarget.host}:${connectTarget.port}"
                        if (autoConnectedEndpoint != endpoint) {
                            autoConnectedEndpoint = endpoint
                            connectToAdb(connectTarget.host, connectTarget.port)
                        }
                    }
                }
            }
        }

        // Auto-activate Shizuku and/or Auto-Run scripts when Wireless ADB connects
        viewModelScope.launch {
            connectionState.collect { state ->
                when (state) {
                    is AdbConnectionState.Connected -> {
                        if (!autoRanForCurrentConnection) {
                            autoRanForCurrentConnection = true
                            val prefs = preferences.value
                            val shouldActivateShizuku = prefs.autoActivateShizukuOnConnect &&
                                !shizukuManager.status.value.isBinderAlive
                            val autoScripts = if (prefs.autoRunScriptsOnConnect) {
                                repository.getAutoRunScripts()
                            } else {
                                emptyList()
                            }
                            if (shouldActivateShizuku || autoScripts.isNotEmpty()) {
                                executionJob = viewModelScope.launch {
                                    if (shouldActivateShizuku) {
                                        activateShizukuInternal()
                                    }
                                    if (autoScripts.isNotEmpty()) {
                                        runAutoRunQueueInternal(autoScripts, isAuto = true)
                                    }
                                }
                            }
                        }
                    }
                    is AdbConnectionState.Disconnected, is AdbConnectionState.Error -> {
                        autoRanForCurrentConnection = false
                    }
                    is AdbConnectionState.Connecting -> Unit
                }
            }
        }
    }

    fun restartDiscovery() {
        autoConnectedEndpoint = null
        mdnsDiscovery.stopDiscovery()
        mdnsDiscovery.startDiscovery()
        _snackbarEvents.tryEmit("Memindai layanan Wireless Debugging mDNS...")
    }

    fun pairDevice(host: String, port: Int, pairingCode: String) {
        viewModelScope.launch {
            _pairingState.value = PairingUiState.Pairing(host, port)
            when (val result = pairingClient.pair(host, port, pairingCode)) {
                is AdbPairingClient.PairingResult.Success -> {
                    val msg = "Berhasil dipasangkan (${result.peerGuid}). Siap terhubung."
                    _pairingState.value = PairingUiState.Success(msg)
                    appendTerminalLine("[PAIR] $msg", TerminalLine.Kind.INFO)
                    _snackbarEvents.tryEmit(msg)

                    val connectEndpoint = discoveredServices.value.firstOrNull {
                        it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
                    }
                    if (connectEndpoint != null) {
                        connectToAdb(connectEndpoint.host, connectEndpoint.port)
                    }
                }
                is AdbPairingClient.PairingResult.Failure -> {
                    _pairingState.value = PairingUiState.Error(result.reason)
                    appendTerminalLine("[PAIR GAGAL] ${result.reason}", TerminalLine.Kind.STDERR)
                }
            }
        }
    }

    fun clearPairingState() {
        _pairingState.value = PairingUiState.Idle
    }

    fun connectToAdb(host: String, port: Int) {
        viewModelScope.launch {
            preferencesManager.saveLastEndpoint(host, port)
            appendTerminalLine("Menghubungkan ke $host:$port via ADB TLS...", TerminalLine.Kind.INFO)
            val result = adbClient.connect(host, port)
            result.onSuccess { connected ->
                val proto = if (connected.isTls) "TLS 1.3" else "TCP"
                val model = connected.deviceModel.ifBlank { "Perangkat Android" }
                val msg = "Terhubung ke $model ($proto) di ${connected.host}:${connected.port}"
                appendTerminalLine(msg, TerminalLine.Kind.INFO)
                _snackbarEvents.tryEmit(msg)
            }.onFailure { err ->
                val msg = err.message ?: "Koneksi gagal"
                appendTerminalLine("Koneksi gagal: $msg", TerminalLine.Kind.STDERR)
                _snackbarEvents.tryEmit(msg)
            }
        }
    }

    fun disconnectAdb() {
        executionJob?.cancel()
        adbClient.disconnect()
        appendTerminalLine("Sesi Wireless Debugging diputus.", TerminalLine.Kind.INFO)
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setDarkTheme(enabled) }
    }

    fun setTerminalFontSizeSp(sizeSp: Int) {
        viewModelScope.launch { preferencesManager.setTerminalFontSizeSp(sizeSp) }
    }

    fun setAutoConnectMdns(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoConnectMdns(enabled) }
    }

    fun setAutoRunScriptsOnConnect(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoRunScriptsOnConnect(enabled) }
    }

    fun setAutoActivateShizukuOnConnect(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoActivateShizukuOnConnect(enabled) }
    }

    fun setExecutionBackend(backend: ExecutionBackend) {
        viewModelScope.launch { preferencesManager.setExecutionBackend(backend) }
    }

    fun setInAppFpsOverlay(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setShowInAppFpsOverlay(enabled) }
    }

    fun setFpsSourceMode(mode: FpsSourceMode) {
        fpsMonitor.setSourceMode(mode)
        viewModelScope.launch { preferencesManager.setFpsSourceMode(mode) }
    }

    fun refreshOverlayPermission(context: Context) {
        _hasOverlayPermission.value = Settings.canDrawOverlays(context)
        _hasUsageStatsPermission.value = gameSpaceManager.hasUsageStatsPermission()
    }

    fun openUsageAccessSettings(context: Context) {
        if (!gameSpaceManager.openUsageAccessSettings()) {
            _snackbarEvents.tryEmit("Tidak dapat membuka pengaturan Akses Penggunaan.")
        }
    }

    fun setGameTurboMonitorEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                preferencesManager.setGameTurboMonitorEnabled(false)
                GameTurboService.stop(context)
                _snackbarEvents.tryEmit("Game Turbo & Game Panel dinonaktifkan.")
                return@launch
            }
            if (!Settings.canDrawOverlays(context)) {
                _hasOverlayPermission.value = false
                openOverlayPermissionSettings(context)
                _snackbarEvents.tryEmit("Izinkan 'Tampilkan di atas aplikasi lain' untuk Game Panel mengambang.")
                return@launch
            }
            _hasOverlayPermission.value = true
            preferencesManager.setGameTurboMonitorEnabled(true)
            GameTurboService.startMonitor(context)
            val usageGranted = gameSpaceManager.hasUsageStatsPermission()
            _hasUsageStatsPermission.value = usageGranted
            _snackbarEvents.tryEmit(
                if (usageGranted) {
                    "Game Turbo aktif! Game Panel akan muncul otomatis saat game dibuka."
                } else {
                    "Game Turbo aktif. Izinkan 'Akses Penggunaan' untuk deteksi otomatis dari Home."
                }
            )
        }
    }

    fun setGamePanelAutoExpand(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setGamePanelAutoExpand(enabled) }
    }

    fun showGameTurboPanelNow(context: Context) {
        if (!Settings.canDrawOverlays(context)) {
            _hasOverlayPermission.value = false
            openOverlayPermissionSettings(context)
            _snackbarEvents.tryEmit("Izinkan 'Tampilkan di atas aplikasi lain' untuk membuka Game Panel.")
            return
        }
        _hasOverlayPermission.value = true
        viewModelScope.launch { preferencesManager.setGameTurboMonitorEnabled(true) }
        GameTurboService.showPanelPreview(context)
    }

    fun toggleSystemFpsOverlay(context: Context, enable: Boolean) {
        if (!enable) {
            FpsOverlayService.stop(context)
            _snackbarEvents.tryEmit("FPS Overlay sistem dihentikan.")
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            _hasOverlayPermission.value = false
            openOverlayPermissionSettings(context)
            _snackbarEvents.tryEmit("Izinkan 'Tampilkan di atas aplikasi lain' untuk mengaktifkan FPS Overlay sistem.")
            return
        }
        _hasOverlayPermission.value = true
        val started = FpsOverlayService.start(context)
        if (started) {
            _snackbarEvents.tryEmit("FPS Overlay mengambang diaktifkan.")
        }
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            openDeveloperSettings(context)
        }
    }

    fun refreshGameSpaceState() {
        viewModelScope.launch(Dispatchers.IO) {
            _gameTelemetry.value = gameSpaceManager.readTelemetry()
            refreshInstalledGamesInternal()
        }
    }

    private suspend fun refreshInstalledGamesInternal() {
        val pinned = preferences.value.pinnedGamePackages
        _installedApps.value = gameSpaceManager.loadLauncherApps(pinned)
    }

    fun setGameSpaceEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setGameSpaceEnabled(enabled)
            val prefs = preferences.value
            if (enabled) {
                if (prefs.gameDndEnabled && gameSpaceManager.hasDndPermission()) {
                    gameSpaceManager.setDoNotDisturb(true)
                }
                if (prefs.gameAutoFpsOverlay) {
                    if (Settings.canDrawOverlays(context)) {
                        FpsOverlayService.start(context)
                    } else {
                        preferencesManager.setShowInAppFpsOverlay(true)
                    }
                }
                applyGameTuningIfBridgeReady(enableGameMode = true, targetPackage = null)
                _snackbarEvents.tryEmit("Mode Game Space (${prefs.gameProfile.label}) diaktifkan.")
            } else {
                if (gameSpaceManager.hasDndPermission()) {
                    gameSpaceManager.setDoNotDisturb(false)
                }
                if (prefs.gameAutoFpsOverlay) {
                    FpsOverlayService.stop(context)
                    preferencesManager.setShowInAppFpsOverlay(false)
                }
                applyGameTuningIfBridgeReady(enableGameMode = false, targetPackage = null)
                _snackbarEvents.tryEmit("Mode Game Space dinonaktifkan.")
            }
            _gameTelemetry.value = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
        }
    }

    fun setGameProfile(profile: GamePerformanceProfile) {
        viewModelScope.launch {
            preferencesManager.setGameProfile(profile)
            if (preferences.value.gameSpaceEnabled) {
                applyGameTuningIfBridgeReady(enableGameMode = true, targetPackage = null)
            }
            _snackbarEvents.tryEmit("Profil Game Space: ${profile.label}")
        }
    }

    fun setGameDndEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setGameDndEnabled(enabled)
            if (!gameSpaceManager.hasDndPermission()) {
                if (enabled) {
                    _snackbarEvents.tryEmit("Aktifkan izin Jangan Ganggu untuk mode fokus penuh.")
                }
                return@launch
            }
            if (preferences.value.gameSpaceEnabled || !enabled) {
                gameSpaceManager.setDoNotDisturb(enabled)
                _gameTelemetry.value = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
            }
        }
    }

    fun openDndSettings() {
        if (!gameSpaceManager.openDndPermissionSettings()) {
            _snackbarEvents.tryEmit("Tidak dapat membuka pengaturan Jangan Ganggu.")
        }
    }

    fun setGameKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setGameKeepScreenOn(enabled) }
    }

    fun setGameAutoFpsOverlay(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setGameAutoFpsOverlay(enabled) }
    }

    fun setGameFastAnimations(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setGameFastAnimations(enabled)
            if (preferences.value.gameSpaceEnabled) {
                applyGameTuningIfBridgeReady(enableGameMode = true, targetPackage = null)
            }
        }
    }

    fun setMediaVolume(volume: Int) {
        gameSpaceManager.setMediaVolume(volume)
        _gameTelemetry.value = gameSpaceManager.readTelemetry()
    }

    fun togglePinnedGame(packageName: String) {
        viewModelScope.launch {
            val updated = preferences.value.pinnedGamePackages.toMutableSet()
            if (!updated.add(packageName)) {
                updated.remove(packageName)
            }
            preferencesManager.setPinnedGamePackages(updated)
            _installedApps.value = withContext(Dispatchers.IO) {
                gameSpaceManager.loadLauncherApps(updated)
            }
        }
    }

    fun boostGameRam() {
        if (_isBoostingRam.value) return
        viewModelScope.launch {
            _isBoostingRam.value = true
            try {
                val targetPkgs = withContext(Dispatchers.IO) {
                    _installedApps.value
                        .filter { !it.isPinned && !it.isDetectedGame }
                        .map { it.packageName }
                }
                val localFreedMb = withContext(Dispatchers.IO) {
                    gameSpaceManager.trimLocalBackgroundRam(targetPkgs)
                }

                val isBridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
                    shizukuStatus.value.isReady
                if (isBridgeReady && !_isExecuting.value) {
                    runSilentBridgeScript(
                        scriptName = "Game Space RAM Boost",
                        commandPreview = "am kill-all && pm trim-caches 512M",
                        scriptContent = GameSpaceManager.buildRamBoostScript()
                    )
                }

                val updated = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
                _gameTelemetry.value = updated
                val msg = if (localFreedMb > 0) {
                    "RAM dibersihkan (+${localFreedMb} MB tersedia • sisa ${updated.availableRamMb} MB)"
                } else {
                    "Optimasi RAM selesai (${updated.availableRamMb} MB tersedia)"
                }
                _snackbarEvents.tryEmit(msg)
            } finally {
                _isBoostingRam.value = false
            }
        }
    }

    fun launchGameInSpace(context: Context, game: InstalledGameApp) {
        viewModelScope.launch {
            val prefs = preferences.value
            if (!prefs.gameSpaceEnabled) {
                preferencesManager.setGameSpaceEnabled(true)
            }
            if (prefs.gameDndEnabled && gameSpaceManager.hasDndPermission()) {
                gameSpaceManager.setDoNotDisturb(true)
            }
            if (prefs.gameAutoFpsOverlay) {
                if (Settings.canDrawOverlays(context)) {
                    FpsOverlayService.start(context)
                } else {
                    preferencesManager.setShowInAppFpsOverlay(true)
                }
            }
            applyGameTuningIfBridgeReady(enableGameMode = true, targetPackage = game.packageName)
            if (Settings.canDrawOverlays(context)) {
                preferencesManager.setGameTurboMonitorEnabled(true)
                GameTurboService.notifyGameLaunched(context, game.packageName, game.appName)
            }
            val launched = gameSpaceManager.launchApp(game.packageName)
            if (launched) {
                _snackbarEvents.tryEmit("Meluncurkan ${game.appName} dengan Game Turbo Panel")
            } else {
                _snackbarEvents.tryEmit("Gagal membuka ${game.appName}.")
            }
        }
    }

    private suspend fun applyGameTuningIfBridgeReady(enableGameMode: Boolean, targetPackage: String?) {
        val isBridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
            shizukuStatus.value.isReady
        if (!isBridgeReady || _isExecuting.value) return
        val prefs = preferences.value
        val script = GameSpaceManager.buildTuningScript(
            profile = prefs.gameProfile,
            fastAnimations = prefs.gameFastAnimations,
            targetGamePackage = targetPackage,
            enableGameMode = enableGameMode
        )
        runSilentBridgeScript(
            scriptName = "Game Space Tuning (${prefs.gameProfile.label})",
            commandPreview = if (targetPackage != null) "cmd game mode ... $targetPackage" else "game_space_tune.sh",
            scriptContent = script
        )
    }

    private suspend fun runSilentBridgeScript(
        scriptName: String,
        commandPreview: String,
        scriptContent: String
    ) {
        val backend = resolveActiveBackend()
        val endpoint = activeEndpointLabel(backend)
        val startMs = System.currentTimeMillis()
        val outputCapture = StringBuilder()
        var exitCode = -1

        appendTerminalLine("$ [${backend.label}] # $scriptName", TerminalLine.Kind.COMMAND)
        runCatching {
            streamScript(scriptContent, backend).collect { event ->
                when (event) {
                    is ShellStreamEvent.Stdout -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDOUT)
                    }
                    is ShellStreamEvent.Stderr -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDERR)
                    }
                    is ShellStreamEvent.Info -> appendTerminalLine(event.text, TerminalLine.Kind.INFO)
                    is ShellStreamEvent.Completed -> exitCode = event.exitCode
                }
            }
        }
        val durationMs = System.currentTimeMillis() - startMs
        repository.insertLog(
            ExecutionLogEntity(
                scriptId = null,
                scriptName = scriptName,
                commandPreview = commandPreview,
                targetEndpoint = endpoint,
                exitCode = exitCode,
                output = outputCapture.toString().ifBlank { "(selesai)" },
                durationMs = durationMs,
                isAutoRun = false
            )
        )
    }

    fun refreshShizukuStatus() {
        shizukuManager.refreshStatus()
    }

    fun requestShizukuPermission() {
        val triggered = shizukuManager.requestPermission()
        if (!triggered) {
            _snackbarEvents.tryEmit("Layanan Shizuku belum aktif. Aktifkan via Wireless ADB terlebih dahulu.")
        }
    }

    fun openShizukuApp() {
        if (!shizukuManager.openShizukuApp()) {
            _snackbarEvents.tryEmit("Aplikasi Shizuku (moe.shizuku.privileged.api) belum terpasang.")
        }
    }

    fun activateShizukuViaAdb() {
        if (_isExecuting.value) {
            _snackbarEvents.tryEmit("Masih ada proses yang berjalan.")
            return
        }
        if (connectionState.value !is AdbConnectionState.Connected) {
            _snackbarEvents.tryEmit("Hubungkan Wireless Debugging ADB terlebih dahulu untuk mengaktifkan Shizuku.")
            return
        }
        executionJob = viewModelScope.launch {
            activateShizukuInternal()
        }
    }

    private suspend fun activateShizukuInternal() {
        val conn = connectionState.value
        if (conn !is AdbConnectionState.Connected) return

        _isExecuting.value = true
        val startMs = System.currentTimeMillis()
        val outputCapture = StringBuilder()
        var exitCode = -1

        appendTerminalLine("$ sh shizuku_activate.sh  # Aktivasi Shizuku", TerminalLine.Kind.COMMAND)
        try {
            adbClient.executeScript(shizukuManager.buildActivationScript()).collect { event ->
                when (event) {
                    is ShellStreamEvent.Stdout -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDOUT)
                    }
                    is ShellStreamEvent.Stderr -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDERR)
                    }
                    is ShellStreamEvent.Info -> appendTerminalLine(event.text, TerminalLine.Kind.INFO)
                    is ShellStreamEvent.Completed -> exitCode = event.exitCode
                }
            }
        } finally {
            val durationMs = System.currentTimeMillis() - startMs
            _isExecuting.value = false
            _lastExitCode.value = exitCode
            _lastDurationMs.value = durationMs

            delay(400)
            shizukuManager.refreshStatus()

            val msg = if (exitCode == 0) {
                "Aktivasi Shizuku selesai (exit=0). Periksa status Binder atau minta izin."
            } else {
                "Aktivasi Shizuku selesai dengan kode exit=$exitCode."
            }
            appendTerminalLine(msg, if (exitCode == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR)
            _snackbarEvents.tryEmit(msg)

            repository.insertLog(
                ExecutionLogEntity(
                    scriptId = null,
                    scriptName = "Aktivasi Shizuku",
                    commandPreview = "sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh",
                    targetEndpoint = "${conn.host}:${conn.port}",
                    exitCode = exitCode,
                    output = outputCapture.toString().ifBlank { "(tidak ada output)" },
                    durationMs = durationMs,
                    isAutoRun = false
                )
            )
        }
    }

    private fun resolveActiveBackend(): ExecutionBackend {
        return when (preferences.value.executionBackend) {
            ExecutionBackend.ADB_WIRELESS -> ExecutionBackend.ADB_WIRELESS
            ExecutionBackend.SHIZUKU -> ExecutionBackend.SHIZUKU
            ExecutionBackend.AUTO -> {
                when {
                    connectionState.value is AdbConnectionState.Connected -> ExecutionBackend.ADB_WIRELESS
                    shizukuStatus.value.isReady -> ExecutionBackend.SHIZUKU
                    else -> ExecutionBackend.ADB_WIRELESS
                }
            }
        }
    }

    private fun activeEndpointLabel(backend: ExecutionBackend): String {
        return when (backend) {
            ExecutionBackend.ADB_WIRELESS -> {
                val conn = connectionState.value
                if (conn is AdbConnectionState.Connected) "ADB ${conn.host}:${conn.port}" else "ADB Offline"
            }
            ExecutionBackend.SHIZUKU -> {
                val st = shizukuStatus.value
                if (st.isReady) "Shizuku (${st.privilegeLabel})" else "Shizuku Belum Siap"
            }
            ExecutionBackend.AUTO -> "Otomatis"
        }
    }

    private fun streamScript(scriptContent: String, backend: ExecutionBackend): Flow<ShellStreamEvent> {
        return when (backend) {
            ExecutionBackend.SHIZUKU -> shizukuManager.executeScript(scriptContent)
            ExecutionBackend.ADB_WIRELESS, ExecutionBackend.AUTO -> adbClient.executeScript(scriptContent)
        }
    }

    private fun streamCommand(command: String, backend: ExecutionBackend): Flow<ShellStreamEvent> {
        return when (backend) {
            ExecutionBackend.SHIZUKU -> shizukuManager.executeCommand(command)
            ExecutionBackend.ADB_WIRELESS, ExecutionBackend.AUTO -> adbClient.executeCommand(command)
        }
    }

    fun runScript(script: ShellScriptEntity, isAuto: Boolean = false) {
        if (_isExecuting.value) {
            _snackbarEvents.tryEmit("Masih ada perintah yang berjalan. Hentikan atau tunggu selesai.")
            return
        }
        executionJob = viewModelScope.launch {
            executeSingleScriptInternal(script, isAuto)
        }
    }

    fun runAllAutoRunScripts() {
        if (_isExecuting.value) {
            _snackbarEvents.tryEmit("Eksekusi lain sedang berjalan.")
            return
        }
        executionJob = viewModelScope.launch {
            val autoScripts = repository.getAutoRunScripts()
            if (autoScripts.isEmpty()) {
                _snackbarEvents.tryEmit("Tidak ada skrip yang ditandai Auto-Run.")
                return@launch
            }
            runAutoRunQueueInternal(autoScripts, isAuto = false)
        }
    }

    private suspend fun runAutoRunQueueInternal(queue: List<ShellScriptEntity>, isAuto: Boolean) {
        appendTerminalLine(
            "=== Menjalankan ${queue.size} skrip otomatis (${if (isAuto) "Auto-Connect" else "Manual Queue"}) ===",
            TerminalLine.Kind.INFO
        )
        for (script in queue) {
            executeSingleScriptInternal(script, isAuto)
        }
        appendTerminalLine("=== Antrean skrip otomatis selesai ===", TerminalLine.Kind.INFO)
    }

    private suspend fun executeSingleScriptInternal(script: ShellScriptEntity, isAuto: Boolean) {
        val backend = resolveActiveBackend()
        val endpoint = activeEndpointLabel(backend)
        _isExecuting.value = true
        val startMs = System.currentTimeMillis()
        val outputCapture = StringBuilder()
        var exitCode = -1

        appendTerminalLine("$ sh ${script.fileName}  # [${backend.label}] ${script.name}", TerminalLine.Kind.COMMAND)

        try {
            streamScript(script.content, backend).collect { event ->
                when (event) {
                    is ShellStreamEvent.Stdout -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDOUT)
                    }
                    is ShellStreamEvent.Stderr -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDERR)
                    }
                    is ShellStreamEvent.Info -> {
                        appendTerminalLine(event.text, TerminalLine.Kind.INFO)
                    }
                    is ShellStreamEvent.Completed -> {
                        exitCode = event.exitCode
                    }
                }
            }
        } finally {
            val durationMs = System.currentTimeMillis() - startMs
            _isExecuting.value = false
            _lastExitCode.value = exitCode
            _lastDurationMs.value = durationMs

            appendTerminalLine(
                "[Selesai] ${script.fileName} • exit=$exitCode (${durationMs}ms)",
                if (exitCode == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR
            )

            repository.recordScriptRun(script.id, exitCode)
            repository.insertLog(
                ExecutionLogEntity(
                    scriptId = script.id,
                    scriptName = script.name,
                    commandPreview = "sh ${script.fileName}",
                    targetEndpoint = endpoint,
                    exitCode = exitCode,
                    output = outputCapture.toString().ifBlank { "(tidak ada output)" },
                    durationMs = durationMs,
                    isAutoRun = isAuto
                )
            )
        }
    }

    fun runShellCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        if (_isExecuting.value) {
            _snackbarEvents.tryEmit("Masih ada perintah yang berjalan.")
            return
        }

        executionJob = viewModelScope.launch {
            val backend = resolveActiveBackend()
            val endpoint = activeEndpointLabel(backend)
            _isExecuting.value = true
            val startMs = System.currentTimeMillis()
            val outputCapture = StringBuilder()
            var exitCode = -1

            appendTerminalLine("$ [${backend.label}] $trimmed", TerminalLine.Kind.COMMAND)

            try {
                streamCommand(trimmed, backend).collect { event ->
                    when (event) {
                        is ShellStreamEvent.Stdout -> {
                            outputCapture.append(event.text)
                            appendOutputChunk(event.text, TerminalLine.Kind.STDOUT)
                        }
                        is ShellStreamEvent.Stderr -> {
                            outputCapture.append(event.text)
                            appendOutputChunk(event.text, TerminalLine.Kind.STDERR)
                        }
                        is ShellStreamEvent.Info -> {
                            appendTerminalLine(event.text, TerminalLine.Kind.INFO)
                        }
                        is ShellStreamEvent.Completed -> {
                            exitCode = event.exitCode
                        }
                    }
                }
            } finally {
                val durationMs = System.currentTimeMillis() - startMs
                _isExecuting.value = false
                _lastExitCode.value = exitCode
                _lastDurationMs.value = durationMs

                appendTerminalLine(
                    "[exit=$exitCode • ${durationMs}ms]",
                    if (exitCode == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR
                )

                repository.insertLog(
                    ExecutionLogEntity(
                        scriptId = null,
                        scriptName = "Perintah Terminal",
                        commandPreview = trimmed,
                        targetEndpoint = endpoint,
                        exitCode = exitCode,
                        output = outputCapture.toString().ifBlank { "(tidak ada output)" },
                        durationMs = durationMs,
                        isAutoRun = false
                    )
                )
            }
        }
    }

    fun cancelExecution() {
        executionJob?.cancel()
        executionJob = null
        _isExecuting.value = false
        appendTerminalLine("^C Eksekusi dihentikan oleh pengguna.", TerminalLine.Kind.STDERR)
    }

    fun clearTerminal() {
        _terminalLines.value = listOf(
            TerminalLine(
                id = lineIdCounter++,
                text = "Konsol dibersihkan.",
                kind = TerminalLine.Kind.INFO
            )
        )
        _lastExitCode.value = null
        _lastDurationMs.value = null
    }

    fun saveScript(
        existingId: Long = 0L,
        name: String,
        fileName: String,
        description: String,
        category: ScriptCategory,
        content: String,
        autoRunOnConnect: Boolean
    ) {
        viewModelScope.launch {
            val sanitizedFileName = fileName.trim().ifEmpty { "custom_script.sh" }.let {
                if (it.endsWith(".sh")) it else "$it.sh"
            }
            repository.saveScript(
                ShellScriptEntity(
                    id = existingId,
                    name = name.trim().ifEmpty { sanitizedFileName },
                    fileName = sanitizedFileName,
                    description = description.trim(),
                    category = category,
                    content = content,
                    autoRunOnConnect = autoRunOnConnect
                )
            )
            _snackbarEvents.tryEmit("Skrip $sanitizedFileName disimpan.")
        }
    }

    fun toggleScriptAutoRun(script: ShellScriptEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoRun(script.id, enabled)
        }
    }

    fun deleteScript(script: ShellScriptEntity) {
        viewModelScope.launch {
            repository.deleteScript(script.id)
            _snackbarEvents.tryEmit("Skrip ${script.fileName} dihapus.")
        }
    }

    fun loadShellFromUris(contentResolver: ContentResolver, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ShellPackageLoader.loadFromUris(contentResolver, uris)
            }
            if (result.errorMessage != null && result.candidates.isEmpty()) {
                _snackbarEvents.tryEmit(result.errorMessage)
                return@launch
            }

            if (!result.isZipArchive && result.candidates.size == 1) {
                val single = result.candidates.first()
                repository.saveScript(
                    ShellScriptEntity(
                        name = single.name,
                        fileName = single.fileName,
                        description = "Dimuat dari ${single.sourcePath}",
                        category = single.category,
                        content = single.content,
                        autoRunOnConnect = false
                    )
                )
                _snackbarEvents.tryEmit("Berhasil memuat skrip ${single.fileName}")
            } else {
                _pendingShellLoad.value = result
            }
        }
    }

    fun toggleLoadedCandidate(candidateId: String) {
        val current = _pendingShellLoad.value ?: return
        _pendingShellLoad.value = current.copy(
            candidates = current.candidates.map { candidate ->
                if (candidate.id == candidateId) candidate.copy(selected = !candidate.selected)
                else candidate
            }
        )
    }

    fun setAllLoadedCandidatesSelected(selected: Boolean) {
        val current = _pendingShellLoad.value ?: return
        _pendingShellLoad.value = current.copy(
            candidates = current.candidates.map { it.copy(selected = selected) }
        )
    }

    fun dismissPendingShellLoad() {
        _pendingShellLoad.value = null
    }

    fun confirmPendingShellLoad(autoRun: Boolean, runNow: Boolean = false) {
        val current = _pendingShellLoad.value ?: return
        val chosen = current.candidates.filter { it.selected }
        _pendingShellLoad.value = null
        if (chosen.isEmpty()) return

        viewModelScope.launch {
            val savedEntities = mutableListOf<ShellScriptEntity>()
            for (candidate in chosen) {
                val entity = ShellScriptEntity(
                    name = candidate.name,
                    fileName = candidate.fileName,
                    description = "Dimuat dari ${current.sourceLabel} (${candidate.sourcePath})",
                    category = candidate.category,
                    content = candidate.content,
                    autoRunOnConnect = autoRun
                )
                val insertedId = repository.saveScript(entity)
                savedEntities.add(entity.copy(id = insertedId))
            }
            _snackbarEvents.tryEmit("${savedEntities.size} skrip .sh berhasil dimuat dari ${current.sourceLabel}")

            if (runNow && savedEntities.isNotEmpty() && !_isExecuting.value) {
                runAutoRunQueueInternal(savedEntities, isAuto = false)
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearLogs()
            _snackbarEvents.tryEmit("Riwayat eksekusi dibersihkan.")
        }
    }

    fun restoreDefaultScripts() {
        viewModelScope.launch {
            val restored = repository.restoreDefaultScripts()
            if (restored > 0) {
                _snackbarEvents.tryEmit("$restored skrip bawaan berhasil dipulihkan.")
            } else {
                _snackbarEvents.tryEmit("Semua skrip bawaan sudah tersedia.")
            }
        }
    }

    fun resetRsaIdentity() {
        viewModelScope.launch(Dispatchers.IO) {
            adbClient.disconnect()
            keyManager.resetIdentity()
            _snackbarEvents.tryEmit("Identitas kunci RSA-2048 diperbarui. Silakan pasangkan ulang perangkat.")
        }
    }

    fun sendPairingNotification(context: Context): Boolean {
        val pairingService = discoveredServices.value.firstOrNull {
            it.serviceType == DiscoveredAdbService.ServiceKind.TLS_PAIRING
        }
        return PairingNotificationHelper.showPairingPromptNotification(
            context = context,
            defaultHost = pairingService?.host ?: "127.0.0.1",
            defaultPort = pairingService?.port ?: 0
        )
    }

    fun openDeveloperSettings(context: Context) {
        val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(devIntent) }.onFailure {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    private fun appendOutputChunk(chunk: String, kind: TerminalLine.Kind) {
        val lines = chunk.replace("\r\n", "\n").split('\n')
        val additions = lines.filterIndexed { idx, line ->
            !(idx == lines.lastIndex && line.isEmpty())
        }.map { line ->
            TerminalLine(id = lineIdCounter++, text = line, kind = kind)
        }
        if (additions.isNotEmpty()) {
            _terminalLines.value = (_terminalLines.value + additions).takeLast(600)
        }
    }

    private fun appendTerminalLine(text: String, kind: TerminalLine.Kind) {
        _terminalLines.value = (_terminalLines.value + TerminalLine(
            id = lineIdCounter++,
            text = text,
            kind = kind
        )).takeLast(600)
    }

    override fun onCleared() {
        super.onCleared()
        mdnsDiscovery.stopDiscovery()
        adbClient.disconnect()
        shizukuManager.dispose()
        if (!FpsOverlayService.isOverlayRunning.value) {
            fpsMonitor.stop()
        }
    }
}
