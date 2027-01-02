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
import com.testradar.app.data.parser.GeminiVisionParser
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
        val MORNING_BRIEFING_ENABLED = booleanPreferencesKey("morning_briefing_enabled")
        val MORNING_BRIEFING_HOUR = intPreferencesKey("morning_briefing_hour")
        val MORNING_BRIEFING_MINUTE = intPreferencesKey("morning_briefing_minute")
    }

    private val decryptCacheLock = Any()
    private var lastRawCiphertext: String? = null
    private var lastDecryptedKey: String = ""

    private fun decryptCached(raw: String): String {
        if (raw.isBlank()) {
            synchronized(decryptCacheLock) {
                lastRawCiphertext = raw
                lastDecryptedKey = ""
            }
            return ""
        }
        synchronized(decryptCacheLock) {
            if (lastRawCiphertext == raw) return lastDecryptedKey
        }
        val decrypted = ApiKeyCipher.decrypt(raw)
        synchronized(decryptCacheLock) {
            lastRawCiphertext = raw
            lastDecryptedKey = decrypted
        }
        return decrypted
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

        val storedModel = prefs[Keys.GEMINI_MODEL]?.trim()
        val activeModel = if (!storedModel.isNullOrBlank() && GeminiVisionParser.isValidModelId(storedModel)) {
            storedModel
        } else {
            AppSettings.DEFAULT_GEMINI_MODEL
        }

        AppSettings(
            themeMode = themeMode,
            colorSeed = colorSeed,
            language = language,
            geminiApiKey = decryptCached(prefs[Keys.GEMINI_API_KEY].orEmpty()),
            geminiModel = activeModel,
            useOfflineOcr = prefs[Keys.USE_OFFLINE_OCR] ?: false,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            reminderOffsetsDays = offsets,
            reminderHour = (prefs[Keys.REMINDER_HOUR] ?: 18).coerceIn(0, 23),
            reminderMinute = (prefs[Keys.REMINDER_MINUTE] ?: 0).coerceIn(0, 59),
            morningBriefingEnabled = prefs[Keys.MORNING_BRIEFING_ENABLED] ?: false,
            morningBriefingHour = (prefs[Keys.MORNING_BRIEFING_HOUR] ?: 7).coerceIn(0, 23),
            morningBriefingMinute = (prefs[Keys.MORNING_BRIEFING_MINUTE] ?: 30).coerceIn(0, 59)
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
                val encrypted = ApiKeyCipher.encryptOrNull(raw)
                if (encrypted != null) {
                    prefs[Keys.GEMINI_API_KEY] = encrypted
                }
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

    /**
     * Encrypts and persists [key]. Returns `false` if Keystore encryption fails
     * (in which case no plaintext is written).
     */
    suspend fun setGeminiApiKey(key: String): Boolean {
        val trimmed = key.trim()
        val stored = if (trimmed.isEmpty()) {
            ""
        } else {
            ApiKeyCipher.encryptOrNull(trimmed) ?: return false
        }
        context.settingsDataStore.edit { it[Keys.GEMINI_API_KEY] = stored }
        return true
    }

    suspend fun setGeminiModel(model: String) {
        val trimmed = model.trim()
        if (GeminiVisionParser.isValidModelId(trimmed)) {
            context.settingsDataStore.edit { it[Keys.GEMINI_MODEL] = trimmed }
        }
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

    suspend fun toggleReminderOffset(days: Int) {
        if (days < 0) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.REMINDER_OFFSETS]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it >= 0 }
                ?.toMutableSet()
                ?: mutableSetOf(3, 1)
            if (days in current) {
                current.remove(days)
            } else {
                current.add(days)
            }
            prefs[Keys.REMINDER_OFFSETS] = current.sortedDescending().joinToString(",")
        }
    }

    suspend fun setReminderTime(hour: Int, minute: Int) {
        context.settingsDataStore.edit {
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setMorningBriefingEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.MORNING_BRIEFING_ENABLED] = enabled }
    }

    suspend fun setMorningBriefingTime(hour: Int, minute: Int) {
        context.settingsDataStore.edit {
            it[Keys.MORNING_BRIEFING_HOUR] = hour.coerceIn(0, 23)
            it[Keys.MORNING_BRIEFING_MINUTE] = minute.coerceIn(0, 59)
        }
    }
}
