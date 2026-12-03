package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vyroDataStore: DataStore<Preferences> by preferencesDataStore(name = "vyro_prefs")

data class LocalAppPreferences(
    val themeMode: String = "dark", // "dark", "light", "system"
    val lowDataMode: Boolean = false,
    val language: String = "English",
    val recentSearches: List<String> = emptyList(),
)

class PreferencesRepository(private val context: Context) {
    private val dataStore = context.applicationContext.vyroDataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LOW_DATA_MODE = booleanPreferencesKey("low_data_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    }

    val preferencesFlow: Flow<LocalAppPreferences> = dataStore.data.map { prefs ->
        val rawSearches = prefs[Keys.RECENT_SEARCHES].orEmpty()
        val searches = rawSearches
            .split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        LocalAppPreferences(
            themeMode = prefs[Keys.THEME_MODE] ?: "dark",
            lowDataMode = prefs[Keys.LOW_DATA_MODE] ?: false,
            language = prefs[Keys.LANGUAGE] ?: "English",
            recentSearches = searches,
        )
    }

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setLowDataMode(enabled: Boolean) {
        dataStore.edit { it[Keys.LOW_DATA_MODE] = enabled }
    }

    suspend fun setLanguage(language: String) {
        dataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun addRecentSearch(query: String) {
        val cleaned = query.trim().replace("|", "")
        if (cleaned.length < 2) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES].orEmpty()
                .split("|")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(cleaned, ignoreCase = true) }
            val updated = (listOf(cleaned) + current).take(10)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("|")
        }
    }

    suspend fun clearRecentSearches() {
        dataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
    }
}
