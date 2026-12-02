package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ExecutionBackend
import com.example.data.WirelessPreferences
import com.example.ui.theme.MonoFontFamily

@Composable
fun SettingsScreen(
    preferences: WirelessPreferences,
    keyFingerprint: String,
    scriptsCount: Int,
    logsCount: Int,
    hasOverlayPermission: Boolean,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetTerminalFontSize: (Int) -> Unit,
    onSetAutoConnectMdns: (Boolean) -> Unit,
    onSetAutoRunScripts: (Boolean) -> Unit,
    onSetAutoActivateShizuku: (Boolean) -> Unit,
    onSetExecutionBackend: (ExecutionBackend) -> Unit,
    onResetRsaIdentity: () -> Unit,
    onOpenDeveloperSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onRestoreDefaultScripts: () -> Unit,
    onClearHistory: () -> Unit,
    onClearTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showResetKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showClearHistoryDialog by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Pengaturan",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Atur tema, otomatisasi Wireless ADB, mesin eksekusi, dan sistem Mizzx PRIME",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Appearance & Terminal section
            item {
                SettingsSectionHeader(title = "Tampilan & Terminal")
            }

            item {
                SettingsGroupCard {
                    SettingsSwitchRow(
                        icon = Icons.Filled.DarkMode,
                        title = "Mode Gelap",
                        subtitle = if (preferences.darkTheme) "Tema gelap Obsidian aktif" else "Tema terang aktif",
                        checked = preferences.darkTheme,
                        onCheckedChange = onSetDarkTheme,
                        testTag = "settings_dark_theme_switch"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsLeadingBadge(icon = Icons.Filled.FormatSize)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ukuran Teks Terminal",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Saat ini ${preferences.terminalFontSizeSp}sp monospace",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val fontOptions = listOf(11 to "Kecil", 12 to "Standar", 14 to "Besar")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            fontOptions.forEachIndexed { index, (sizeSp, label) ->
                                SegmentedButton(
                                    selected = preferences.terminalFontSizeSp == sizeSp,
                                    onClick = { onSetTerminalFontSize(sizeSp) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = fontOptions.size
                                    ),
                                    modifier = Modifier.testTag("settings_font_${sizeSp}")
                                ) {
                                    Text("$label ($sizeSp)")
                                }
                            }
                        }
                    }
                }
            }

            // Wireless ADB & Automation section
            item {
                SettingsSectionHeader(title = "Koneksi & Otomatisasi")
            }

            item {
                SettingsGroupCard {
                    SettingsSwitchRow(
                        icon = Icons.Filled.Radar,
                        title = "Auto-Connect mDNS",
                        subtitle = "Sambungkan otomatis ke endpoint _adb-tls-connect saat ditemukan",
                        checked = preferences.autoConnectMdns,
                        onCheckedChange = onSetAutoConnectMdns,
                        testTag = "settings_auto_connect_mdns_switch"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SettingsSwitchRow(
                        icon = Icons.Filled.PlayCircle,
                        title = "Auto-Run Skrip saat Terhubung",
                        subtitle = "Jalankan antrean skrip bertanda Auto-Run setelah ADB tersambung",
                        checked = preferences.autoRunScriptsOnConnect,
                        onCheckedChange = onSetAutoRunScripts,
                        testTag = "settings_auto_run_scripts_switch"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SettingsSwitchRow(
                        icon = Icons.Filled.AdminPanelSettings,
                        title = "Auto-Aktifkan Shizuku",
                        subtitle = "Jalankan layanan Shizuku otomatis saat Wireless ADB terhubung",
                        checked = preferences.autoActivateShizukuOnConnect,
                        onCheckedChange = onSetAutoActivateShizuku,
                        testTag = "settings_auto_shizuku_switch"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsLeadingBadge(icon = Icons.Filled.Terminal)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mesin Eksekusi Shell",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Pilih jalur eksekusi perintah terminal dan skrip .sh",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val backends = ExecutionBackend.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            backends.forEachIndexed { index, backend ->
                                SegmentedButton(
                                    selected = preferences.executionBackend == backend,
                                    onClick = { onSetExecutionBackend(backend) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = backends.size
                                    ),
                                    modifier = Modifier.testTag("settings_backend_${backend.name}")
                                ) {
                                    Text(
                                        text = when (backend) {
                                            ExecutionBackend.AUTO -> "Auto"
                                            ExecutionBackend.ADB_WIRELESS -> "ADB"
                                            ExecutionBackend.SHIZUKU -> "Shizuku"
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Security & System Permissions section
            item {
                SettingsSectionHeader(title = "Keamanan & Sistem")
            }

            item {
                SettingsGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            SettingsLeadingBadge(icon = Icons.Filled.Security)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Identitas Kunci RSA-2048",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = keyFingerprint,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { showResetKeyDialog = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_reset_rsa_button")
                        ) {
                            Text("Reset")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SettingsActionRow(
                        icon = Icons.Filled.DeveloperMode,
                        title = "Opsi Developer",
                        subtitle = "Buka pengaturan Debug Nirkabel Android",
                        onClick = onOpenDeveloperSettings,
                        testTag = "settings_open_dev_button"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SettingsActionRow(
                        icon = Icons.Filled.Layers,
                        title = "Izin Overlay Sistem",
                        subtitle = if (hasOverlayPermission) "Diizinkan (FPS Overlay aktif global)"
                        else "Belum diizinkan • ketuk untuk memberi izin",
                        onClick = onOpenOverlaySettings,
                        testTag = "settings_open_overlay_button"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SettingsActionRow(
                        icon = Icons.Filled.DoNotDisturbOn,
                        title = "Akses Jangan Ganggu (DND)",
                        subtitle = "Kelola izin fokus notifikasi untuk Mode Game Space",
                        onClick = onOpenDndSettings,
                        testTag = "settings_open_dnd_button"
                    )
                }
            }

            // Data & Storage section
            item {
                SettingsSectionHeader(title = "Data & Penyimpanan")
            }

            item {
                SettingsGroupCard {
                    SettingsActionRow(
                        icon = Icons.Filled.Restore,
                        title = "Pulihkan Skrip Bawaan",
                        subtitle = "$scriptsCount skrip .sh tersimpan di pustaka lokal",
                        onClick = onRestoreDefaultScripts,
                        testTag = "settings_restore_scripts_button"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SettingsActionRow(
                        icon = Icons.Filled.DeleteSweep,
                        title = "Bersihkan Riwayat Eksekusi",
                        subtitle = "$logsCount catatan eksekusi tersimpan",
                        onClick = { showClearHistoryDialog = true },
                        testTag = "settings_clear_history_button"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SettingsActionRow(
                        icon = Icons.Filled.CleaningServices,
                        title = "Bersihkan Output Konsol Terminal",
                        subtitle = "Hapus buffer log tampilan terminal saat ini",
                        onClick = onClearTerminal,
                        testTag = "settings_clear_terminal_button"
                    )
                }
            }

            // About section
            item {
                SettingsSectionHeader(title = "Tentang Aplikasi")
            }

            item {
                SettingsGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsLeadingBadge(icon = Icons.Filled.Info)
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Mizzx PRIME v1.0",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Wireless ADB TLS 1.3 • SPAKE2 Pairing • Shizuku 13.1.5 • Game Space & FPS Telemetry",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "com.aistudio.shellbridge.krmxvp",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showResetKeyDialog) {
        AlertDialog(
            onDismissRequest = { showResetKeyDialog = false },
            icon = { Icon(Icons.Filled.Security, contentDescription = null) },
            title = { Text("Reset Kunci RSA ADB?") },
            text = {
                Text(
                    "Sesi Wireless ADB akan diputus dan pasangan RSA-2048 baru akan dibuat. " +
                        "Anda perlu melakukan pairing ulang di Opsi Developer."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetKeyDialog = false
                        onResetRsaIdentity()
                    },
                    modifier = Modifier.testTag("confirm_reset_rsa_dialog_button")
                ) {
                    Text("Reset Kunci", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetKeyDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            icon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
            title = { Text("Hapus Semua Riwayat?") },
            text = {
                Text("Semua catatan riwayat eksekusi ($logsCount log) akan dihapus secara permanen dari perangkat.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearHistoryDialog = false
                        onClearHistory()
                    },
                    modifier = Modifier.testTag("confirm_clear_history_dialog_button")
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@Composable
private fun SettingsGroupCard(
    content: @Composable () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            content()
        }
    }
}

@Composable
private fun SettingsLeadingBadge(icon: ImageVector) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        modifier = Modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            SettingsLeadingBadge(icon = icon)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            SettingsLeadingBadge(icon = icon)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
