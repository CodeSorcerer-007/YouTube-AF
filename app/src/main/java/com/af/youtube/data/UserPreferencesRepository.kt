package com.af.youtube.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "af_youtube_settings")

enum class AppThemeMode {
    OLED_DARK,
    DARK,
    LIGHT,
    SYSTEM
}

enum class VideoQualityPreference(val displayName: String, val qualityCode: String) {
    HIGHRES("Maximum (1080p / 4K)", "highres"),
    HD720("Balanced (720p)", "hd720"),
    MEDIUM("Data Saver (480p / 360p)", "medium"),
    AUTO("Auto / Adaptive", "auto")
}

data class AppPreferences(
    val adBlockEnabled: Boolean = true,
    val cosmeticFilterEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.OLED_DARK,
    val autoFullscreenLandscape: Boolean = true,
    val desktopMode: Boolean = false,
    val fullscreenExtendedMode: Boolean = false,
    val sponsorBlockEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val videoQuality: VideoQualityPreference = VideoQualityPreference.HIGHRES
)

class UserPreferencesRepository(private val context: Context) {

    private object PreferencesKeys {
        val AD_BLOCK_ENABLED = booleanPreferencesKey("ad_block_enabled")
        val COSMETIC_FILTER_ENABLED = booleanPreferencesKey("cosmetic_filter_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_FULLSCREEN_LANDSCAPE = booleanPreferencesKey("auto_fullscreen_landscape")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val FULLSCREEN_EXTENDED_MODE = booleanPreferencesKey("fullscreen_extended_mode")
        val SPONSOR_BLOCK_ENABLED = booleanPreferencesKey("sponsor_block_enabled")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
    }

    val adBlockEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.AD_BLOCK_ENABLED] ?: true
    }

    val cosmeticFilterEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.COSMETIC_FILTER_ENABLED] ?: true
    }

    val themeMode: Flow<AppThemeMode> = context.dataStore.data.map { preferences ->
        val raw = preferences[PreferencesKeys.THEME_MODE] ?: AppThemeMode.OLED_DARK.name
        try {
            AppThemeMode.valueOf(raw)
        } catch (e: Exception) {
            AppThemeMode.OLED_DARK
        }
    }

    val autoFullscreenLandscape: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.AUTO_FULLSCREEN_LANDSCAPE] ?: true
    }

    val desktopMode: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.DESKTOP_MODE] ?: false
    }

    val fullscreenExtendedMode: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.FULLSCREEN_EXTENDED_MODE] ?: false
    }

    val sponsorBlockEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SPONSOR_BLOCK_ENABLED] ?: true
    }

    val hapticFeedbackEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true
    }

    val videoQuality: Flow<VideoQualityPreference> = context.dataStore.data.map { preferences ->
        val raw = preferences[PreferencesKeys.VIDEO_QUALITY] ?: VideoQualityPreference.HIGHRES.name
        try {
            VideoQualityPreference.valueOf(raw)
        } catch (e: Exception) {
            VideoQualityPreference.HIGHRES
        }
    }

    val appPreferences: Flow<AppPreferences> = context.dataStore.data.map { preferences ->
        val themeRaw = preferences[PreferencesKeys.THEME_MODE] ?: AppThemeMode.OLED_DARK.name
        val theme = try {
            AppThemeMode.valueOf(themeRaw)
        } catch (e: Exception) {
            AppThemeMode.OLED_DARK
        }
        val qualityRaw = preferences[PreferencesKeys.VIDEO_QUALITY] ?: VideoQualityPreference.HIGHRES.name
        val quality = try {
            VideoQualityPreference.valueOf(qualityRaw)
        } catch (e: Exception) {
            VideoQualityPreference.HIGHRES
        }
        AppPreferences(
            adBlockEnabled = preferences[PreferencesKeys.AD_BLOCK_ENABLED] ?: true,
            cosmeticFilterEnabled = preferences[PreferencesKeys.COSMETIC_FILTER_ENABLED] ?: true,
            themeMode = theme,
            autoFullscreenLandscape = preferences[PreferencesKeys.AUTO_FULLSCREEN_LANDSCAPE] ?: true,
            desktopMode = preferences[PreferencesKeys.DESKTOP_MODE] ?: false,
            fullscreenExtendedMode = preferences[PreferencesKeys.FULLSCREEN_EXTENDED_MODE] ?: false,
            sponsorBlockEnabled = preferences[PreferencesKeys.SPONSOR_BLOCK_ENABLED] ?: true,
            hapticFeedbackEnabled = preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true,
            videoQuality = quality
        )
    }

    suspend fun setAdBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.AD_BLOCK_ENABLED] = enabled
        }
    }

    suspend fun setCosmeticFilterEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.COSMETIC_FILTER_ENABLED] = enabled
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAutoFullscreenLandscape(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_FULLSCREEN_LANDSCAPE] = enabled
        }
    }

    suspend fun setDesktopMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DESKTOP_MODE] = enabled
        }
    }

    suspend fun setFullscreenExtendedMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULLSCREEN_EXTENDED_MODE] = enabled
        }
    }

    suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SPONSOR_BLOCK_ENABLED] = enabled
        }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] = enabled
        }
    }

    suspend fun setVideoQuality(quality: VideoQualityPreference) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.VIDEO_QUALITY] = quality.name
        }
    }
}
