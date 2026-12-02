package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.adb.AdbConnectionState
import com.example.adb.DiscoveredAdbService
import com.example.data.WirelessPreferences
import com.example.overlay.FpsMetrics
import com.example.shizuku.ShizukuStatus
import com.example.ui.PairingUiState
import com.example.ui.theme.MonoFontFamily

@Composable
fun ConnectScreen(
    connectionState: AdbConnectionState,
    discoveredServices: List<DiscoveredAdbService>,
    isDiscovering: Boolean,
    preferences: WirelessPreferences,
    shizukuStatus: ShizukuStatus,
    fpsMetrics: FpsMetrics,
    scriptsCount: Int,
    pairingState: PairingUiState,
    keyFingerprint: String,
    isExecuting: Boolean,
    onConnect: (String, Int) -> Unit,
    onDisconnect: () -> Unit,
    onPair: (String, Int, String) -> Unit,
    onClearPairingState: () -> Unit,
    onRestartDiscovery: () -> Unit,
    onSetAutoActivateShizuku: (Boolean) -> Unit,
    onActivateShizukuViaAdb: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshShizuku: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onSendPairingNotification: () -> Boolean,
    onOpenDeveloperSettings: () -> Unit,
    onResetIdentity: () -> Unit,
    onNavigateToScripts: () -> Unit,
    onNavigateToFeature: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPairingSheet by rememberSaveable { mutableStateOf(false) }
    var showManualConnectSheet by rememberSaveable { mutableStateOf(false) }
    var showBridgeSheet by rememberSaveable { mutableStateOf(false) }

    var pairHost by rememberSaveable { mutableStateOf(preferences.lastHost) }
    var pairPort by rememberSaveable { mutableStateOf("") }
    var pairCode by rememberSaveable { mutableStateOf("") }

    var manualHost by rememberSaveable { mutableStateOf(preferences.lastHost) }
    var manualPort by rememberSaveable { mutableStateOf(preferences.lastConnectPort.toString()) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSendPairingNotification()
        }
    }

    val openManualConnectAction: () -> Unit = {
        manualHost = preferences.lastHost
        manualPort = preferences.lastConnectPort.toString()
        showManualConnectSheet = true
    }

    val openPairingAction: () -> Unit = {
        val discoveredPair = discoveredServices.firstOrNull {
            it.serviceType == DiscoveredAdbService.ServiceKind.TLS_PAIRING
        }
        pairHost = discoveredPair?.host ?: preferences.lastHost
        pairPort = discoveredPair?.port?.toString() ?: ""
        onClearPairingState()
        showPairingSheet = true
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HomeHeroStatusCard(
                    connectionState = connectionState,
                    shizukuStatus = shizukuStatus,
                    fpsMetrics = fpsMetrics,
                    scriptsCount = scriptsCount,
                    discoveredCount = discoveredServices.size,
                    gameSpaceActive = preferences.gameSpaceEnabled,
                    gameProfileLabel = preferences.gameProfile.label,
                    onOpenBridgeAndMdns = { showBridgeSheet = true },
                    onPrimaryAction = {
                        if (connectionState is AdbConnectionState.Connected ||
                            connectionState is AdbConnectionState.Connecting
                        ) {
                            onDisconnect()
                        } else {
                            openManualConnectAction()
                        }
                    },
                    onScriptsClick = onNavigateToScripts,
                    onFeatureClick = onNavigateToFeature
                )
            }

            // Simple quick connection actions directly on Home
            item {
                HomeQuickConnectionRow(
                    isConnectedOrConnecting = connectionState is AdbConnectionState.Connected ||
                        connectionState is AdbConnectionState.Connecting,
                    onConnectOrDisconnect = {
                        if (connectionState is AdbConnectionState.Connected ||
                            connectionState is AdbConnectionState.Connecting
                        ) {
                            onDisconnect()
                        } else {
                            openManualConnectAction()
                        }
                    },
                    onOpenPairing = openPairingAction,
                    onSendPairingNotif = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val sent = onSendPairingNotification()
                            if (!sent) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            onSendPairingNotification()
                        }
                    },
                    onOpenDevSettings = onOpenDeveloperSettings
                )
            }

            item {
                Text(
                    text = "Informasi Perangkat",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            item {
                DeviceInformationCard(keyFingerprint = keyFingerprint)
            }
        }
    }

    if (showBridgeSheet) {
        BridgeAndMdnsSheet(
            shizukuStatus = shizukuStatus,
            isAdbConnected = connectionState is AdbConnectionState.Connected,
            isExecuting = isExecuting,
            isDiscovering = isDiscovering,
            discoveredServices = discoveredServices,
            autoActivateShizuku = preferences.autoActivateShizukuOnConnect,
            keyFingerprint = keyFingerprint,
            onToggleAutoActivate = onSetAutoActivateShizuku,
            onActivateShizukuViaAdb = onActivateShizukuViaAdb,
            onRequestShizukuPermission = onRequestShizukuPermission,
            onRefreshShizuku = onRefreshShizuku,
            onOpenShizukuApp = onOpenShizukuApp,
            onRestartDiscovery = onRestartDiscovery,
            onConnectDiscovered = { service ->
                showBridgeSheet = false
                if (service.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT) {
                    onConnect(service.host, service.port)
                } else {
                    pairHost = service.host
                    pairPort = service.port.toString()
                    onClearPairingState()
                    showPairingSheet = true
                }
            },
            onResetIdentity = onResetIdentity,
            onDismiss = { showBridgeSheet = false }
        )
    }

    if (showPairingSheet) {
        WirelessPairingSheet(
            pairHost = pairHost,
            pairPort = pairPort,
            pairCode = pairCode,
            pairingState = pairingState,
            onPairHostChange = { pairHost = it },
            onPairPortChange = { pairPort = it },
            onPairCodeChange = { pairCode = it },
            onPairSubmit = {
                onPair(pairHost.trim(), pairPort.toInt(), pairCode)
            },
            onDismiss = { showPairingSheet = false }
        )
    }

    if (showManualConnectSheet) {
        ManualConnectSheet(
            manualHost = manualHost,
            manualPort = manualPort,
            onManualHostChange = { manualHost = it },
            onManualPortChange = { manualPort = it },
            onConnectSubmit = {
                val port = manualPort.toIntOrNull() ?: return@ManualConnectSheet
                showManualConnectSheet = false
                onConnect(manualHost.trim(), port)
            },
            onDismiss = { showManualConnectSheet = false }
        )
    }
}

@Composable
private fun HomeHeroStatusCard(
    connectionState: AdbConnectionState,
    shizukuStatus: ShizukuStatus,
    fpsMetrics: FpsMetrics,
    scriptsCount: Int,
    discoveredCount: Int,
    gameSpaceActive: Boolean,
    gameProfileLabel: String,
    onOpenBridgeAndMdns: () -> Unit,
    onPrimaryAction: () -> Unit,
    onScriptsClick: () -> Unit,
    onFeatureClick: () -> Unit
) {
    val isConnected = connectionState is AdbConnectionState.Connected
    val isConnecting = connectionState is AdbConnectionState.Connecting
    val isActive = isConnected || shizukuStatus.isReady

    val accent = when {
        isConnected -> MaterialTheme.colorScheme.primary
        shizukuStatus.isReady -> MaterialTheme.colorScheme.tertiary
        isConnecting -> MaterialTheme.colorScheme.secondary
        connectionState is AdbConnectionState.Error -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.tertiary
    }

    val bridgeDotColor = when {
        shizukuStatus.isReady -> MaterialTheme.colorScheme.primary
        discoveredCount > 0 -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = if (isActive) 0.55f else 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_hero_card")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = if (isActive) 0.26f else 0.14f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                            )
                        )
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_art_1796161224703),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = if (isActive) 0.58f else 0.45f,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.Black,
                                        Color.Black.copy(alpha = 0.72f),
                                        Color.Black.copy(alpha = 0.25f)
                                    ),
                                    center = Offset(size.width * 0.68f, size.height * 0.5f),
                                    radius = size.maxDimension * 0.75f
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                )

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = when {
                                    isConnected -> "Berjalan"
                                    shizukuStatus.isReady -> "Shizuku"
                                    isConnecting -> "Menyambung"
                                    connectionState is AdbConnectionState.Error -> "Galat"
                                    else -> "Siaga"
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accent.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isConnected) "TLS" else if (shizukuStatus.isReady) "SHZ" else "ADB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier.padding(start = 7.dp, end = 5.dp, top = 3.dp, bottom = 3.dp)
                                    )
                                    Surface(
                                        color = accent,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                isConnected -> "${connectionState.port}"
                                                shizukuStatus.isReady -> shizukuStatus.privilegeLabel
                                                else -> "Off"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Side-by-side: Shizuku/mDNS control button + On/Off Power button
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
                                border = BorderStroke(1.dp, bridgeDotColor.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(onClick = onOpenBridgeAndMdns)
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_bridge_mdns_sheet_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AdminPanelSettings,
                                        contentDescription = "Kontrol Shizuku Bridge dan mDNS",
                                        tint = bridgeDotColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Filled.Radar,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(onClick = onPrimaryAction)
                                    .minimumInteractiveComponentSize()
                                    .testTag("hero_power_connect_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PowerSettingsNew,
                                        contentDescription = if (isConnected) "Putuskan ADB" else "Hubungkan ADB",
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Wireless ADB",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = when (connectionState) {
                                    is AdbConnectionState.Connected -> "${connectionState.host}:${connectionState.port}"
                                    is AdbConnectionState.Connecting -> "Negosiasi..."
                                    is AdbConnectionState.Error -> "Terputus"
                                    AdbConnectionState.Disconnected -> "Tidak Aktif"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = accent
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.52f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenBridgeAndMdns)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = bridgeDotColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (shizukuStatus.isReady) "Shizuku ${shizukuStatus.privilegeLabel}"
                                    else if (discoveredCount > 0) "mDNS: $discoveredCount endpoint"
                                    else "Shizuku & mDNS",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Text(
                                text = "FPS ${if (fpsMetrics.fps > 0) fpsMetrics.fps else "--"}  |  ${fpsMetrics.refreshRateHz}Hz",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onScriptsClick)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.16f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Code,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Skrip .sh",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$scriptsCount",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accent
                        )
                    }
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(38.dp)
                        .padding(horizontal = 10.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onFeatureClick)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Game Space",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (gameSpaceActive) gameProfileLabel else "Siaga",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (gameSpaceActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeQuickConnectionRow(
    isConnectedOrConnecting: Boolean,
    onConnectOrDisconnect: () -> Unit,
    onOpenPairing: () -> Unit,
    onSendPairingNotif: () -> Unit,
    onOpenDevSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onConnectOrDisconnect,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag(if (isConnectedOrConnecting) "disconnect_adb_button" else "open_manual_connect_button")
            ) {
                Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isConnectedOrConnecting) "Putuskan ADB" else "Hubungkan ADB", maxLines = 1)
            }

            FilledTonalButton(
                onClick = onOpenPairing,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("open_pairing_sheet_button")
            ) {
                Icon(Icons.Filled.VpnKey, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pairing Kode", maxLines = 1)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onSendPairingNotif,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("send_pairing_notification_button")
            ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Notifikasi Pair", maxLines = 1)
            }

            OutlinedButton(
                onClick = onOpenDevSettings,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("open_dev_settings_button")
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Opsi Developer", maxLines = 1)
            }
        }
    }
}
