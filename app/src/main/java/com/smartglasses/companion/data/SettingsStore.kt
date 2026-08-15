package com.smartglasses.companion.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "glasses_companion_settings")

class SettingsStore(private val context: Context) {
    private val wsUrlKey = stringPreferencesKey("ws_url")
    private val authTokenKey = stringPreferencesKey("auth_token")
    private val autoReconnectKey = booleanPreferencesKey("auto_reconnect")
    private val phoneMicDebugKey = booleanPreferencesKey("phone_mic_debug")
    private val harnessIdKey = stringPreferencesKey("harness_id")

    val settings: Flow<AppSettings> =
        context.settingsDataStore.data.map { prefs ->
            AppSettings(
                wsUrl = prefs[wsUrlKey].orEmpty(),
                authToken = prefs[authTokenKey].orEmpty(),
                autoReconnect = prefs[autoReconnectKey] ?: true,
                phoneMicDebug = prefs[phoneMicDebugKey] ?: false,
                harnessId = prefs[harnessIdKey] ?: "custom",
            )
        }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val current =
                AppSettings(
                    wsUrl = prefs[wsUrlKey].orEmpty(),
                    authToken = prefs[authTokenKey].orEmpty(),
                    autoReconnect = prefs[autoReconnectKey] ?: true,
                    phoneMicDebug = prefs[phoneMicDebugKey] ?: false,
                    harnessId = prefs[harnessIdKey] ?: "custom",
                )
            val next = transform(current)
            prefs[wsUrlKey] = next.wsUrl
            prefs[authTokenKey] = next.authToken
            prefs[autoReconnectKey] = next.autoReconnect
            prefs[phoneMicDebugKey] = next.phoneMicDebug
            prefs[harnessIdKey] = next.harnessId
        }
    }
}
