package com.af.youtube.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.af.youtube.BuildConfig
import com.af.youtube.R
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.data.AppThemeMode
import com.af.youtube.data.VideoQualityPreference
import com.af.youtube.ui.components.PLAYBACK_SPEED_OPTIONS
import com.af.youtube.ui.components.PrivacyClearDialog
import com.af.youtube.ui.theme.LocalAFSemanticColors
import com.af.youtube.ui.theme.TabularNumericStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    adBlockEnabled: Boolean,
    onToggleAdBlock: (Boolean) -> Unit,
    cosmeticFilterEnabled: Boolean,
    onToggleCosmeticFilter: (Boolean) -> Unit,
    themeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    dynamicColorEnabled: Boolean = false,
    onToggleDynamicColor: (Boolean) -> Unit = {},
    videoQuality: VideoQualityPreference = VideoQualityPreference.HIGHRES,
    onSelectVideoQuality: (VideoQualityPreference) -> Unit = {},
    defaultPlaybackSpeed: Float = 1.0f,
    onSelectDefaultPlaybackSpeed: (Float) -> Unit = {},
    autoFullscreenLandscape: Boolean,
    onToggleAutoFullscreen: (Boolean) -> Unit,
    desktopMode: Boolean,
    onToggleDesktopMode: (Boolean) -> Unit,
    fullscreenExtendedMode: Boolean = false,
    onToggleFullscreenExtendedMode: (Boolean) -> Unit = {},
    gestureControlsEnabled: Boolean = true,
    onToggleGestureControls: (Boolean) -> Unit = {},
    sponsorBlockEnabled: Boolean = true,
    onToggleSponsorBlock: (Boolean) -> Unit = {},
    hapticFeedbackEnabled: Boolean = true,
    onToggleHapticFeedback: (Boolean) -> Unit = {},
    filterLists: List<FilterListStatus>,
    isUpdatingFilters: Boolean,
    onUpdateFiltersClick: () -> Unit,
    onClearPrivacyData: (clearCookies: Boolean, clearStorage: Boolean, clearCache: Boolean) -> Unit,
    onBackClick: () -> Unit,
    filterUpdateMessage: String? = null,
    downloadsCount: Int = 0,
    extractorEngineVersion: String? = null,
    isUpdatingEngine: Boolean = false,
    engineUpdateMessage: String? = null,
    onOpenDownloadsClick: () -> Unit = {},
    onUpdateEngineClick: () -> Unit = {}
) {
    var showClearDialog by remember { mutableStateOf(false) }
    val semanticColors = LocalAFSemanticColors.current
    val haptic = LocalHapticFeedback.current

    if (showClearDialog) {
        PrivacyClearDialog(
            onConfirm = { cookies, storage, cache ->
                onClearPrivacyData(cookies, storage, cache)
                showClearDialog = false
            },
            onDismiss = { showClearDialog = false }
        )
    }

    val totalRulesCount = filterLists.sumOf { it.ruleCount }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBackClick()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SettingsSectionHeader(
                title = stringResource(R.string.settings_section_shields),
                icon = Icons.Default.Shield
            )

            SettingsCardContainer {
                SettingToggleRow(
                    title = stringResource(R.string.setting_content_shields_title),
                    subtitle = stringResource(R.string.setting_content_shields_subtitle),
                    checked = adBlockEnabled,
                    activeColor = semanticColors.shieldGreen,
                    onCheckedChange = onToggleAdBlock
                )

                SettingsDivider()

                SettingToggleRow(
                    title = stringResource(R.string.setting_cosmetic_title),
                    subtitle = stringResource(R.string.setting_cosmetic_subtitle),
                    checked = cosmeticFilterEnabled,
                    activeColor = semanticColors.shieldGreen,
                    onCheckedChange = onToggleCosmeticFilter
                )

                SettingsDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.setting_filter_engine_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = pluralStringResource(
                                R.plurals.setting_filter_engine_subtitle,
                                totalRulesCount,
                                totalRulesCount
                            ),
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!filterUpdateMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = filterUpdateMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = semanticColors.shieldGreen
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    if (isUpdatingFilters) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.2.dp,
                            color = semanticColors.shieldGreen
                        )
                    } else {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateFiltersClick()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semanticColors.shieldGreen,
                                contentColor = if (semanticColors.isDark) Color.Black else Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.defaultMinSize(minWidth = 92.dp, minHeight = 48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_update),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SettingsSectionHeader(
                title = stringResource(R.string.settings_section_privacy),
                icon = Icons.Default.Security
            )

            SettingsCardContainer {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showClearDialog = true
                        }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.setting_clear_data_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.setting_clear_data_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(semanticColors.crimson.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = null,
                            tint = semanticColors.crimson,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SettingsSectionHeader(
                title = stringResource(R.string.settings_section_appearance),
                icon = Icons.Default.Palette
            )

            SettingsCardContainer {
                RadioOptionRow(
                    title = stringResource(R.string.theme_oled_dark),
                    selected = themeMode == AppThemeMode.OLED_DARK,
                    accentColor = semanticColors.crimson,
                    onSelect = { onSelectThemeMode(AppThemeMode.OLED_DARK) }
                )
                RadioOptionRow(
                    title = stringResource(R.string.theme_dark),
                    selected = themeMode == AppThemeMode.DARK,
                    accentColor = semanticColors.crimson,
                    onSelect = { onSelectThemeMode(AppThemeMode.DARK) }
                )
                RadioOptionRow(
                    title = stringResource(R.string.theme_light),
                    selected = themeMode == AppThemeMode.LIGHT,
                    accentColor = semanticColors.crimson,
                    onSelect = { onSelectThemeMode(AppThemeMode.LIGHT) }
                )
                RadioOptionRow(
                    title = stringResource(R.string.theme_system),
                    selected = themeMode == AppThemeMode.SYSTEM,
                    accentColor = semanticColors.crimson,
                    onSelect = { onSelectThemeMode(AppThemeMode.SYSTEM) }
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingsDivider()
                    SettingToggleRow(
                        title = stringResource(R.string.setting_dynamic_color_title),
                        subtitle = stringResource(R.string.setting_dynamic_color_subtitle),
                        checked = dynamicColorEnabled,
                        activeColor = semanticColors.crimson,
                        onCheckedChange = onToggleDynamicColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SettingsSectionHeader(
                title = stringResource(R.string.settings_section_playback),
                icon = Icons.Default.PlayCircle
            )

            SettingsCardContainer {
                SettingToggleRow(
                    title = stringResource(R.string.setting_auto_fullscreen_title),
                    subtitle = stringResource(R.string.setting_auto_fullscreen_subtitle),
                    checked = autoFullscreenLandscape,
                    activeColor = semanticColors.shieldGreen,
                    onCheckedChange = onToggleAutoFullscreen
                )

                SettingsDivider()

                SettingToggleRow(
                    title = stringResource(R.string.setting_extended_fullscreen_title),
                    subtitle = stringResource(R.string.setting_extended_fullscreen_subtitle),
                    checked = fullscreenExtendedMode,
                    activeColor = semanticColors.shieldGreen,
                    onCheckedChange = onToggleFullscreenExtendedMode
                )

                SettingsDivider()

                SettingToggleRow(
                    title = stringResource(R.string.setting_gesture_controls_title),
                    subtitle = stringResource(R.string.setting_gesture_controls_subtitle),
                    checked = gestureControlsEnabled,
                    activeColor = semanticColors.shieldGreen,
                    onCheckedChange = onToggleGestureControls
                )

                SettingsDivider()

                SettingToggleRow(
                    title = stringResource(R.string.setting_sponsorblock_title),
                    subtitle = stringResource(R.string.setting_sponsorblock_subtitle),
                    checked = sponsorBlockEnabled,
                    activeColor = semanticColors.shieldGreen,
                    onCheckedChange = onToggleSponsorBlock
                )

                SettingsDivider()

                SettingToggleRow(
                    title = stringResource(R.string.setting_haptics_title),
                    subtitle = stringResource(R.string.setting_haptics_subtitle),
                    checked = hapticFeedbackEnabled,
                    activeColor = semanticColors.shieldGreen,
                    onCheckedChange = onToggleHapticFeedback
                )

                SettingsDivider()

                SettingToggleRow(
                    title = stringResource(R.string.setting_desktop_mode_title),
                    subtitle = stringResource(R.string.setting_desktop_mode_subtitle),
                    checked = desktopMode,
                    activeColor = semanticColors.shieldGreen,
                    onCheckedChange = onToggleDesktopMode
                )

                SettingsDivider()

                Text(
                    text = stringResource(R.string.setting_default_speed_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PLAYBACK_SPEED_OPTIONS.forEach { spd ->
                        val selected = kotlin.math.abs(defaultPlaybackSpeed - spd) < 0.05f
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDefaultPlaybackSpeed(spd)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                semanticColors.crimson.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                0.8.dp,
                                if (selected) semanticColors.crimson else semanticColors.hairline
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .semantics {
                                    this.role = Role.Tab
                                    this.selected = selected
                                }
                        ) {
                            Text(
                                text = "${spd}x",
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle),
                                color = if (selected) semanticColors.crimson else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                SettingsDivider()

                Text(
                    text = stringResource(R.string.setting_default_quality_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.setting_default_quality_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                VideoQualityPreference.entries.forEach { pref ->
                    RadioOptionRow(
                        title = pref.displayName,
                        selected = videoQuality == pref,
                        accentColor = semanticColors.crimson,
                        onSelect = { onSelectVideoQuality(pref) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SettingsSectionHeader(
                title = stringResource(R.string.settings_section_downloads),
                icon = Icons.Default.Download
            )

            SettingsCardContainer {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.setting_downloads_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (downloadsCount > 0) {
                                pluralStringResource(R.plurals.setting_downloads_subtitle_count, downloadsCount, downloadsCount)
                            } else {
                                stringResource(R.string.setting_downloads_subtitle_empty)
                            },
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenDownloadsClick()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semanticColors.crimson,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 92.dp, minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_view_library),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                SettingsDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.setting_extractor_engine_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = extractorEngineVersion?.let {
                                stringResource(R.string.download_engine_version, it)
                            } ?: stringResource(R.string.download_engine_hint),
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!engineUpdateMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = engineUpdateMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = semanticColors.shieldGreen
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    if (isUpdatingEngine) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.2.dp,
                            color = semanticColors.shieldGreen
                        )
                    } else {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateEngineClick()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semanticColors.shieldGreen,
                                contentColor = if (semanticColors.isDark) Color.Black else Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.defaultMinSize(minWidth = 92.dp, minHeight = 48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_update),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SettingsSectionHeader(
                title = stringResource(R.string.settings_section_about),
                icon = Icons.Default.Info
            )

            SettingsCardContainer {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(0.8.dp, semanticColors.hairline.copy(alpha = 0.6f), RoundedCornerShape(11.dp))
                                .background(Color(0xFF0B0B0F)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_af_logo),
                                contentDescription = stringResource(R.string.app_name),
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.about_built_by, stringResource(R.string.app_author)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.8.dp, semanticColors.hairline)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.about_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SettingsCardContainer(
    content: @Composable () -> Unit
) {
    val semanticColors = LocalAFSemanticColors.current
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, semanticColors.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 10.dp),
        thickness = 0.5.dp,
        color = LocalAFSemanticColors.current.hairline.copy(alpha = 0.55f)
    )
}

@Composable
private fun SettingsSectionHeader(title: String, icon: ImageVector) {
    val semanticColors = LocalAFSemanticColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(start = 2.dp, top = 4.dp, bottom = 10.dp)
            .semantics { heading() }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = semanticColors.crimson,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    activeColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { next ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCheckedChange(next)
                }
            )
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = activeColor,
                uncheckedTrackColor = LocalAFSemanticColors.current.hairline
            )
        )
    }
}

@Composable
private fun RadioOptionRow(
    title: String,
    selected: Boolean,
    accentColor: Color,
    onSelect: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val rowShape = RoundedCornerShape(10.dp)
    val bgColor = if (selected) accentColor.copy(alpha = 0.08f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(rowShape)
            .background(bgColor)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelect()
                }
            )
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface
        )
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = accentColor)
        )
    }
}
