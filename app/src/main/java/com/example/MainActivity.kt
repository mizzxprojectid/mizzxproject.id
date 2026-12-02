package com.example

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.adb.AdbConnectionState
import com.example.ui.ShellBridgeViewModel
import com.example.ui.components.InAppFpsOverlay
import com.example.ui.navigation.ConnectRoute
import com.example.ui.navigation.FeatureRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.ScriptsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.TerminalRoute
import com.example.ui.navigation.TopLevelDestination
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.FeatureScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ScriptsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.ShellBridgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShellBridgeApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShellBridgeApp(
    viewModel: ShellBridgeViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val discoveredServices by viewModel.discoveredServices.collectAsStateWithLifecycle()
    val isDiscovering by viewModel.isDiscovering.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val fpsMetrics by viewModel.fpsMetrics.collectAsStateWithLifecycle()
    val isSystemFpsOverlayRunning by viewModel.isSystemFpsOverlayRunning.collectAsStateWithLifecycle()
    val hasOverlayPermission by viewModel.hasOverlayPermission.collectAsStateWithLifecycle()
    val hasUsageStatsPermission by viewModel.hasUsageStatsPermission.collectAsStateWithLifecycle()
    val isGameTurboRunning by viewModel.isGameTurboRunning.collectAsStateWithLifecycle()
    val activeTurboGameName by viewModel.activeTurboGameName.collectAsStateWithLifecycle()
    val gameTelemetry by viewModel.gameTelemetry.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isBoostingRam by viewModel.isBoostingRam.collectAsStateWithLifecycle()
    val scripts by viewModel.scripts.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val pendingShellLoad by viewModel.pendingShellLoad.collectAsStateWithLifecycle()
    val terminalLines by viewModel.terminalLines.collectAsStateWithLifecycle()
    val isExecuting by viewModel.isExecuting.collectAsStateWithLifecycle()
    val lastExitCode by viewModel.lastExitCode.collectAsStateWithLifecycle()
    val lastDurationMs by viewModel.lastDurationMs.collectAsStateWithLifecycle()
    val pairingState by viewModel.pairingState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshOverlayPermission(context)
                viewModel.refreshShizukuStatus()
                viewModel.refreshGameSpaceState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val keepScreenActive = preferences.gameSpaceEnabled && preferences.gameKeepScreenOn
    DisposableEffect(context, keepScreenActive) {
        val window = (context as? Activity)?.window
        if (keepScreenActive) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(preferences.gameTurboMonitorEnabled, hasOverlayPermission) {
        if (preferences.gameTurboMonitorEnabled &&
            hasOverlayPermission &&
            !isGameTurboRunning
        ) {
            com.example.gamespace.GameTurboService.startMonitor(context)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateTo: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val darkTheme = preferences.darkTheme

    ShellBridgeTheme(darkTheme = darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                val dotColor = when {
                    connectionState is AdbConnectionState.Connected || shizukuStatus.isReady ->
                        MaterialTheme.colorScheme.primary
                    connectionState is AdbConnectionState.Connecting -> MaterialTheme.colorScheme.secondary
                    connectionState is AdbConnectionState.Error -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Mizzx PRIME",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "v1.0 • Wireless Shell & Game Space",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        Surface(
                            color = dotColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, dotColor.copy(alpha = 0.35f)),
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { navigateTo(ConnectRoute) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = dotColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = when {
                                        connectionState is AdbConnectionState.Connected -> "ADB Aktif"
                                        shizukuStatus.isReady -> "Shizuku"
                                        connectionState is AdbConnectionState.Connecting -> "Menyambung"
                                        connectionState is AdbConnectionState.Error -> "Galat"
                                        else -> "Siaga"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = dotColor
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = { viewModel.setDarkTheme(!darkTheme) },
                            modifier = Modifier.testTag("toggle_theme_button")
                        ) {
                            Icon(
                                imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = "Ganti tema terang/gelap"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    FloatingPillBottomBar(
                        currentDestination = currentDestination,
                        onNavigate = navigateTo
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TopLevelDestination.entries.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                        val terminalSelected = currentDestination?.hasRoute(TerminalRoute::class) == true
                        NavigationRailItem(
                            selected = terminalSelected,
                            onClick = { navigateTo(TerminalRoute) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.Terminal,
                                    contentDescription = "Terminal"
                                )
                            },
                            label = { Text("Terminal") },
                            modifier = Modifier.testTag("nav_terminal")
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ConnectRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<ConnectRoute> {
                        ConnectScreen(
                            connectionState = connectionState,
                            discoveredServices = discoveredServices,
                            isDiscovering = isDiscovering,
                            preferences = preferences,
                            shizukuStatus = shizukuStatus,
                            fpsMetrics = fpsMetrics,
                            scriptsCount = scripts.size,
                            pairingState = pairingState,
                            keyFingerprint = viewModel.keyFingerprint,
                            isExecuting = isExecuting,
                            onConnect = viewModel::connectToAdb,
                            onDisconnect = viewModel::disconnectAdb,
                            onPair = viewModel::pairDevice,
                            onClearPairingState = viewModel::clearPairingState,
                            onRestartDiscovery = viewModel::restartDiscovery,
                            onSetAutoActivateShizuku = viewModel::setAutoActivateShizukuOnConnect,
                            onActivateShizukuViaAdb = {
                                viewModel.activateShizukuViaAdb()
                                navigateTo(TerminalRoute)
                            },
                            onRequestShizukuPermission = viewModel::requestShizukuPermission,
                            onRefreshShizuku = viewModel::refreshShizukuStatus,
                            onOpenShizukuApp = viewModel::openShizukuApp,
                            onSendPairingNotification = {
                                viewModel.sendPairingNotification(context)
                            },
                            onOpenDeveloperSettings = {
                                viewModel.openDeveloperSettings(context)
                            },
                            onResetIdentity = viewModel::resetRsaIdentity,
                            onNavigateToScripts = { navigateTo(ScriptsRoute) },
                            onNavigateToFeature = { navigateTo(FeatureRoute) }
                        )
                    }

                    composable<ScriptsRoute> {
                        ScriptsScreen(
                            scripts = scripts,
                            pendingShellLoad = pendingShellLoad,
                            isConnected = (connectionState is AdbConnectionState.Connected) || shizukuStatus.isReady,
                            isExecuting = isExecuting,
                            onRunScript = { script ->
                                viewModel.runScript(script)
                                navigateTo(TerminalRoute)
                            },
                            onToggleAutoRun = viewModel::toggleScriptAutoRun,
                            onSaveScript = viewModel::saveScript,
                            onDeleteScript = viewModel::deleteScript,
                            onLoadShellUris = { uris ->
                                viewModel.loadShellFromUris(context.contentResolver, uris)
                            },
                            onToggleLoadedCandidate = viewModel::toggleLoadedCandidate,
                            onSetAllLoadedCandidatesSelected = viewModel::setAllLoadedCandidatesSelected,
                            onConfirmLoadedShell = { autoRun, runNow ->
                                viewModel.confirmPendingShellLoad(autoRun, runNow)
                                if (runNow) navigateTo(TerminalRoute)
                            },
                            onDismissLoadedShell = viewModel::dismissPendingShellLoad
                        )
                    }

                    composable<TerminalRoute> {
                        TerminalScreen(
                            connectionState = connectionState,
                            shizukuStatus = shizukuStatus,
                            executionBackend = preferences.executionBackend,
                            terminalLines = terminalLines,
                            isExecuting = isExecuting,
                            lastExitCode = lastExitCode,
                            lastDurationMs = lastDurationMs,
                            fontSizeSp = preferences.terminalFontSizeSp,
                            onRunCommand = viewModel::runShellCommand,
                            onStopExecution = viewModel::cancelExecution,
                            onClearTerminal = viewModel::clearTerminal
                        )
                    }

                    composable<FeatureRoute> {
                        FeatureScreen(
                            fpsMetrics = fpsMetrics,
                            gameTelemetry = gameTelemetry,
                            installedApps = installedApps,
                            isBoostingRam = isBoostingRam,
                            preferences = preferences,
                            systemOverlayRunning = isSystemFpsOverlayRunning,
                            hasOverlayPermission = hasOverlayPermission,
                            hasUsageStatsPermission = hasUsageStatsPermission,
                            isGameTurboRunning = isGameTurboRunning,
                            activeTurboGameName = activeTurboGameName,
                            isAdbConnected = connectionState is AdbConnectionState.Connected,
                            isShizukuReady = shizukuStatus.isReady,
                            onToggleInAppOverlay = viewModel::setInAppFpsOverlay,
                            onToggleSystemOverlay = { enable ->
                                viewModel.toggleSystemFpsOverlay(context, enable)
                            },
                            onSelectSourceMode = viewModel::setFpsSourceMode,
                            onOpenOverlaySettings = {
                                viewModel.openOverlayPermissionSettings(context)
                            },
                            onOpenUsageAccessSettings = {
                                viewModel.openUsageAccessSettings(context)
                            },
                            onToggleGameSpace = { enable ->
                                viewModel.setGameSpaceEnabled(context, enable)
                            },
                            onToggleGameTurbo = { enable ->
                                viewModel.setGameTurboMonitorEnabled(context, enable)
                            },
                            onToggleAutoExpandPanel = viewModel::setGamePanelAutoExpand,
                            onShowGamePanelNow = {
                                viewModel.showGameTurboPanelNow(context)
                            },
                            onSelectGameProfile = viewModel::setGameProfile,
                            onToggleGameDnd = viewModel::setGameDndEnabled,
                            onOpenDndSettings = viewModel::openDndSettings,
                            onToggleGameKeepScreenOn = viewModel::setGameKeepScreenOn,
                            onToggleGameAutoFpsOverlay = viewModel::setGameAutoFpsOverlay,
                            onToggleGameFastAnimations = viewModel::setGameFastAnimations,
                            onSetMediaVolume = viewModel::setMediaVolume,
                            onBoostGameRam = viewModel::boostGameRam,
                            onTogglePinnedGame = viewModel::togglePinnedGame,
                            onLaunchGame = { game ->
                                viewModel.launchGameInSpace(context, game)
                            }
                        )
                    }

                    composable<HistoryRoute> {
                        HistoryScreen(
                            logs = logs,
                            onClearHistory = viewModel::clearHistory
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            preferences = preferences,
                            keyFingerprint = viewModel.keyFingerprint,
                            scriptsCount = scripts.size,
                            logsCount = logs.size,
                            hasOverlayPermission = hasOverlayPermission,
                            onSetDarkTheme = viewModel::setDarkTheme,
                            onSetTerminalFontSize = viewModel::setTerminalFontSizeSp,
                            onSetAutoConnectMdns = viewModel::setAutoConnectMdns,
                            onSetAutoRunScripts = viewModel::setAutoRunScriptsOnConnect,
                            onSetAutoActivateShizuku = viewModel::setAutoActivateShizukuOnConnect,
                            onSetExecutionBackend = viewModel::setExecutionBackend,
                            onResetRsaIdentity = viewModel::resetRsaIdentity,
                            onOpenDeveloperSettings = { viewModel.openDeveloperSettings(context) },
                            onOpenOverlaySettings = { viewModel.openOverlayPermissionSettings(context) },
                            onOpenDndSettings = viewModel::openDndSettings,
                            onRestoreDefaultScripts = viewModel::restoreDefaultScripts,
                            onClearHistory = viewModel::clearHistory,
                            onClearTerminal = {
                                viewModel.clearTerminal()
                                navigateTo(TerminalRoute)
                            }
                        )
                    }
                }
            }
        }

        if (preferences.showInAppFpsOverlay) {
            InAppFpsOverlay(
                metrics = fpsMetrics,
                onClose = { viewModel.setInAppFpsOverlay(false) }
            )
        }
        }
    }
}

@Composable
private fun FloatingPillBottomBar(
    currentDestination: androidx.navigation.NavDestination?,
    onNavigate: (Any) -> Unit
) {
    val terminalSelected = currentDestination?.hasRoute(TerminalRoute::class) == true

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopLevelDestination.entries.forEach { dest ->
                    val selected = currentDestination?.hasRoute(dest.route::class) == true
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onNavigate(dest.route) }
                            .minimumInteractiveComponentSize()
                            .testTag(dest.testTag)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.label,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        Surface(
            shape = CircleShape,
            color = if (terminalSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .clickable { onNavigate(TerminalRoute) }
                .testTag("nav_terminal")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Terminal,
                    contentDescription = "Terminal",
                    tint = if (terminalSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
