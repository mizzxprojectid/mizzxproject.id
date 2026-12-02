package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverter
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

class ShellConverters {
    @TypeConverter
    fun fromCategory(value: ScriptCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): ScriptCategory =
        runCatching { ScriptCategory.valueOf(value) }.getOrDefault(ScriptCategory.CUSTOM)
}

@Dao
interface ShellBridgeDao {
    @Query("SELECT * FROM shell_scripts ORDER BY autoRunOnConnect DESC, runOrder ASC, createdAt DESC")
    fun observeScripts(): Flow<List<ShellScriptEntity>>

    @Query("SELECT * FROM shell_scripts WHERE autoRunOnConnect = 1 ORDER BY runOrder ASC, id ASC")
    suspend fun getAutoRunScripts(): List<ShellScriptEntity>

    @Query("SELECT COUNT(*) FROM shell_scripts")
    suspend fun getScriptCount(): Int

    @Query("SELECT fileName FROM shell_scripts")
    suspend fun getAllScriptFileNames(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScript(script: ShellScriptEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScripts(scripts: List<ShellScriptEntity>)

    @Update
    suspend fun updateScript(script: ShellScriptEntity)

    @Query("DELETE FROM shell_scripts WHERE id = :id")
    suspend fun deleteScriptById(id: Long)

    @Query("DELETE FROM shell_scripts WHERE fileName = 'brevent_standby.sh'")
    suspend fun deleteLegacyBreventStarter()

    @Query("UPDATE shell_scripts SET category = 'SYSTEM' WHERE category = 'BREVENT'")
    suspend fun migrateLegacyBreventCategory()

    @Query("UPDATE shell_scripts SET autoRunOnConnect = :enabled WHERE id = :id")
    suspend fun setAutoRun(id: Long, enabled: Boolean)

    @Query("UPDATE shell_scripts SET lastRunAt = :timestamp, lastExitCode = :exitCode WHERE id = :id")
    suspend fun updateScriptRunResult(id: Long, timestamp: Long, exitCode: Int)

    @Query("SELECT * FROM execution_logs ORDER BY executedAt DESC LIMIT 100")
    fun observeLogs(): Flow<List<ExecutionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ExecutionLogEntity): Long

    @Query("DELETE FROM execution_logs")
    suspend fun clearLogs()
}
