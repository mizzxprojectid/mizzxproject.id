package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.overlay.FpsSourceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.shellBridgeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "shellbridge_prefs"
)

enum class ExecutionBackend(val label: String) {
    AUTO("Otomatis"),
    ADB_WIRELESS("Wireless ADB"),
    SHIZUKU("Shizuku")
}

enum class GamePerformanceProfile(val label: String, val subtitle: String) {
    BATTERY_SAVER("Hemat Daya", "Stabil 60Hz & efisiensi suhu"),
    BALANCED("Seimbang", "Performa halus harian"),
    PRO_GAMING("Pro Gaming", "Kunci performa & prioritas frame")
}

data class WirelessPreferences(
    val darkTheme: Boolean = true,
    val terminalFontSizeSp: Int = 12,
    val autoConnectMdns: Boolean = true,
    val autoRunScriptsOnConnect: Boolean = true,
    val autoActivateShizukuOnConnect: Boolean = false,
    val executionBackend: ExecutionBackend = ExecutionBackend.AUTO,
    val showInAppFpsOverlay: Boolean = false,
    val fpsSourceMode: FpsSourceMode = FpsSourceMode.AUTO,
    val gameSpaceEnabled: Boolean = false,
    val gameProfile: GamePerformanceProfile = GamePerformanceProfile.BALANCED,
    val gameDndEnabled: Boolean = true,
    val gameKeepScreenOn: Boolean = true,
    val gameAutoFpsOverlay: Boolean = true,
    val gameFastAnimations: Boolean = true,
    val gameTurboMonitorEnabled: Boolean = false,
    val gamePanelAutoExpand: Boolean = true,
    val pinnedGamePackages: Set<String> = emptySet(),
    val lastHost: String = "127.0.0.1",
    val lastConnectPort: Int = 5555
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val TERMINAL_FONT_SIZE_SP = intPreferencesKey("terminal_font_size_sp")
        val AUTO_CONNECT_MDNS = booleanPreferencesKey("auto_connect_mdns")
        val AUTO_RUN_ON_CONNECT = booleanPreferencesKey("auto_run_on_connect")
        val AUTO_ACTIVATE_SHIZUKU = booleanPreferencesKey("auto_activate_shizuku")
        val EXECUTION_BACKEND = stringPreferencesKey("execution_backend")
        val SHOW_IN_APP_FPS_OVERLAY = booleanPreferencesKey("show_in_app_fps_overlay")
        val FPS_SOURCE_MODE = stringPreferencesKey("fps_source_mode")
        val GAME_SPACE_ENABLED = booleanPreferencesKey("game_space_enabled")
        val GAME_PROFILE = stringPreferencesKey("game_profile")
        val GAME_DND_ENABLED = booleanPreferencesKey("game_dnd_enabled")
        val GAME_KEEP_SCREEN_ON = booleanPreferencesKey("game_keep_screen_on")
        val GAME_AUTO_FPS_OVERLAY = booleanPreferencesKey("game_auto_fps_overlay")
        val GAME_FAST_ANIMATIONS = booleanPreferencesKey("game_fast_animations")
        val GAME_TURBO_MONITOR_ENABLED = booleanPreferencesKey("game_turbo_monitor_enabled")
        val GAME_PANEL_AUTO_EXPAND = booleanPreferencesKey("game_panel_auto_expand")
        val PINNED_GAME_PACKAGES = stringSetPreferencesKey("pinned_game_packages")
        val LAST_HOST = stringPreferencesKey("last_host")
        val LAST_CONNECT_PORT = intPreferencesKey("last_connect_port")
    }

    val preferences: Flow<WirelessPreferences> = context.shellBridgeDataStore.data.map { prefs ->
        val backendName = prefs[Keys.EXECUTION_BACKEND]
        val backend = runCatching {
            if (backendName != null) ExecutionBackend.valueOf(backendName) else ExecutionBackend.AUTO
        }.getOrDefault(ExecutionBackend.AUTO)

        val fpsModeName = prefs[Keys.FPS_SOURCE_MODE]
        val fpsMode = runCatching {
            if (fpsModeName != null) FpsSourceMode.valueOf(fpsModeName) else FpsSourceMode.AUTO
        }.getOrDefault(FpsSourceMode.AUTO)

        val gameProfileName = prefs[Keys.GAME_PROFILE]
        val gameProfile = runCatching {
            if (gameProfileName != null) GamePerformanceProfile.valueOf(gameProfileName)
            else GamePerformanceProfile.BALANCED
        }.getOrDefault(GamePerformanceProfile.BALANCED)

        WirelessPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            terminalFontSizeSp = (prefs[Keys.TERMINAL_FONT_SIZE_SP] ?: 12).coerceIn(10, 18),
            autoConnectMdns = prefs[Keys.AUTO_CONNECT_MDNS] ?: true,
            autoRunScriptsOnConnect = prefs[Keys.AUTO_RUN_ON_CONNECT] ?: true,
            autoActivateShizukuOnConnect = prefs[Keys.AUTO_ACTIVATE_SHIZUKU] ?: false,
            executionBackend = backend,
            showInAppFpsOverlay = prefs[Keys.SHOW_IN_APP_FPS_OVERLAY] ?: false,
            fpsSourceMode = fpsMode,
            gameSpaceEnabled = prefs[Keys.GAME_SPACE_ENABLED] ?: false,
            gameProfile = gameProfile,
            gameDndEnabled = prefs[Keys.GAME_DND_ENABLED] ?: true,
            gameKeepScreenOn = prefs[Keys.GAME_KEEP_SCREEN_ON] ?: true,
            gameAutoFpsOverlay = prefs[Keys.GAME_AUTO_FPS_OVERLAY] ?: true,
            gameFastAnimations = prefs[Keys.GAME_FAST_ANIMATIONS] ?: true,
            gameTurboMonitorEnabled = prefs[Keys.GAME_TURBO_MONITOR_ENABLED] ?: false,
            gamePanelAutoExpand = prefs[Keys.GAME_PANEL_AUTO_EXPAND] ?: true,
            pinnedGamePackages = prefs[Keys.PINNED_GAME_PACKAGES] ?: emptySet(),
            lastHost = prefs[Keys.LAST_HOST] ?: "127.0.0.1",
            lastConnectPort = prefs[Keys.LAST_CONNECT_PORT] ?: 5555
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setTerminalFontSizeSp(sizeSp: Int) {
        context.shellBridgeDataStore.edit { it[Keys.TERMINAL_FONT_SIZE_SP] = sizeSp.coerceIn(10, 18) }
    }

    suspend fun setAutoConnectMdns(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.AUTO_CONNECT_MDNS] = enabled }
    }

    suspend fun setAutoRunScriptsOnConnect(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.AUTO_RUN_ON_CONNECT] = enabled }
    }

    suspend fun setAutoActivateShizukuOnConnect(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.AUTO_ACTIVATE_SHIZUKU] = enabled }
    }

    suspend fun setExecutionBackend(backend: ExecutionBackend) {
        context.shellBridgeDataStore.edit { it[Keys.EXECUTION_BACKEND] = backend.name }
    }

    suspend fun setShowInAppFpsOverlay(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.SHOW_IN_APP_FPS_OVERLAY] = enabled }
    }

    suspend fun setFpsSourceMode(mode: FpsSourceMode) {
        context.shellBridgeDataStore.edit { it[Keys.FPS_SOURCE_MODE] = mode.name }
    }

    suspend fun setGameSpaceEnabled(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.GAME_SPACE_ENABLED] = enabled }
    }

    suspend fun setGameProfile(profile: GamePerformanceProfile) {
        context.shellBridgeDataStore.edit { it[Keys.GAME_PROFILE] = profile.name }
    }

    suspend fun setGameDndEnabled(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.GAME_DND_ENABLED] = enabled }
    }

    suspend fun setGameKeepScreenOn(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.GAME_KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setGameAutoFpsOverlay(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.GAME_AUTO_FPS_OVERLAY] = enabled }
    }

    suspend fun setGameFastAnimations(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.GAME_FAST_ANIMATIONS] = enabled }
    }

    suspend fun setGameTurboMonitorEnabled(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.GAME_TURBO_MONITOR_ENABLED] = enabled }
    }

    suspend fun setGamePanelAutoExpand(enabled: Boolean) {
        context.shellBridgeDataStore.edit { it[Keys.GAME_PANEL_AUTO_EXPAND] = enabled }
    }

    suspend fun setPinnedGamePackages(packages: Set<String>) {
        context.shellBridgeDataStore.edit { it[Keys.PINNED_GAME_PACKAGES] = packages }
    }

    suspend fun saveLastEndpoint(host: String, port: Int) {
        context.shellBridgeDataStore.edit {
            it[Keys.LAST_HOST] = host
            it[Keys.LAST_CONNECT_PORT] = port
        }
    }
}
