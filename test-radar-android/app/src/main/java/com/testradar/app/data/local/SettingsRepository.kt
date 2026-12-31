package com.testradar.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "testradar_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_SEED = stringPreferencesKey("color_seed")
        val LANGUAGE = stringPreferencesKey("app_language")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val USE_OFFLINE_OCR = booleanPreferencesKey("use_offline_ocr")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val REMINDER_OFFSETS = stringPreferencesKey("reminder_offsets")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val themeMode = prefs[Keys.THEME_MODE]
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.DARK
        val colorSeed = prefs[Keys.COLOR_SEED]
            ?.let { runCatching { ColorSeed.valueOf(it) }.getOrNull() }
            ?: ColorSeed.DYNAMIC
        val language = prefs[Keys.LANGUAGE]
            ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.EN
        val offsets = prefs[Keys.REMINDER_OFFSETS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it >= 0 }
            ?.distinct()
            ?.sortedDescending()
            ?: listOf(3, 1)

        val storedModel = prefs[Keys.GEMINI_MODEL]
        val activeModel = if (storedModel != null && storedModel in AppSettings.AVAILABLE_MODELS) {
            storedModel
        } else {
            AppSettings.DEFAULT_GEMINI_MODEL
        }

        AppSettings(
            themeMode = themeMode,
            colorSeed = colorSeed,
            language = language,
            geminiApiKey = ApiKeyCipher.decrypt(prefs[Keys.GEMINI_API_KEY].orEmpty()),
            geminiModel = activeModel,
            useOfflineOcr = prefs[Keys.USE_OFFLINE_OCR] ?: false,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            reminderOffsetsDays = offsets,
            reminderHour = (prefs[Keys.REMINDER_HOUR] ?: 18).coerceIn(0, 23),
            reminderMinute = (prefs[Keys.REMINDER_MINUTE] ?: 0).coerceIn(0, 59)
        )
    }

    suspend fun current(): AppSettings = settings.first()

    /**
     * Re-encrypts any pre-v1.4.0 plaintext Gemini API key using Android Keystore AES-256-GCM.
     */
    suspend fun migratePlaintextApiKeyIfNeeded() {
        context.settingsDataStore.edit { prefs ->
            val raw = prefs[Keys.GEMINI_API_KEY].orEmpty()
            if (raw.isNotBlank() && !ApiKeyCipher.isEncrypted(raw)) {
                prefs[Keys.GEMINI_API_KEY] = ApiKeyCipher.encrypt(raw)
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setColorSeed(seed: ColorSeed) {
        context.settingsDataStore.edit { it[Keys.COLOR_SEED] = seed.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setGeminiApiKey(key: String) {
        val trimmed = key.trim()
        val stored = if (trimmed.isEmpty()) "" else ApiKeyCipher.encrypt(trimmed)
        context.settingsDataStore.edit { it[Keys.GEMINI_API_KEY] = stored }
    }

    suspend fun setGeminiModel(model: String) {
        context.settingsDataStore.edit { it[Keys.GEMINI_MODEL] = model }
    }

    suspend fun setUseOfflineOcr(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.USE_OFFLINE_OCR] = enabled }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.REMINDERS_ENABLED] = enabled }
    }

    suspend fun setReminderOffsets(offsets: List<Int>) {
        val clean = offsets.filter { it >= 0 }.distinct().sortedDescending()
        context.settingsDataStore.edit { it[Keys.REMINDER_OFFSETS] = clean.joinToString(",") }
    }

    suspend fun setReminderTime(hour: Int, minute: Int) {
        context.settingsDataStore.edit {
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }
}
