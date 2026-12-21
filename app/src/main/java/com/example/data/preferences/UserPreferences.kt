package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appGuardDataStore: DataStore<Preferences> by preferencesDataStore(name = "appguard_prefs")

enum class CommandPrefixMode(val label: String, val example: String) {
    RAW("Raw", "pm trim-caches 2G"),
    RISH("rish -c", "rish -c 'pm trim-caches 2G'"),
    SHORT_S("s -c", "s -c 'pm trim-caches 2G'"),
    HOME_RISH("\$HOME/rish", "RISH_APPLICATION_ID=com.termux \$HOME/rish -c 'pm trim-caches 2G'");

    fun formatCommand(rawCommand: String): String {
        val cleaned = rawCommand.trim().removePrefix("$ ").trim()
        if (cleaned.isEmpty() || this == RAW) return cleaned
        val alreadyPrefixed = cleaned.startsWith("rish") ||
            cleaned.startsWith("\$HOME/rish") ||
            cleaned.startsWith("s ") ||
            cleaned.startsWith("RISH_APPLICATION_ID=") ||
            cleaned.startsWith("termux-setup-storage") ||
            cleaned.startsWith("pkg ") ||
            cleaned.startsWith("adb ") ||
            cleaned.startsWith("cp ") ||
            cleaned.startsWith("chmod ") ||
            cleaned.startsWith("mkdir ") ||
            cleaned.startsWith("export ")
        if (alreadyPrefixed) return cleaned

        val escaped = cleaned.replace("'", "'\\''")
        return when (this) {
            RAW -> cleaned
            RISH -> "rish -c '$escaped'"
            SHORT_S -> "s -c '$escaped'"
            HOME_RISH -> "RISH_APPLICATION_ID=com.termux \$HOME/rish -c '$escaped'"
        }
    }
}

data class UserSettings(
    val themePreference: ThemePreference = ThemePreference.DARK,
    val stalenessThresholdDays: Int = 180,
    val includeSystemApps: Boolean = true,
    val localAlertsEnabled: Boolean = false,
    val localOnlyModeAcknowledged: Boolean = false,
    val autoCheckLibraryUpdates: Boolean = true,
    val commandPrefixMode: CommandPrefixMode = CommandPrefixMode.RISH,
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val STALENESS_DAYS = intPreferencesKey("staleness_threshold_days")
        val INCLUDE_SYSTEM = booleanPreferencesKey("include_system_apps")
        val LOCAL_ALERTS = booleanPreferencesKey("local_alerts_enabled")
        val LOCAL_ONLY_ACK = booleanPreferencesKey("local_only_mode_acknowledged")
        val AUTO_CHECK_LIBRARY = booleanPreferencesKey("auto_check_library_updates")
        val COMMAND_PREFIX_MODE = stringPreferencesKey("command_prefix_mode")
    }

    val settingsFlow: Flow<UserSettings> = context.appGuardDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME]?.let { stored ->
            runCatching { ThemePreference.valueOf(stored) }.getOrNull()
        } ?: ThemePreference.DARK
        val prefixMode = prefs[Keys.COMMAND_PREFIX_MODE]?.let { stored ->
            runCatching { CommandPrefixMode.valueOf(stored) }.getOrNull()
        } ?: CommandPrefixMode.RISH
        UserSettings(
            themePreference = theme,
            stalenessThresholdDays = prefs[Keys.STALENESS_DAYS] ?: 180,
            includeSystemApps = prefs[Keys.INCLUDE_SYSTEM] ?: true,
            localAlertsEnabled = prefs[Keys.LOCAL_ALERTS] ?: false,
            localOnlyModeAcknowledged = prefs[Keys.LOCAL_ONLY_ACK] ?: false,
            autoCheckLibraryUpdates = prefs[Keys.AUTO_CHECK_LIBRARY] ?: true,
            commandPrefixMode = prefixMode,
        )
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.appGuardDataStore.edit { it[Keys.THEME] = preference.name }
    }

    suspend fun setStalenessThresholdDays(days: Int) {
        context.appGuardDataStore.edit { it[Keys.STALENESS_DAYS] = days.coerceIn(60, 730) }
    }

    suspend fun setIncludeSystemApps(include: Boolean) {
        context.appGuardDataStore.edit { it[Keys.INCLUDE_SYSTEM] = include }
    }

    suspend fun setLocalAlertsEnabled(enabled: Boolean) {
        context.appGuardDataStore.edit { it[Keys.LOCAL_ALERTS] = enabled }
    }

    suspend fun setLocalOnlyModeAcknowledged(acknowledged: Boolean) {
        context.appGuardDataStore.edit { it[Keys.LOCAL_ONLY_ACK] = acknowledged }
    }

    suspend fun setAutoCheckLibraryUpdates(enabled: Boolean) {
        context.appGuardDataStore.edit { it[Keys.AUTO_CHECK_LIBRARY] = enabled }
    }

    suspend fun setCommandPrefixMode(mode: CommandPrefixMode) {
        context.appGuardDataStore.edit { it[Keys.COMMAND_PREFIX_MODE] = mode.name }
    }
}
