package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun GameTurboPanelControlCard(
    turboRunning: Boolean,
    autoExpandPanel: Boolean,
    activeTurboGameName: String?,
    hasOverlayPermission: Boolean,
    hasUsageStatsPermission: Boolean,
    accent: Color,
    onToggleGameTurbo: (Boolean) -> Unit,
    onToggleAutoExpand: (Boolean) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onShowGamePanelNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeAccent = if (turboRunning) accent else MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, activeAccent.copy(alpha = if (turboRunning) 0.65f else 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("game_turbo_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                        color = activeAccent.copy(alpha = 0.16f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = activeAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Game Turbo & Game Panel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = when {
                                activeTurboGameName != null -> "Game aktif: $activeTurboGameName"
                                turboRunning -> "Memantau game • Panel siap muncul otomatis"
                                else -> "Tampilkan Game Panel mengambang setiap game dibuka"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (turboRunning) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = turboRunning,
                    onCheckedChange = onToggleGameTurbo,
                    modifier = Modifier.testTag("game_turbo_monitor_switch")
                )
            }

            // Permission badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PermissionStatusChip(
                    icon = Icons.Filled.Layers,
                    label = if (hasOverlayPermission) "Overlay: Siap" else "Butuh Overlay",
                    granted = hasOverlayPermission,
                    modifier = Modifier.weight(1f)
                )
                PermissionStatusChip(
                    icon = Icons.Filled.QueryStats,
                    label = if (hasUsageStatsPermission) "Deteksi App: Siap" else "Butuh Akses App",
                    granted = hasUsageStatsPermission,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!hasOverlayPermission || !hasUsageStatsPermission) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasOverlayPermission) {
                        FilledTonalButton(
                            onClick = onOpenOverlaySettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("turbo_grant_overlay_button")
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Izinkan Tampil di Atas Game (Overlay)")
                        }
                    }
                    if (!hasUsageStatsPermission) {
                        OutlinedButton(
                            onClick = onOpenUsageAccessSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("turbo_grant_usage_button")
                        ) {
                            Icon(Icons.Filled.QueryStats, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Izinkan Akses Penggunaan (Deteksi Game)")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Buka Panel Otomatis saat Game Dibuka",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Jika mati, hanya tampilkan tombol tepi ⚡ mengambang",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = autoExpandPanel,
                    onCheckedChange = onToggleAutoExpand,
                    modifier = Modifier.testTag("game_panel_auto_expand_switch")
                )
            }

            Button(
                onClick = onShowGamePanelNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("open_game_panel_now_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DashboardCustomize,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Buka Game Panel Mengambang")
            }
        }
    }
}

@Composable
private fun PermissionStatusChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    granted: Boolean,
    modifier: Modifier = Modifier
) {
    val color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1
            )
        }
    }
}
