package com.af.youtube.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "af_youtube_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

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
    val dynamicColorEnabled: Boolean = false,
    val autoFullscreenLandscape: Boolean = true,
    val desktopMode: Boolean = false,
    val fullscreenExtendedMode: Boolean = false,
    val sponsorBlockEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val gestureControlsEnabled: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val videoQuality: VideoQualityPreference = VideoQualityPreference.HIGHRES,
    val lastVideoUrl: String? = null,
    val lastVideoTitle: String? = null,
    val lastVideoPositionMs: Long = 0L
)

class UserPreferencesRepository(private val context: Context) {

    private object PreferencesKeys {
        val AD_BLOCK_ENABLED = booleanPreferencesKey("ad_block_enabled")
        val COSMETIC_FILTER_ENABLED = booleanPreferencesKey("cosmetic_filter_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val AUTO_FULLSCREEN_LANDSCAPE = booleanPreferencesKey("auto_fullscreen_landscape")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val FULLSCREEN_EXTENDED_MODE = booleanPreferencesKey("fullscreen_extended_mode")
        val SPONSOR_BLOCK_ENABLED = booleanPreferencesKey("sponsor_block_enabled")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val GESTURE_CONTROLS_ENABLED = booleanPreferencesKey("gesture_controls_enabled")
        val DEFAULT_PLAYBACK_SPEED = floatPreferencesKey("default_playback_speed")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val LAST_VIDEO_URL = stringPreferencesKey("last_video_url")
        val LAST_VIDEO_TITLE = stringPreferencesKey("last_video_title")
        val LAST_VIDEO_POSITION_MS = longPreferencesKey("last_video_position_ms")
    }

    val adBlockEnabled: Flow<Boolean> = context.dataStore.data
        .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
        .map { preferences ->
            preferences[PreferencesKeys.AD_BLOCK_ENABLED] ?: true
        }

    val cosmeticFilterEnabled: Flow<Boolean> = context.dataStore.data
        .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
        .map { preferences ->
            preferences[PreferencesKeys.COSMETIC_FILTER_ENABLED] ?: true
        }

    val appPreferences: Flow<AppPreferences> = context.dataStore.data
        .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
        .map { preferences ->
        val themeRaw = preferences[PreferencesKeys.THEME_MODE] ?: AppThemeMode.OLED_DARK.name
        val theme = runCatching { AppThemeMode.valueOf(themeRaw) }.getOrDefault(AppThemeMode.OLED_DARK)
        val qualityRaw = preferences[PreferencesKeys.VIDEO_QUALITY] ?: VideoQualityPreference.HIGHRES.name
        val quality = runCatching { VideoQualityPreference.valueOf(qualityRaw) }.getOrDefault(VideoQualityPreference.HIGHRES)

        AppPreferences(
            adBlockEnabled = preferences[PreferencesKeys.AD_BLOCK_ENABLED] ?: true,
            cosmeticFilterEnabled = preferences[PreferencesKeys.COSMETIC_FILTER_ENABLED] ?: true,
            themeMode = theme,
            dynamicColorEnabled = preferences[PreferencesKeys.DYNAMIC_COLOR_ENABLED] ?: false,
            autoFullscreenLandscape = preferences[PreferencesKeys.AUTO_FULLSCREEN_LANDSCAPE] ?: true,
            desktopMode = preferences[PreferencesKeys.DESKTOP_MODE] ?: false,
            fullscreenExtendedMode = preferences[PreferencesKeys.FULLSCREEN_EXTENDED_MODE] ?: false,
            sponsorBlockEnabled = preferences[PreferencesKeys.SPONSOR_BLOCK_ENABLED] ?: true,
            hapticFeedbackEnabled = preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true,
            gestureControlsEnabled = preferences[PreferencesKeys.GESTURE_CONTROLS_ENABLED] ?: true,
            defaultPlaybackSpeed = (preferences[PreferencesKeys.DEFAULT_PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.25f, 3.0f),
            videoQuality = quality,
            lastVideoUrl = preferences[PreferencesKeys.LAST_VIDEO_URL],
            lastVideoTitle = preferences[PreferencesKeys.LAST_VIDEO_TITLE],
            lastVideoPositionMs = preferences[PreferencesKeys.LAST_VIDEO_POSITION_MS] ?: 0L
        )
    }

    suspend fun setAdBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.AD_BLOCK_ENABLED] = enabled }
    }

    suspend fun setCosmeticFilterEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.COSMETIC_FILTER_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[PreferencesKeys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.DYNAMIC_COLOR_ENABLED] = enabled }
    }

    suspend fun setAutoFullscreenLandscape(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.AUTO_FULLSCREEN_LANDSCAPE] = enabled }
    }

    suspend fun setDesktopMode(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.DESKTOP_MODE] = enabled }
    }

    suspend fun setFullscreenExtendedMode(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.FULLSCREEN_EXTENDED_MODE] = enabled }
    }

    suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.SPONSOR_BLOCK_ENABLED] = enabled }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] = enabled }
    }

    suspend fun setGestureControlsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.GESTURE_CONTROLS_ENABLED] = enabled }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[PreferencesKeys.DEFAULT_PLAYBACK_SPEED] = speed.coerceIn(0.25f, 3.0f) }
    }

    suspend fun setVideoQuality(quality: VideoQualityPreference) {
        context.dataStore.edit { it[PreferencesKeys.VIDEO_QUALITY] = quality.name }
    }

    suspend fun saveLastPlayback(url: String, title: String, positionMs: Long) {
        if (url.isBlank() || !url.contains("/watch")) return
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.LAST_VIDEO_URL] = url
            if (title.isNotBlank()) {
                prefs[PreferencesKeys.LAST_VIDEO_TITLE] = title
            }
            prefs[PreferencesKeys.LAST_VIDEO_POSITION_MS] = positionMs.coerceAtLeast(0L)
        }
    }

    suspend fun clearLastPlaybackState() {
        context.dataStore.edit { prefs ->
            prefs.remove(PreferencesKeys.LAST_VIDEO_URL)
            prefs.remove(PreferencesKeys.LAST_VIDEO_TITLE)
            prefs.remove(PreferencesKeys.LAST_VIDEO_POSITION_MS)
        }
    }
}
