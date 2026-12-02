package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adb.AdbConnectionState
import com.example.data.ExecutionBackend
import com.example.shizuku.ShizukuStatus
import com.example.ui.TerminalLine
import com.example.ui.theme.MonoFontFamily

@Composable
fun TerminalScreen(
    connectionState: AdbConnectionState,
    shizukuStatus: ShizukuStatus,
    executionBackend: ExecutionBackend,
    terminalLines: List<TerminalLine>,
    isExecuting: Boolean,
    lastExitCode: Int?,
    lastDurationMs: Long?,
    fontSizeSp: Int = 12,
    onRunCommand: (String) -> Unit,
    onStopExecution: () -> Unit,
    onClearTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var commandInput by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val quickCommands = remember {
        listOf(
            "pm list packages -3",
            "dumpsys battery",
            "ps -A | head -n 20",
            "getprop ro.product.model",
            "dumpsys deviceidle get deep"
        )
    }

    LaunchedEffect(terminalLines.size) {
        if (terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(terminalLines.lastIndex)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar with status + exit code + actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Konsol Shell",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(Modifier.width(8.dp))
                    val engineBadge = when {
                        executionBackend == ExecutionBackend.SHIZUKU -> "Shizuku"
                        executionBackend == ExecutionBackend.ADB_WIRELESS -> "ADB TLS"
                        connectionState is AdbConnectionState.Connected -> "ADB TLS"
                        shizukuStatus.isReady -> "Shizuku"
                        else -> "Offline"
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = engineBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    if (isExecuting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else if (lastExitCode != null) {
                        Surface(
                            color = if (lastExitCode == 0) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "exit=$lastExitCode • ${lastDurationMs ?: 0}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (lastExitCode == 0) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row {
                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = terminalLines.joinToString("\n") { it.text }
                            clipboard.setPrimaryClip(ClipData.newPlainText("Mizzx PRIME Log", text))
                        },
                        modifier = Modifier.testTag("copy_terminal_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Salin output konsol")
                    }
                    IconButton(
                        onClick = onClearTerminal,
                        modifier = Modifier.testTag("clear_terminal_button")
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = "Bersihkan konsol")
                    }
                }
            }

            // Console Viewport
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
                    ) {
                        items(terminalLines, key = { it.id }) { line ->
                            val color = when (line.kind) {
                                TerminalLine.Kind.COMMAND -> MaterialTheme.colorScheme.primary
                                TerminalLine.Kind.STDOUT -> MaterialTheme.colorScheme.onBackground
                                TerminalLine.Kind.STDERR -> MaterialTheme.colorScheme.error
                                TerminalLine.Kind.INFO -> MaterialTheme.colorScheme.secondary
                            }
                            Text(
                                text = line.text,
                                style = TextStyle(
                                    fontFamily = MonoFontFamily,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp + 5).sp,
                                    color = color
                                )
                            )
                        }
                    }
                }
            }

            // Quick Command Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickCommands) { cmd ->
                    AssistChip(
                        onClick = {
                            if (!isExecuting) {
                                onRunCommand(cmd)
                            }
                        },
                        label = {
                            Text(
                                text = cmd,
                                style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp)
                            )
                        }
                    )
                }
            }

            // Input Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = {
                        val ready = connectionState is AdbConnectionState.Connected || shizukuStatus.isReady
                        Text(
                            if (ready) "shell > ketik perintah..."
                            else "Hubungkan ADB atau aktifkan Shizuku..."
                        )
                    },
                    textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 13.sp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotBlank() && !isExecuting) {
                                val cmd = commandInput
                                commandInput = ""
                                onRunCommand(cmd)
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminal_command_input")
                )

                if (isExecuting) {
                    FilledIconButton(
                        onClick = onStopExecution,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("stop_execution_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "Hentikan eksekusi")
                    }
                } else {
                    FilledIconButton(
                        enabled = commandInput.isNotBlank(),
                        onClick = {
                            val cmd = commandInput
                            commandInput = ""
                            onRunCommand(cmd)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_command_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim perintah shell")
                    }
                }
            }
        }
    }
}
