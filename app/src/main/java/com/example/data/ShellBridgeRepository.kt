package com.example.data

import kotlinx.coroutines.flow.Flow

class ShellBridgeRepository(private val dao: ShellBridgeDao) {

    val scripts: Flow<List<ShellScriptEntity>> = dao.observeScripts()
    val logs: Flow<List<ExecutionLogEntity>> = dao.observeLogs()

    suspend fun seedDefaultScriptsIfEmpty() {
        dao.deleteLegacyBreventStarter()
        dao.migrateLegacyBreventCategory()
        if (dao.getScriptCount() == 0) {
            dao.insertScripts(defaultStarterScripts())
        }
    }

    suspend fun restoreDefaultScripts(): Int {
        val existingNames = dao.getAllScriptFileNames().toSet()
        val missing = defaultStarterScripts().filter { it.fileName !in existingNames }
        if (missing.isNotEmpty()) {
            dao.insertScripts(missing)
        }
        return missing.size
    }

    suspend fun getAutoRunScripts(): List<ShellScriptEntity> = dao.getAutoRunScripts()

    suspend fun saveScript(script: ShellScriptEntity): Long {
        return if (script.id == 0L) {
            dao.insertScript(script)
        } else {
            dao.updateScript(script)
            script.id
        }
    }

    suspend fun deleteScript(id: Long) = dao.deleteScriptById(id)

    suspend fun setAutoRun(id: Long, enabled: Boolean) = dao.setAutoRun(id, enabled)

    suspend fun recordScriptRun(scriptId: Long?, exitCode: Int) {
        if (scriptId != null) {
            dao.updateScriptRunResult(scriptId, System.currentTimeMillis(), exitCode)
        }
    }

    suspend fun insertLog(log: ExecutionLogEntity): Long {
        val trimmedOutput = if (log.output.length > 16_000) {
            log.output.take(16_000) + "\n... [output dipotong]"
        } else {
            log.output
        }
        return dao.insertLog(log.copy(output = trimmedOutput))
    }

    suspend fun clearLogs() = dao.clearLogs()

    companion object {
        fun defaultStarterScripts(): List<ShellScriptEntity> = listOf(
            ShellScriptEntity(
                name = "Monitor Aplikasi Aktif",
                fileName = "active_apps.sh",
                description = "Menampilkan proses aplikasi pihak ketiga yang sedang berjalan beserta penggunaan memori (RSS).",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 1,
                content = """
                    #!/system/bin/sh
                    echo "=== Proses Aktif & Memori ==="
                    ps -A -o PID,RSS,NAME | grep -E "com\.|org\.|id\." | head -n 25
                    echo ""
                    echo "=== Ringkasan Memori ==="
                    cat /proc/meminfo | head -n 5
                """.trimIndent()
            ),
            ShellScriptEntity(
                name = "Bersihkan Cache Sistem",
                fileName = "trim_caches.sh",
                description = "Memangkas cache aplikasi dengan aman via PackageManager dan mengecek sisa penyimpanan.",
                category = ScriptCategory.PACKAGES,
                autoRunOnConnect = false,
                runOrder = 3,
                content = """
                    #!/system/bin/sh
                    echo "Memangkas cache hingga 512 MB..."
                    pm trim-caches 512M
                    echo ""
                    echo "=== Kapasitas Penyimpanan /data ==="
                    df -h /data
                """.trimIndent()
            ),
            ShellScriptEntity(
                name = "Diagnostik Baterai & Doze",
                fileName = "battery_doze.sh",
                description = "Memeriksa status baterai, suhu, dan state Deep Doze pada perangkat.",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 4,
                content = """
                    #!/system/bin/sh
                    echo "=== Status Baterai ==="
                    dumpsys battery | grep -E "level|status|temperature|voltage|powered"
                    echo ""
                    echo "=== Status Deep Doze ==="
                    dumpsys deviceidle get deep
                """.trimIndent()
            )
        )
    }
}
