package io.github.oxygenf2.repidocr_app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.oxygenf2.repidocr_app.ocr.OcrBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "repidocr_settings")

/** User preferences. Theme/locale apply immediately; backends apply on Apply. */
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.DEVICE,
    val saveHistory: Boolean = true,
    val detBackend: OcrBackend = OcrBackend.AUTO,
    val recBackend: OcrBackend = OcrBackend.AUTO,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AppLanguage { DEVICE, DE, EN, FR, JA, ZH, ZH_HANT }

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val LANGUAGE = stringPreferencesKey("language")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val DET_BACKEND = stringPreferencesKey("det_backend")
        val REC_BACKEND = stringPreferencesKey("rec_backend")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            theme = p[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            language = p[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.DEVICE,
            saveHistory = p[Keys.SAVE_HISTORY] ?: true,
            detBackend = p[Keys.DET_BACKEND]?.let { runCatching { OcrBackend.valueOf(it) }.getOrNull() } ?: OcrBackend.AUTO,
            recBackend = p[Keys.REC_BACKEND]?.let { runCatching { OcrBackend.valueOf(it) }.getOrNull() } ?: OcrBackend.AUTO,
        )
    }

    suspend fun setTheme(mode: ThemeMode) = context.dataStore.edit { it[Keys.THEME] = mode.name }
    suspend fun setLanguage(language: AppLanguage) = context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    suspend fun setSaveHistory(enabled: Boolean) = context.dataStore.edit { it[Keys.SAVE_HISTORY] = enabled }
    suspend fun setBackends(det: OcrBackend, rec: OcrBackend) {
        context.dataStore.edit {
            it[Keys.DET_BACKEND] = det.name
            it[Keys.REC_BACKEND] = rec.name
        }
    }
}
