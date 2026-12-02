package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ScriptCategory(val label: String) {
    PACKAGES("Paket"),
    SYSTEM("Sistem"),
    CUSTOM("Kustom")
}

@Entity(tableName = "shell_scripts")
data class ShellScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val fileName: String,
    val description: String,
    val category: ScriptCategory = ScriptCategory.CUSTOM,
    val content: String,
    val autoRunOnConnect: Boolean = false,
    val runOrder: Int = 0,
    val lastRunAt: Long? = null,
    val lastExitCode: Int? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "execution_logs")
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scriptId: Long? = null,
    val scriptName: String,
    val commandPreview: String,
    val targetEndpoint: String,
    val exitCode: Int,
    val output: String,
    val durationMs: Long,
    val isAutoRun: Boolean = false,
    val executedAt: Long = System.currentTimeMillis()
)
