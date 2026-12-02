package com.example.ui.screens

import android.graphics.drawable.Drawable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.GamePerformanceProfile
import com.example.data.WirelessPreferences
import com.example.gamespace.GameHardwareTelemetry
import com.example.gamespace.InstalledGameApp
import com.example.overlay.FpsMetrics
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameSpaceContent(
    fpsMetrics: FpsMetrics,
    telemetry: GameHardwareTelemetry,
    installedApps: List<InstalledGameApp>,
    preferences: WirelessPreferences,
    isBoostingRam: Boolean,
    isBridgeReady: Boolean,
    isGameTurboRunning: Boolean,
    activeTurboGameName: String?,
    hasOverlayPermission: Boolean,
    hasUsageStatsPermission: Boolean,
    onToggleGameSpace: (Boolean) -> Unit,
    onToggleGameTurbo: (Boolean) -> Unit,
    onToggleAutoExpandPanel: (Boolean) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onShowGamePanelNow: () -> Unit,
    onSelectProfile: (GamePerformanceProfile) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleAutoFpsOverlay: (Boolean) -> Unit,
    onToggleFastAnimations: (Boolean) -> Unit,
    onSetMediaVolume: (Int) -> Unit,
    onBoostRam: () -> Unit,
    onTogglePinnedGame: (String) -> Unit,
    onLaunchGame: (InstalledGameApp) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAppPickerSheet by rememberSaveable { mutableStateOf(false) }

    val activeGames = remember(installedApps) {
        installedApps.filter { it.isPinned || it.isDetectedGame }
    }

    val profileAccent = when (preferences.gameProfile) {
        GamePerformanceProfile.BATTERY_SAVER -> MaterialTheme.colorScheme.primary
        GamePerformanceProfile.BALANCED -> MaterialTheme.colorScheme.secondary
        GamePerformanceProfile.PRO_GAMING -> MaterialTheme.colorScheme.tertiary
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GameSpaceHeroCard(
                enabled = preferences.gameSpaceEnabled,
                profile = preferences.gameProfile,
                accent = profileAccent,
                fpsMetrics = fpsMetrics,
                telemetry = telemetry,
                isBoostingRam = isBoostingRam,
                isBridgeReady = isBridgeReady,
                onToggleEnabled = onToggleGameSpace,
                onBoostRam = onBoostRam
            )
        }

        item {
            GameTurboPanelControlCard(
                turboRunning = isGameTurboRunning,
                autoExpandPanel = preferences.gamePanelAutoExpand,
                activeTurboGameName = activeTurboGameName,
                hasOverlayPermission = hasOverlayPermission,
                hasUsageStatsPermission = hasUsageStatsPermission,
                accent = profileAccent,
                onToggleGameTurbo = onToggleGameTurbo,
                onToggleAutoExpand = onToggleAutoExpandPanel,
                onOpenOverlaySettings = onOpenOverlaySettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onShowGamePanelNow = onShowGamePanelNow
            )
        }

        item {
            GameProfileSelectorCard(
                selectedProfile = preferences.gameProfile,
                isBridgeReady = isBridgeReady,
                onSelectProfile = onSelectProfile
            )
        }

        item {
            GameToolboxCard(
                preferences = preferences,
                telemetry = telemetry,
                isBridgeReady = isBridgeReady,
                onToggleDnd = onToggleDnd,
                onOpenDndSettings = onOpenDndSettings,
                onToggleKeepScreenOn = onToggleKeepScreenOn,
                onToggleAutoFpsOverlay = onToggleAutoFpsOverlay,
                onToggleFastAnimations = onToggleFastAnimations,
                onSetMediaVolume = onSetMediaVolume
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daftar Game & Peluncur (${activeGames.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Luncurkan game dengan profil & overlay aktif otomatis",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showAppPickerSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_game_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah")
                }
            }
        }

        if (activeGames.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SportsEsports,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "Belum ada game terdeteksi",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Tekan tombol Tambah di kanan atas untuk menyematkan game atau aplikasi favorit ke Game Space.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(activeGames, key = { it.packageName }) { game ->
                GameLauncherItemCard(
                    game = game,
                    accent = profileAccent,
                    onTogglePin = { onTogglePinnedGame(game.packageName) },
                    onLaunch = { onLaunchGame(game) }
                )
            }
        }
    }

    if (showAppPickerSheet) {
        GameAppPickerSheet(
            apps = installedApps,
            onTogglePin = onTogglePinnedGame,
            onDismiss = { showAppPickerSheet = false }
        )
    }
}

@Composable
private fun GameSpaceHeroCard(
    enabled: Boolean,
    profile: GamePerformanceProfile,
    accent: Color,
    fpsMetrics: FpsMetrics,
    telemetry: GameHardwareTelemetry,
    isBoostingRam: Boolean,
    isBridgeReady: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onBoostRam: () -> Unit
) {
    val activeAccent = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, activeAccent.copy(alpha = if (enabled) 0.7f else 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("game_space_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            activeAccent.copy(alpha = if (enabled) 0.18f else 0.08f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = activeAccent.copy(alpha = 0.18f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.SportsEsports,
                                    contentDescription = null,
                                    tint = activeAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Game Space Engine",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (enabled) {
                                    "Aktif • ${profile.label}" + if (isBridgeReady) " • ADB/Shizuku" else ""
                                } else {
                                    "Siaga • Ketuk sakelar untuk mengaktifkan"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = activeAccent
                            )
                        }
                    }

                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("game_space_master_switch")
                    )
                }

                // 3-Metric Hardware Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HardwareMetricTile(
                        icon = Icons.Filled.Speed,
                        label = "FPS",
                        value = if (fpsMetrics.fps > 0) "${fpsMetrics.fps}" else "--",
                        sub = "${fpsMetrics.refreshRateHz}Hz",
                        tint = accent,
                        modifier = Modifier.weight(1f)
                    )
                    HardwareMetricTile(
                        icon = Icons.Filled.Memory,
                        label = "RAM Terpakai",
                        value = "${telemetry.usedRamPercent}%",
                        sub = "Bebas ${telemetry.availableRamMb}MB",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    HardwareMetricTile(
                        icon = Icons.Filled.BatteryChargingFull,
                        label = "Suhu & Daya",
                        value = if (telemetry.batteryTempC > 0f) "${"%.1f".format(telemetry.batteryTempC)}°C" else "--°C",
                        sub = "${telemetry.batteryPercent}%" + if (telemetry.isCharging) " ⚡" else "",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Memori ${telemetry.usedRamMb} / ${telemetry.totalRamMb} MB",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            enabled = !isBoostingRam,
                            onClick = onBoostRam,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("boost_ram_button")
                        ) {
                            if (isBoostingRam) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Boost RAM", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (telemetry.usedRamPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HardwareMetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    sub: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GameProfileSelectorCard(
    selectedProfile: GamePerformanceProfile,
    isBridgeReady: Boolean,
    onSelectProfile: (GamePerformanceProfile) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Profil Performa Gaming",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isBridgeReady) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (isBridgeReady) "System Tune Siap" else "Mode Lokal",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isBridgeReady) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GamePerformanceProfile.entries.forEach { profile ->
                    val selected = selectedProfile == profile
                    val accent = when (profile) {
                        GamePerformanceProfile.BATTERY_SAVER -> MaterialTheme.colorScheme.primary
                        GamePerformanceProfile.BALANCED -> MaterialTheme.colorScheme.secondary
                        GamePerformanceProfile.PRO_GAMING -> MaterialTheme.colorScheme.tertiary
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) accent.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelectProfile(profile) }
                            .minimumInteractiveComponentSize()
                            .testTag("game_profile_${profile.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = profile.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = profile.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameToolboxCard(
    preferences: WirelessPreferences,
    telemetry: GameHardwareTelemetry,
    isBridgeReady: Boolean,
    onToggleDnd: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleAutoFpsOverlay: (Boolean) -> Unit,
    onToggleFastAnimations: (Boolean) -> Unit,
    onSetMediaVolume: (Int) -> Unit
) {
    var sliderPos by remember(telemetry.mediaVolume) {
        mutableFloatStateOf(telemetry.mediaVolume.toFloat())
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Toolkit Game Space",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            // Do Not Disturb row
            ToolboxSwitchRow(
                icon = Icons.Filled.DoNotDisturbOn,
                title = "Mode Fokus (Jangan Ganggu)",
                subtitle = if (telemetry.hasDndAccess) {
                    "Blokir notifikasi & panggilan saat bermain"
                } else {
                    "Butuh izin akses Jangan Ganggu"
                },
                checked = preferences.gameDndEnabled,
                onCheckedChange = onToggleDnd,
                testTag = "game_dnd_switch"
            )
            if (!telemetry.hasDndAccess) {
                FilledTonalButton(
                    onClick = onOpenDndSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("grant_dnd_permission_button")
                ) {
                    Text("Izinkan Akses Jangan Ganggu")
                }
            }

            ToolboxSwitchRow(
                icon = Icons.Filled.Speed,
                title = "Auto FPS Overlay",
                subtitle = "Aktifkan HUD FPS otomatis saat masuk Game Space",
                checked = preferences.gameAutoFpsOverlay,
                onCheckedChange = onToggleAutoFpsOverlay,
                testTag = "game_auto_fps_switch"
            )

            ToolboxSwitchRow(
                icon = Icons.Filled.ScreenLockPortrait,
                title = "Layar Tetap Menyala",
                subtitle = "Cegah layar meredup saat memantau Game Space",
                checked = preferences.gameKeepScreenOn,
                onCheckedChange = onToggleKeepScreenOn,
                testTag = "game_keep_screen_switch"
            )

            ToolboxSwitchRow(
                icon = Icons.Filled.Bolt,
                title = "Skala Animasi Cepat (0.5x)",
                subtitle = if (isBridgeReady) {
                    "Percepat transisi sistem via ADB / Shizuku"
                } else {
                    "Hubungkan ADB atau Shizuku di tab Koneksi untuk menerapkan"
                },
                checked = preferences.gameFastAnimations,
                onCheckedChange = onToggleFastAnimations,
                testTag = "game_fast_anim_switch"
            )

            // Media Volume control
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val pct = ((sliderPos / telemetry.mediaMaxVolume.coerceAtLeast(1)) * 100).roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Volume Media Game",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = sliderPos,
                    onValueChange = { sliderPos = it },
                    onValueChangeFinished = { onSetMediaVolume(sliderPos.roundToInt()) },
                    valueRange = 0f..telemetry.mediaMaxVolume.coerceAtLeast(1).toFloat(),
                    modifier = Modifier.testTag("game_volume_slider")
                )
            }
        }
    }
}

@Composable
private fun ToolboxSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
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
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun GameLauncherItemCard(
    game: InstalledGameApp,
    accent: Color,
    onTogglePin: () -> Unit,
    onLaunch: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("game_item_${game.packageName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconAvatar(icon = game.icon, fallbackLabel = game.appName)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = game.appName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = accent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (game.isDetectedGame) "Game" else "Pin",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = game.packageName,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (game.isPinned) {
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Lepas sematan ${game.appName}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = onLaunch,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("launch_game_${game.packageName}")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Main", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun AppIconAvatar(
    icon: Drawable?,
    fallbackLabel: String
) {
    val bitmap: ImageBitmap? = remember(icon) {
        runCatching { icon?.toBitmap(width = 96, height = 96)?.asImageBitmap() }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = fallbackLabel,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
        )
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.SportsEsports,
                    contentDescription = fallbackLabel,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameAppPickerSheet(
    apps: List<InstalledGameApp>,
    onTogglePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Tambah Game ke Game Space",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Pilih game atau aplikasi untuk dioptimalkan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Selesai")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Cari nama game atau package...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("game_picker_search_input")
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onTogglePin(app.packageName) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = app.isPinned || app.isDetectedGame,
                                enabled = !app.isDetectedGame,
                                onCheckedChange = { onTogglePin(app.packageName) }
                            )
                            Spacer(Modifier.width(6.dp))
                            AppIconAvatar(icon = app.icon, fallbackLabel = app.appName)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (app.isDetectedGame) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Filled.PushPin,
                                            contentDescription = "Terdeteksi sebagai game",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
