package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.GamePerformanceProfile
import com.example.data.WirelessPreferences
import com.example.gamespace.GameHardwareTelemetry
import com.example.gamespace.InstalledGameApp
import com.example.overlay.FpsMetrics
import com.example.overlay.FpsSourceMode
import com.example.ui.components.FpsMiniSparkline
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureScreen(
    fpsMetrics: FpsMetrics,
    gameTelemetry: GameHardwareTelemetry,
    installedApps: List<InstalledGameApp>,
    isBoostingRam: Boolean,
    preferences: WirelessPreferences,
    systemOverlayRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasUsageStatsPermission: Boolean,
    isGameTurboRunning: Boolean,
    activeTurboGameName: String?,
    isAdbConnected: Boolean,
    isShizukuReady: Boolean,
    onToggleInAppOverlay: (Boolean) -> Unit,
    onToggleSystemOverlay: (Boolean) -> Unit,
    onSelectSourceMode: (FpsSourceMode) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onToggleGameSpace: (Boolean) -> Unit,
    onToggleGameTurbo: (Boolean) -> Unit,
    onToggleAutoExpandPanel: (Boolean) -> Unit,
    onShowGamePanelNow: () -> Unit,
    onSelectGameProfile: (GamePerformanceProfile) -> Unit,
    onToggleGameDnd: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
    onToggleGameKeepScreenOn: (Boolean) -> Unit,
    onToggleGameAutoFpsOverlay: (Boolean) -> Unit,
    onToggleGameFastAnimations: (Boolean) -> Unit,
    onSetMediaVolume: (Int) -> Unit,
    onBoostGameRam: () -> Unit,
    onTogglePinnedGame: (String) -> Unit,
    onLaunchGame: (InstalledGameApp) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val isBridgeReady = isAdbConnected || isShizukuReady

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.SportsEsports,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("feature_tab_gamespace")
                ) {
                    Text("Game Space", maxLines = 1)
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("feature_tab_fps")
                ) {
                    Text("FPS Overlay", maxLines = 1)
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (selectedTab == 0) {
                GameSpaceContent(
                    fpsMetrics = fpsMetrics,
                    telemetry = gameTelemetry,
                    installedApps = installedApps,
                    preferences = preferences,
                    isBoostingRam = isBoostingRam,
                    isBridgeReady = isBridgeReady,
                    isGameTurboRunning = isGameTurboRunning,
                    activeTurboGameName = activeTurboGameName,
                    hasOverlayPermission = hasOverlayPermission,
                    hasUsageStatsPermission = hasUsageStatsPermission,
                    onToggleGameSpace = onToggleGameSpace,
                    onToggleGameTurbo = onToggleGameTurbo,
                    onToggleAutoExpandPanel = onToggleAutoExpandPanel,
                    onOpenOverlaySettings = onOpenOverlaySettings,
                    onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                    onShowGamePanelNow = onShowGamePanelNow,
                    onSelectProfile = onSelectGameProfile,
                    onToggleDnd = onToggleGameDnd,
                    onOpenDndSettings = onOpenDndSettings,
                    onToggleKeepScreenOn = onToggleGameKeepScreenOn,
                    onToggleAutoFpsOverlay = onToggleGameAutoFpsOverlay,
                    onToggleFastAnimations = onToggleGameFastAnimations,
                    onSetMediaVolume = onSetMediaVolume,
                    onBoostRam = onBoostGameRam,
                    onTogglePinnedGame = onTogglePinnedGame,
                    onLaunchGame = onLaunchGame,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            } else {
                FpsOverlayTabContent(
                    fpsMetrics = fpsMetrics,
                    preferences = preferences,
                    systemOverlayRunning = systemOverlayRunning,
                    hasOverlayPermission = hasOverlayPermission,
                    isAdbConnected = isAdbConnected,
                    isShizukuReady = isShizukuReady,
                    onToggleInAppOverlay = onToggleInAppOverlay,
                    onToggleSystemOverlay = onToggleSystemOverlay,
                    onSelectSourceMode = onSelectSourceMode,
                    onOpenOverlaySettings = onOpenOverlaySettings
                )
            }
        }
    }
}

@Composable
private fun FpsOverlayTabContent(
    fpsMetrics: FpsMetrics,
    preferences: WirelessPreferences,
    systemOverlayRunning: Boolean,
    hasOverlayPermission: Boolean,
    isAdbConnected: Boolean,
    isShizukuReady: Boolean,
    onToggleInAppOverlay: (Boolean) -> Unit,
    onToggleSystemOverlay: (Boolean) -> Unit,
    onSelectSourceMode: (FpsSourceMode) -> Unit,
    onOpenOverlaySettings: () -> Unit
) {
    val target = fpsMetrics.refreshRateHz.coerceAtLeast(30)
    val fpsColor = when {
        fpsMetrics.fps == 0 -> MaterialTheme.colorScheme.secondary
        fpsMetrics.fps >= (target * 0.85f) -> MaterialTheme.colorScheme.primary
        fpsMetrics.fps >= (target * 0.55f) -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            FpsTelemetryHeroCard(
                fpsMetrics = fpsMetrics,
                fpsColor = fpsColor,
                isActive = preferences.showInAppFpsOverlay || systemOverlayRunning,
                isAdbConnected = isAdbConnected,
                isShizukuReady = isShizukuReady
            )
        }

        item {
            FpsOverlaySettingsCard(
                inAppOverlayEnabled = preferences.showInAppFpsOverlay,
                systemOverlayRunning = systemOverlayRunning,
                hasOverlayPermission = hasOverlayPermission,
                sourceMode = preferences.fpsSourceMode,
                fpsColor = fpsColor,
                onToggleInAppOverlay = onToggleInAppOverlay,
                onToggleSystemOverlay = onToggleSystemOverlay,
                onSelectSourceMode = onSelectSourceMode,
                onOpenOverlaySettings = onOpenOverlaySettings
            )
        }

        item {
            FpsTelemetryGuideCard(
                isAdbConnected = isAdbConnected,
                isShizukuReady = isShizukuReady
            )
        }
    }
}

@Composable
private fun FpsTelemetryHeroCard(
    fpsMetrics: FpsMetrics,
    fpsColor: Color,
    isActive: Boolean,
    isAdbConnected: Boolean,
    isShizukuReady: Boolean
) {
    val target = fpsMetrics.refreshRateHz.coerceAtLeast(30)
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, fpsColor.copy(alpha = if (isActive) 0.65f else 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("feature_fps_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            fpsColor.copy(alpha = 0.16f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(fpsColor)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "FPS OVERLAY & TELEMETRI",
                            style = MaterialTheme.typography.labelMedium,
                            color = fpsColor
                        )
                    }

                    Surface(
                        color = fpsColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Sumber: ${fpsMetrics.sourceLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = fpsColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (fpsMetrics.fps > 0) "${fpsMetrics.fps} FPS" else "-- FPS",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = fpsColor
                        )
                        Text(
                            text = "Frame time ${"%.1f".format(fpsMetrics.frameTimeMs)} ms • Layar ${fpsMetrics.refreshRateHz} Hz",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (fpsMetrics.history.size >= 2) {
                        FpsMiniSparkline(
                            history = fpsMetrics.history,
                            maxFps = target,
                            barColor = fpsColor,
                            modifier = Modifier
                                .width(84.dp)
                                .height(36.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryPill(
                        label = "Bridge",
                        value = when {
                            isAdbConnected -> "ADB TLS"
                            isShizukuReady -> "Shizuku"
                            else -> "Lokal UI"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryPill(
                        label = "Target Hz",
                        value = "${fpsMetrics.refreshRateHz} Hz",
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryPill(
                        label = "Status HUD",
                        value = if (isActive) "Aktif" else "Siaga",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FpsOverlaySettingsCard(
    inAppOverlayEnabled: Boolean,
    systemOverlayRunning: Boolean,
    hasOverlayPermission: Boolean,
    sourceMode: FpsSourceMode,
    fpsColor: Color,
    onToggleInAppOverlay: (Boolean) -> Unit,
    onToggleSystemOverlay: (Boolean) -> Unit,
    onSelectSourceMode: (FpsSourceMode) -> Unit,
    onOpenOverlaySettings: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fps_overlay_control_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = fpsColor
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Kontrol Overlay FPS",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Sumber Data FPS",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FpsSourceMode.entries) { mode ->
                        FilterChip(
                            selected = sourceMode == mode,
                            onClick = { onSelectSourceMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("fps_source_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureInPictureAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "FPS Overlay Dalam Aplikasi",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "HUD FPS mengambang di dalam Mizzx PRIME (tanpa izin khusus)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = inAppOverlayEnabled,
                    onCheckedChange = onToggleInAppOverlay,
                    modifier = Modifier.testTag("in_app_fps_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Overlay Mengambang Sistem",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (hasOverlayPermission) {
                                "Tampilkan FPS mengambang di atas game dan aplikasi lain"
                            } else {
                                "Butuh izin 'Tampilkan di atas aplikasi lain'"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = systemOverlayRunning,
                    onCheckedChange = onToggleSystemOverlay,
                    modifier = Modifier.testTag("system_fps_switch")
                )
            }

            if (!hasOverlayPermission) {
                FilledTonalButton(
                    onClick = onOpenOverlaySettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("grant_overlay_permission_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Izinkan Tampil di Atas Aplikasi Lain")
                }
            }
        }
    }
}

@Composable
private fun FpsTelemetryGuideCard(
    isAdbConnected: Boolean,
    isShizukuReady: Boolean
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Mode Pengukuran Telemetri",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(
                text = if (isAdbConnected || isShizukuReady) {
                    "Bridge aktif: mode Otomatis/SurfaceFlinger akan membaca timestamp presentasi layar sistem langsung lewat Wireless ADB atau Shizuku."
                } else {
                    "Saat ADB/Shizuku belum aktif, pembacaan menggunakan Choreographer Frame UI. Sambungkan Wireless ADB atau Shizuku di tab Koneksi untuk pembacaan SurfaceFlinger sistem."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
