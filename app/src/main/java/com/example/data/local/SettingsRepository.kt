package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.sampleCrateSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "samplecrate_settings"
)

enum class WinampSkinTheme(val label: String) {
    CLASSIC_GREEN("Classic Phosphor"),
    STUDIO_AMBER("Studio Amber"),
    CYBER_CYAN("Cyber Cyan");

    companion object {
        fun fromName(name: String?): WinampSkinTheme =
            entries.firstOrNull { it.name == name } ?: CLASSIC_GREEN
    }
}

enum class EqPresetOption(val label: String, val bandFactors: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass Boost", listOf(0.85f, 0.50f, 0.05f, -0.10f, 0.15f)),
    HIP_HOP("Hip-Hop", listOf(0.75f, 0.45f, -0.10f, 0.25f, 0.45f)),
    ROCK("Rock", listOf(0.60f, 0.25f, -0.20f, 0.35f, 0.65f)),
    VOCAL("Vocal Clear", listOf(-0.25f, 0.15f, 0.65f, 0.55f, 0.20f)),
    STUDIO_MASTER("Studio Warm", listOf(0.35f, 0.20f, 0.10f, 0.30f, 0.45f));

    companion object {
        fun fromName(name: String?): EqPresetOption =
            entries.firstOrNull { it.name == name } ?: STUDIO_MASTER
    }
}

data class AppSettings(
    val darkTheme: Boolean = true,
    val dynamicColor: Boolean = false,
    val hdSampleRateHz: Int = 48_000,
    val preferUnprocessedMic: Boolean = true,
    val adaptiveGainBoost: Boolean = true,
    val maxCaptureSeconds: Int = 45,
    val winampSkin: WinampSkinTheme = WinampSkinTheme.CLASSIC_GREEN,
    val defaultEqPreset: EqPresetOption = EqPresetOption.STUDIO_MASTER,
    val autoLoadWinampQueue: Boolean = true,
    val autoStandardizeTagsOnScan: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HD_SAMPLE_RATE = intPreferencesKey("hd_sample_rate_hz")
        val PREFER_UNPROCESSED = booleanPreferencesKey("prefer_unprocessed_mic")
        val ADAPTIVE_GAIN_BOOST = booleanPreferencesKey("adaptive_gain_boost")
        val MAX_CAPTURE_SECONDS = intPreferencesKey("max_capture_seconds")
        val WINAMP_SKIN = stringPreferencesKey("winamp_skin")
        val DEFAULT_EQ_PRESET = stringPreferencesKey("default_eq_preset")
        val AUTO_LOAD_WINAMP_QUEUE = booleanPreferencesKey("auto_load_winamp_queue")
        val AUTO_STANDARDIZE_TAGS_ON_SCAN = booleanPreferencesKey("auto_standardize_tags_on_scan")
    }

    val settingsFlow: Flow<AppSettings> = context.sampleCrateSettingsStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AppSettings(
                darkTheme = prefs[Keys.DARK_THEME] ?: true,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                hdSampleRateHz = prefs[Keys.HD_SAMPLE_RATE] ?: 48_000,
                preferUnprocessedMic = prefs[Keys.PREFER_UNPROCESSED] ?: true,
                adaptiveGainBoost = prefs[Keys.ADAPTIVE_GAIN_BOOST] ?: true,
                maxCaptureSeconds = prefs[Keys.MAX_CAPTURE_SECONDS] ?: 45,
                winampSkin = WinampSkinTheme.fromName(prefs[Keys.WINAMP_SKIN]),
                defaultEqPreset = EqPresetOption.fromName(prefs[Keys.DEFAULT_EQ_PRESET]),
                autoLoadWinampQueue = prefs[Keys.AUTO_LOAD_WINAMP_QUEUE] ?: true,
                autoStandardizeTagsOnScan = prefs[Keys.AUTO_STANDARDIZE_TAGS_ON_SCAN] ?: true
            )
        }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.sampleCrateSettingsStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.sampleCrateSettingsStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setHdSampleRateHz(sampleRateHz: Int) {
        val safeRate = if (sampleRateHz == 44_100) 44_100 else 48_000
        context.sampleCrateSettingsStore.edit { it[Keys.HD_SAMPLE_RATE] = safeRate }
    }

    suspend fun setPreferUnprocessedMic(enabled: Boolean) {
        context.sampleCrateSettingsStore.edit { it[Keys.PREFER_UNPROCESSED] = enabled }
    }

    suspend fun setAdaptiveGainBoost(enabled: Boolean) {
        context.sampleCrateSettingsStore.edit { it[Keys.ADAPTIVE_GAIN_BOOST] = enabled }
    }

    suspend fun setMaxCaptureSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(15, 45)
        context.sampleCrateSettingsStore.edit { it[Keys.MAX_CAPTURE_SECONDS] = clamped }
    }

    suspend fun setWinampSkin(skin: WinampSkinTheme) {
        context.sampleCrateSettingsStore.edit { it[Keys.WINAMP_SKIN] = skin.name }
    }

    suspend fun setDefaultEqPreset(preset: EqPresetOption) {
        context.sampleCrateSettingsStore.edit { it[Keys.DEFAULT_EQ_PRESET] = preset.name }
    }

    suspend fun setAutoLoadWinampQueue(enabled: Boolean) {
        context.sampleCrateSettingsStore.edit { it[Keys.AUTO_LOAD_WINAMP_QUEUE] = enabled }
    }

    suspend fun setAutoStandardizeTagsOnScan(enabled: Boolean) {
        context.sampleCrateSettingsStore.edit { it[Keys.AUTO_STANDARDIZE_TAGS_ON_SCAN] = enabled }
    }
}
