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

data class UserSettings(
    val themePreference: ThemePreference = ThemePreference.DARK,
    val stalenessThresholdDays: Int = 180,
    val includeSystemApps: Boolean = true,
    val localAlertsEnabled: Boolean = false,
    val localOnlyModeAcknowledged: Boolean = false,
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val STALENESS_DAYS = intPreferencesKey("staleness_threshold_days")
        val INCLUDE_SYSTEM = booleanPreferencesKey("include_system_apps")
        val LOCAL_ALERTS = booleanPreferencesKey("local_alerts_enabled")
        val LOCAL_ONLY_ACK = booleanPreferencesKey("local_only_mode_acknowledged")
    }

    val settingsFlow: Flow<UserSettings> = context.appGuardDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME]?.let { stored ->
            runCatching { ThemePreference.valueOf(stored) }.getOrNull()
        } ?: ThemePreference.DARK
        UserSettings(
            themePreference = theme,
            stalenessThresholdDays = prefs[Keys.STALENESS_DAYS] ?: 180,
            includeSystemApps = prefs[Keys.INCLUDE_SYSTEM] ?: true,
            localAlertsEnabled = prefs[Keys.LOCAL_ALERTS] ?: false,
            localOnlyModeAcknowledged = prefs[Keys.LOCAL_ONLY_ACK] ?: false,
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
}
