package com.alqercity.wirelessreceive.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "wireless_receive_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = intPreferencesKey("accent_color")
        val CUSTOM_FOLDER_URI = stringPreferencesKey("custom_folder_uri")
        val CUSTOM_FOLDER_LABEL = stringPreferencesKey("custom_folder_label")
        val ASK_BEFORE_ACCEPTING = booleanPreferencesKey("ask_before_accepting")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            accentColorArgb = prefs[Keys.ACCENT_COLOR] ?: DEFAULT_ACCENT_COLOR,
            customFolderUri = prefs[Keys.CUSTOM_FOLDER_URI],
            customFolderLabel = prefs[Keys.CUSTOM_FOLDER_LABEL],
            askBeforeAccepting = prefs[Keys.ASK_BEFORE_ACCEPTING] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setAccentColor(argb: Int) {
        context.dataStore.edit { it[Keys.ACCENT_COLOR] = argb }
    }

    suspend fun setCustomFolder(uri: String?, label: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(Keys.CUSTOM_FOLDER_URI)
                prefs.remove(Keys.CUSTOM_FOLDER_LABEL)
            } else {
                prefs[Keys.CUSTOM_FOLDER_URI] = uri
                prefs[Keys.CUSTOM_FOLDER_LABEL] = label ?: "Custom folder"
            }
        }
    }

    suspend fun setAskBeforeAccepting(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ASK_BEFORE_ACCEPTING] = enabled }
    }
}
