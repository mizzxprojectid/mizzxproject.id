package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LoadedShellCandidate
import com.example.data.ScriptCategory
import com.example.data.ShellLoadResult
import com.example.data.ShellScriptEntity
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptsScreen(
    scripts: List<ShellScriptEntity>,
    pendingShellLoad: ShellLoadResult?,
    isConnected: Boolean,
    isExecuting: Boolean,
    onRunScript: (ShellScriptEntity) -> Unit,
    onToggleAutoRun: (ShellScriptEntity, Boolean) -> Unit,
    onSaveScript: (Long, String, String, String, ScriptCategory, String, Boolean) -> Unit,
    onDeleteScript: (ShellScriptEntity) -> Unit,
    onLoadShellUris: (List<android.net.Uri>) -> Unit,
    onToggleLoadedCandidate: (String) -> Unit,
    onSetAllLoadedCandidatesSelected: (Boolean) -> Unit,
    onConfirmLoadedShell: (Boolean, Boolean) -> Unit,
    onDismissLoadedShell: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by rememberSaveable { mutableStateOf<ScriptCategory?>(null) }
    var editingScript by remember { mutableStateOf<ShellScriptEntity?>(null) }
    var showEditorSheet by rememberSaveable { mutableStateOf(false) }

    val openShellFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onLoadShellUris(uris)
        }
    }

    val filteredScripts = remember(scripts, selectedCategory) {
        if (selectedCategory == null) scripts
        else scripts.filter { it.category == selectedCategory }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingScript = null
                    showEditorSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("new_script_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Buat skrip shell baru")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pustaka Skrip Shell (.sh)",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "Muat file .sh atau paket .zip berisi skrip shell, lalu jalankan otomatis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                openShellFilesLauncher.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "text/x-shellscript",
                                        "application/x-sh",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("load_shell_button")
                        ) {
                            Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Load Shell")
                        }
                    }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("Semua (${scripts.size})") }
                            )
                        }
                        items(ScriptCategory.entries) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = {
                                    selectedCategory = if (selectedCategory == cat) null else cat
                                },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                }

                if (filteredScripts.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Terminal,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("Belum ada skrip di kategori ini", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Tekan + untuk menulis skrip baru atau Impor .sh dari penyimpanan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredScripts, key = { it.id }) { script ->
                        ScriptCard(
                            script = script,
                            isConnected = isConnected,
                            isExecuting = isExecuting,
                            onRun = { onRunScript(script) },
                            onToggleAutoRun = { enabled -> onToggleAutoRun(script, enabled) },
                            onEdit = {
                                editingScript = script
                                showEditorSheet = true
                            },
                            onDelete = { onDeleteScript(script) }
                        )
                    }
                }
            }
        }
    }

    if (pendingShellLoad != null) {
        LoadShellPreviewSheet(
            loadResult = pendingShellLoad,
            canRunNow = isConnected && !isExecuting,
            onToggleCandidate = onToggleLoadedCandidate,
            onSetAllSelected = onSetAllLoadedCandidatesSelected,
            onConfirm = onConfirmLoadedShell,
            onDismiss = onDismissLoadedShell
        )
    }

    if (showEditorSheet) {
        ScriptEditorSheet(
            initialScript = editingScript,
            onDismiss = { showEditorSheet = false },
            onSave = { name, fileName, desc, category, content, autoRun ->
                onSaveScript(
                    editingScript?.id ?: 0L,
                    name,
                    fileName,
                    desc,
                    category,
                    content,
                    autoRun
                )
                showEditorSheet = false
            }
        )
    }
}

@Composable
private fun ScriptCard(
    script: ShellScriptEntity,
    isConnected: Boolean,
    isExecuting: Boolean,
    onRun: () -> Unit,
    onToggleAutoRun: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (script.autoRunOnConnect) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("script_card_${script.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = script.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = script.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = script.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = if (script.autoRunOnConnect) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = script.autoRunOnConnect,
                        onCheckedChange = onToggleAutoRun,
                        modifier = Modifier.testTag("script_autorun_${script.id}")
                    )
                }
            }

            if (script.description.isNotBlank()) {
                Text(
                    text = script.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = script.content.lines().take(3).joinToString("\n"),
                    style = TextStyle(
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val lastCode = script.lastExitCode
                    if (lastCode != null) {
                        Surface(
                            color = if (lastCode == 0) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "exit=$lastCode",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (lastCode == 0) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_script_${script.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit skrip")
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_script_${script.id}")
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus skrip",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        enabled = !isExecuting,
                        onClick = onRun,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("run_script_${script.id}")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isConnected) "Jalankan" else "Uji / Buka")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScriptEditorSheet(
    initialScript: ShellScriptEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, ScriptCategory, String, Boolean) -> Unit
) {
    var name by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.name ?: "") }
    var fileName by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.fileName ?: "my_script.sh") }
    var description by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.description ?: "") }
    var category by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.category ?: ScriptCategory.CUSTOM) }
    var content by rememberSaveable(initialScript?.id) {
        mutableStateOf(
            initialScript?.content ?: "#!/system/bin/sh\necho \"Menjalankan perintah shell...\"\n"
        )
    }
    var autoRun by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.autoRunOnConnect ?: false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialScript == null) "Buat Skrip Shell Baru" else "Edit Skrip Shell",
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nama Skrip") },
                placeholder = { Text("Contoh: Optimasi Sistem & Cache") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_script_name")
            )

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text("Nama File (.sh)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_script_filename")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Deskripsi Singkat") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Kategori", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ScriptCategory.entries) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) }
                    )
                }
            }

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Isi Skrip Shell") },
                textStyle = TextStyle(
                    fontFamily = MonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                ),
                minLines = 6,
                maxLines = 14,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_script_content")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Run saat Wireless ADB Terhubung", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Jalankan otomatis segera setelah sesi debugging aktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoRun, onCheckedChange = { autoRun = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Batal")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = content.isNotBlank(),
                    onClick = {
                        onSave(name, fileName, description, category, content, autoRun)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("save_script_button")
                ) {
                    Text("Simpan Skrip")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoadShellPreviewSheet(
    loadResult: ShellLoadResult,
    canRunNow: Boolean,
    onToggleCandidate: (String) -> Unit,
    onSetAllSelected: (Boolean) -> Unit,
    onConfirm: (autoRun: Boolean, runNow: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var autoRunBatch by rememberSaveable(loadResult.sourceLabel) { mutableStateOf(false) }
    val selectedCount = remember(loadResult.candidates) { loadResult.candidates.count { it.selected } }
    val allSelected = selectedCount == loadResult.candidates.size && loadResult.candidates.isNotEmpty()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Archive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Load Shell (${loadResult.sourceLabel})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${loadResult.candidates.size} file .sh ditemukan" +
                            if (loadResult.skippedCount > 0) " • ${loadResult.skippedCount} file non-sh dilewati" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { onSetAllSelected(!allSelected) },
                    modifier = Modifier.testTag("toggle_all_loaded_button")
                ) {
                    Text(if (allSelected) "Batal Semua" else "Pilih Semua")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(loadResult.candidates, key = { it.id }) { candidate ->
                    LoadedCandidateRow(
                        candidate = candidate,
                        onToggle = { onToggleCandidate(candidate.id) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tandai Auto-Run saat Terhubung",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Otomatis jalankan skrip yang dimuat saat ADB aktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoRunBatch,
                    onCheckedChange = { autoRunBatch = it },
                    modifier = Modifier.testTag("batch_autorun_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Batal")
                }
                FilledTonalButton(
                    enabled = selectedCount > 0,
                    onClick = { onConfirm(autoRunBatch, false) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_load_shell_button")
                ) {
                    Text("Muat ($selectedCount)")
                }
                Button(
                    enabled = selectedCount > 0 && canRunNow,
                    onClick = { onConfirm(autoRunBatch, true) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_load_and_run_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Muat & Run")
                }
            }
        }
    }
}

@Composable
private fun LoadedCandidateRow(
    candidate: LoadedShellCandidate,
    onToggle: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (candidate.selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = candidate.selected,
                onCheckedChange = { onToggle() }
            )
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = candidate.fileName,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = candidate.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${candidate.sourcePath} • ${candidate.content.lines().size} baris",
                    style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
