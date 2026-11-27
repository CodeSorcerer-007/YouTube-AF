package com.af.youtube.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.data.AppThemeMode
import com.af.youtube.data.VideoQualityPreference
import com.af.youtube.ui.components.PrivacyClearDialog
import com.af.youtube.ui.theme.AccentCrimson
import com.af.youtube.ui.theme.AccentCrimsonDark
import com.af.youtube.ui.theme.ShieldEmerald
import com.af.youtube.ui.theme.ShieldEmeraldDeep

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    adBlockEnabled: Boolean,
    onToggleAdBlock: (Boolean) -> Unit,
    cosmeticFilterEnabled: Boolean,
    onToggleCosmeticFilter: (Boolean) -> Unit,
    themeMode: AppThemeMode,
    isDarkAppearance: Boolean = true,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    videoQuality: VideoQualityPreference = VideoQualityPreference.HIGHRES,
    onSelectVideoQuality: (VideoQualityPreference) -> Unit = {},
    autoFullscreenLandscape: Boolean,
    onToggleAutoFullscreen: (Boolean) -> Unit,
    desktopMode: Boolean,
    onToggleDesktopMode: (Boolean) -> Unit,
    fullscreenExtendedMode: Boolean = false,
    onToggleFullscreenExtendedMode: (Boolean) -> Unit = {},
    sponsorBlockEnabled: Boolean = true,
    onToggleSponsorBlock: (Boolean) -> Unit = {},
    hapticFeedbackEnabled: Boolean = true,
    onToggleHapticFeedback: (Boolean) -> Unit = {},
    filterLists: List<FilterListStatus>,
    isUpdatingFilters: Boolean,
    onUpdateFiltersClick: () -> Unit,
    onClearPrivacyData: (clearCookies: Boolean, clearStorage: Boolean, clearCache: Boolean) -> Unit,
    onBackClick: () -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = true) {
        onBackClick()
    }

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
    val emeraldAccent = if (isDarkAppearance) ShieldEmerald else ShieldEmeraldDeep

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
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
                .navigationBarsPadding()
        ) {
            // Premium App Identity Hero Header
            SettingsHeroCard(
                adBlockEnabled = adBlockEnabled,
                totalRulesCount = totalRulesCount,
                isDarkAppearance = isDarkAppearance,
                emeraldAccent = emeraldAccent
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 1. AD BLOCKING SECTION
            SettingsSectionHeader(title = "Ad Blocking & Shields", icon = Icons.Default.Shield)

            SettingsCardContainer(isDarkAppearance = isDarkAppearance) {
                SettingToggleRow(
                    title = "Enable Content Shields",
                    subtitle = "Block ad servers, video interruptions, and banners",
                    checked = adBlockEnabled,
                    emeraldAccent = emeraldAccent,
                    onCheckedChange = onToggleAdBlock
                )

                SettingsDivider()

                SettingToggleRow(
                    title = "Cosmetic Element Hiding",
                    subtitle = "Collapse ad placeholders, search promotions, and dialogs",
                    checked = cosmeticFilterEnabled,
                    emeraldAccent = emeraldAccent,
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
                            text = "Filter Lists Engine",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$totalRulesCount active rules loaded locally",
                            style = TextStyle(
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    if (isUpdatingFilters) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.2.dp,
                            color = emeraldAccent
                        )
                    } else {
                        Button(
                            onClick = onUpdateFiltersClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = emeraldAccent,
                                contentColor = if (isDarkAppearance) Color.Black else Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Update",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 2. PRIVACY SECTION
            SettingsSectionHeader(title = "Privacy & Storage", icon = Icons.Default.Security)

            SettingsCardContainer(isDarkAppearance = isDarkAppearance) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showClearDialog = true }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Clear Browsing Data",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Erase cache, local site storage, and account cookies",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AccentCrimson.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = "Clear Browsing Data",
                            tint = AccentCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 3. APPEARANCE SECTION
            SettingsSectionHeader(title = "Appearance & Theme", icon = Icons.Default.Palette)

            SettingsCardContainer(isDarkAppearance = isDarkAppearance) {
                ThemeOptionRow(
                    title = "OLED Dark (True Black)",
                    selected = themeMode == AppThemeMode.OLED_DARK,
                    onSelect = { onSelectThemeMode(AppThemeMode.OLED_DARK) }
                )
                ThemeOptionRow(
                    title = "Dark Theme",
                    selected = themeMode == AppThemeMode.DARK,
                    onSelect = { onSelectThemeMode(AppThemeMode.DARK) }
                )
                ThemeOptionRow(
                    title = "Light Theme",
                    selected = themeMode == AppThemeMode.LIGHT,
                    onSelect = { onSelectThemeMode(AppThemeMode.LIGHT) }
                )
                ThemeOptionRow(
                    title = "Follow System",
                    selected = themeMode == AppThemeMode.SYSTEM,
                    onSelect = { onSelectThemeMode(AppThemeMode.SYSTEM) }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 4. PLAYBACK SECTION
            SettingsSectionHeader(title = "Playback & Experience", icon = Icons.Default.PlayCircle)

            SettingsCardContainer(isDarkAppearance = isDarkAppearance) {
                SettingToggleRow(
                    title = "Auto Fullscreen in Landscape",
                    subtitle = "Rotate device to expand player edge-to-edge automatically",
                    checked = autoFullscreenLandscape,
                    emeraldAccent = emeraldAccent,
                    onCheckedChange = onToggleAutoFullscreen
                )

                SettingsDivider()

                SettingToggleRow(
                    title = "Extended Fullscreen (Zoom to Fill)",
                    subtitle = "Fill ultra-wide displays edge-to-edge without black bars",
                    checked = fullscreenExtendedMode,
                    emeraldAccent = emeraldAccent,
                    onCheckedChange = onToggleFullscreenExtendedMode
                )

                SettingsDivider()

                SettingToggleRow(
                    title = "SponsorBlock (Auto-Skip Sponsors)",
                    subtitle = "Automatically skip creator sponsorships, promos, and intros",
                    checked = sponsorBlockEnabled,
                    emeraldAccent = emeraldAccent,
                    onCheckedChange = onToggleSponsorBlock
                )

                SettingsDivider()

                SettingToggleRow(
                    title = "Haptic Feedback & Gestures",
                    subtitle = "Tactile response on pinch-to-zoom and aspect ratio switches",
                    checked = hapticFeedbackEnabled,
                    emeraldAccent = emeraldAccent,
                    onCheckedChange = onToggleHapticFeedback
                )

                SettingsDivider()

                SettingToggleRow(
                    title = "Desktop Mode",
                    subtitle = "Request desktop YouTube interface instead of mobile",
                    checked = desktopMode,
                    emeraldAccent = emeraldAccent,
                    onCheckedChange = onToggleDesktopMode
                )

                SettingsDivider()

                Text(
                    text = "Preferred Video Quality",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Target stream quality for new video loads",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                VideoQualityPreference.values().forEach { pref ->
                    ThemeOptionRow(
                        title = pref.displayName,
                        selected = videoQuality == pref,
                        onSelect = { onSelectVideoQuality(pref) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 5. ABOUT & HONEST LIMITATIONS DISCLOSURE
            SettingsSectionHeader(title = "About & Transparency", icon = Icons.Default.Info)

            SettingsCardContainer(isDarkAppearance = isDarkAppearance) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "A/F YouTube",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Made by Viswanathan Ashok",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    ) {
                        Text(
                            text = "v1.0.0",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = emeraldAccent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, emeraldAccent.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "On-Device Privacy Guarantee",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = emeraldAccent
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "A/F YouTube is fully on-device. It never collects or transmits watch history, search queries, or credentials. All filtering runs locally inside your WebView sandbox.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AccentCrimson.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, AccentCrimson.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Technical Transparency",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AccentCrimson
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "YouTube continually adapts stream delivery. A/F YouTube blocks ad servers, trackers, and promotional overlays while fast-forwarding residual client ads without touching DRM.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SettingsHeroCard(
    adBlockEnabled: Boolean,
    totalRulesCount: Int,
    isDarkAppearance: Boolean,
    emeraldAccent: Color
) {
    val cardShape = RoundedCornerShape(20.dp)
    val outerBg = if (isDarkAppearance) Color(0xFF121622) else Color.White
    val borderColor = if (adBlockEnabled) {
        emeraldAccent.copy(alpha = 0.34f)
    } else {
        MaterialTheme.colorScheme.outline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(outerBg)
            .border(1.dp, borderColor, cardShape)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(AccentCrimson, AccentCrimsonDark))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "AF",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "A/F YouTube",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (adBlockEnabled) "$totalRulesCount active shield rules" else "Shield engine paused",
                    style = TextStyle(
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = if (adBlockEnabled) emeraldAccent.copy(alpha = 0.14f) else AccentCrimson.copy(alpha = 0.12f),
            border = BorderStroke(
                1.dp,
                if (adBlockEnabled) emeraldAccent.copy(alpha = 0.35f) else AccentCrimson.copy(alpha = 0.3f)
            )
        ) {
            Text(
                text = if (adBlockEnabled) "PROTECTED" else "PAUSED",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.7.sp,
                color = if (adBlockEnabled) emeraldAccent else AccentCrimson,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun SettingsCardContainer(
    isDarkAppearance: Boolean,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val borderAlpha = if (isDarkAppearance) 0.55f else 0.85f
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = borderAlpha)),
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
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    )
}

@Composable
private fun SettingsSectionHeader(title: String, icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 2.dp, top = 4.dp, bottom = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(AccentCrimson.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AccentCrimson,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title.uppercase(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    emeraldAccent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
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
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = emeraldAccent,
                uncheckedTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            )
        )
    }
}

@Composable
private fun ThemeOptionRow(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val rowShape = RoundedCornerShape(10.dp)
    val bgColor = if (selected) {
        AccentCrimson.copy(alpha = 0.08f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(bgColor)
            .clickable(onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) AccentCrimson else MaterialTheme.colorScheme.onSurface
        )
        RadioButton(
            selected = selected,
            onClick = onSelect,
            colors = RadioButtonDefaults.colors(selectedColor = AccentCrimson)
        )
    }
}
