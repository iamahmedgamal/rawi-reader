package com.rawi.reader.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rawi.reader.data.model.DEFAULT_VOICE_PROFILE_ID
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Mood
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rawi_settings")

/** User settings. No account, no cloud sync — everything stays on device. */
class SettingsStore(private val context: Context) {

    private object Keys {
        val PREFERRED_ENGINE = stringPreferencesKey("preferred_engine")
        val VOICE_PROFILE_ID = stringPreferencesKey("voice_profile_id")
        val MOOD = stringPreferencesKey("mood")
        val RATE = floatPreferencesKey("rate")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val SLEEP_TIMER_MINUTES = intPreferencesKey("sleep_timer_minutes")
        val SHAKIR_DEFAULT_APPLIED = booleanPreferencesKey("shakir_default_applied")
    }

    val preferredEngine: Flow<EngineType> = context.dataStore.data.map { prefs ->
        runCatching { EngineType.valueOf(prefs[Keys.PREFERRED_ENGINE] ?: EngineType.SHAKIR.name) }
            .getOrDefault(EngineType.SHAKIR)
    }
    val voiceProfileId: Flow<String> = context.dataStore.data.map { it[Keys.VOICE_PROFILE_ID] ?: DEFAULT_VOICE_PROFILE_ID }
    val mood: Flow<Mood> = context.dataStore.data.map { prefs ->
        runCatching { Mood.valueOf(prefs[Keys.MOOD] ?: "CALM") }.getOrDefault(Mood.CALM)
    }
    val rate: Flow<Float> = context.dataStore.data.map { it[Keys.RATE] ?: 1f }
    val darkTheme: Flow<Boolean> = context.dataStore.data.map { it[Keys.DARK_THEME] ?: false }
    val sleepTimerMinutes: Flow<Int> = context.dataStore.data.map { it[Keys.SLEEP_TIMER_MINUTES] ?: 0 }

    /**
     * One-time migration: Shakir becomes the default voice/engine,
     * including for installs created when the flat system voice was
     * the default. Runs once; after that the user's own choice in
     * Settings is respected forever.
     */
    suspend fun ensureShakirDefault() {
        context.dataStore.edit { prefs ->
            if (prefs[Keys.SHAKIR_DEFAULT_APPLIED] != true) {
                prefs[Keys.PREFERRED_ENGINE] = EngineType.SHAKIR.name
                prefs[Keys.VOICE_PROFILE_ID] = DEFAULT_VOICE_PROFILE_ID
                prefs[Keys.SHAKIR_DEFAULT_APPLIED] = true
            }
        }
    }

    suspend fun setPreferredEngine(engine: EngineType) {
        context.dataStore.edit { it[Keys.PREFERRED_ENGINE] = engine.name }
    }

    suspend fun setVoiceProfileId(id: String) {
        context.dataStore.edit { it[Keys.VOICE_PROFILE_ID] = id }
    }

    suspend fun setMood(mood: Mood) {
        context.dataStore.edit { it[Keys.MOOD] = mood.name }
    }

    suspend fun setRate(rate: Float) {
        context.dataStore.edit { it[Keys.RATE] = rate }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun setSleepTimerMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.SLEEP_TIMER_MINUTES] = minutes }
    }
}
