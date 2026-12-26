package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import com.example.data.model.UploadHostPreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appShareDataStore: DataStore<Preferences> by preferencesDataStore(name = "app_share_prefs")

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val hostPreference: UploadHostPreference = UploadHostPreference.AUTO,
    val defaultExpiryHours: Int = 24,
    val defaultIsUnlimited: Boolean = false,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HOST_PREF = stringPreferencesKey("host_pref")
        val DEFAULT_EXPIRY_HOURS = intPreferencesKey("default_expiry_hours")
        val DEFAULT_IS_UNLIMITED = booleanPreferencesKey("default_is_unlimited")
    }

    val settingsFlow: Flow<UserSettings> = context.appShareDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.SYSTEM

        val host = prefs[Keys.HOST_PREF]?.let { raw ->
            runCatching { UploadHostPreference.valueOf(raw) }.getOrNull()
        } ?: UploadHostPreference.AUTO

        val hours = (prefs[Keys.DEFAULT_EXPIRY_HOURS] ?: 24).coerceIn(1, 24)
        val unlimited = prefs[Keys.DEFAULT_IS_UNLIMITED] ?: false

        UserSettings(
            themeMode = theme,
            hostPreference = host,
            defaultExpiryHours = hours,
            defaultIsUnlimited = unlimited,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.appShareDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setHostPreference(pref: UploadHostPreference) {
        context.appShareDataStore.edit { it[Keys.HOST_PREF] = pref.name }
    }

    suspend fun setDefaultExpiry(hours: Int, isUnlimited: Boolean) {
        context.appShareDataStore.edit {
            it[Keys.DEFAULT_EXPIRY_HOURS] = hours.coerceIn(1, 24)
            it[Keys.DEFAULT_IS_UNLIMITED] = isUnlimited
        }
    }
}
