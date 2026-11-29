package com.af.youtube

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelectable
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.BlockedRequest
import com.af.youtube.adblock.model.ResourceType
import com.af.youtube.data.AppThemeMode
import com.af.youtube.data.VideoQualityPreference
import com.af.youtube.download.AudioQualityPreset
import com.af.youtube.download.DownloadJobStatus
import com.af.youtube.download.DownloadMediaType
import com.af.youtube.download.DownloadTaskState
import com.af.youtube.download.StreamProbeResult
import com.af.youtube.download.StreamProbeUiState
import com.af.youtube.download.VideoQualityOption
import com.af.youtube.playback.SleepTimerOption
import com.af.youtube.ui.components.ConnectionErrorOverlay
import com.af.youtube.ui.components.DownloadSheet
import com.af.youtube.ui.components.InAppMiniplayerBar
import com.af.youtube.ui.components.InAppMiniplayerThumbnailOverlay
import com.af.youtube.ui.components.PlaybackOptionsSheet
import com.af.youtube.ui.components.PrivacyClearDialog
import com.af.youtube.ui.components.ShieldDetailsSheet
import com.af.youtube.ui.screens.SettingsScreen
import com.af.youtube.ui.theme.AFYouTubeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiAndAccessibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsScreen_exposesMergedToggleAndRadioSemanticsAcrossThemes() {
        var adBlockState = true
        var selectedTheme = AppThemeMode.OLED_DARK

        composeRule.setContent {
            var adBlock by remember { mutableStateOf(true) }
            var cosmetic by remember { mutableStateOf(true) }
            var theme by remember { mutableStateOf(AppThemeMode.OLED_DARK) }
            var dynamicColor by remember { mutableStateOf(false) }

            AFYouTubeTheme(themeMode = theme, dynamicColorEnabled = dynamicColor) {
                SettingsScreen(
                    adBlockEnabled = adBlock,
                    onToggleAdBlock = {
                        adBlock = it
                        adBlockState = it
                    },
                    cosmeticFilterEnabled = cosmetic,
                    onToggleCosmeticFilter = { cosmetic = it },
                    themeMode = theme,
                    onSelectThemeMode = {
                        theme = it
                        selectedTheme = it
                    },
                    dynamicColorEnabled = dynamicColor,
                    onToggleDynamicColor = { dynamicColor = it },
                    videoQuality = VideoQualityPreference.HIGHRES,
                    onSelectVideoQuality = {},
                    defaultPlaybackSpeed = 1.0f,
                    onSelectDefaultPlaybackSpeed = {},
                    autoFullscreenLandscape = true,
                    onToggleAutoFullscreen = {},
                    desktopMode = false,
                    onToggleDesktopMode = {},
                    fullscreenExtendedMode = false,
                    onToggleFullscreenExtendedMode = {},
                    gestureControlsEnabled = true,
                    onToggleGestureControls = {},
                    sponsorBlockEnabled = true,
                    onToggleSponsorBlock = {},
                    hapticFeedbackEnabled = true,
                    onToggleHapticFeedback = {},
                    filterLists = listOf(
                        FilterListStatus("A/F YouTube Core Filters", 850, 0L, isBundled = true)
                    ),
                    isUpdatingFilters = false,
                    onUpdateFiltersClick = {},
                    onClearPrivacyData = { _, _, _ -> },
                    onBackClick = {}
                )
            }
        }

        val expectedSwitches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 9 else 8
        composeRule.onAllNodes(isToggleable()).assertCountEquals(expectedSwitches)
        // 4 theme modes + 4 video quality presets + 8 playback speed chips
        composeRule.onAllNodes(isSelectable()).assertCountEquals(16)
        composeRule.onNodeWithText("1.0x").performScrollTo().assertIsSelectable().assertIsSelected()
        composeRule.onNodeWithText("1.5x").performScrollTo().assertIsSelectable().assertIsNotSelected()

        val shieldRow = composeRule.onNodeWithText("Content Shields")
        shieldRow.performScrollTo().assertIsDisplayed().assertIsToggleable().assertIsOn()
        shieldRow.performClick()
        composeRule.waitForIdle()
        assertEquals(false, adBlockState)
        shieldRow.assertIsOff()

        val oledOption = composeRule.onNodeWithText("OLED Black")
        oledOption.performScrollTo().assertIsSelectable().assertIsSelected()

        val lightOption = composeRule.onNodeWithText("Light")
        lightOption.performScrollTo().assertIsSelectable().assertIsNotSelected()
        lightOption.performClick()
        composeRule.waitForIdle()
        assertEquals(AppThemeMode.LIGHT, selectedTheme)
        lightOption.assertIsSelected()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun shieldDetailsSheet_rendersTimeSavedGroupedLogsAndToggle() {
        var shieldEnabled = true
        var refreshTapped = false

        composeRule.setContent {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            AFYouTubeTheme(themeMode = AppThemeMode.OLED_DARK) {
                ShieldDetailsSheet(
                    sheetState = sheetState,
                    isShieldEnabled = true,
                    onToggleShield = { shieldEnabled = it },
                    adsBlockedCount = 14L,
                    trackersBlockedCount = 6L,
                    requestsEvaluatedCount = 240L,
                    sponsorsSkippedCount = 3L,
                    sponsorSecondsSaved = 125L,
                    recentBlockedRequests = listOf(
                        BlockedRequest(
                            id = 1L,
                            url = "https://doubleclick.net/ad.js",
                            domain = "doubleclick.net",
                            resourceType = ResourceType.SCRIPT,
                            matchedRule = "||doubleclick.net^",
                            category = BlockCategory.ADVERTISEMENT,
                            hitCount = 3
                        )
                    ),
                    filterLists = listOf(
                        FilterListStatus("A/F YouTube Core Filters", 900, 0L, isBundled = true)
                    ),
                    isUpdatingFilters = false,
                    onUpdateFiltersClick = {},
                    onRefreshPageClick = { refreshTapped = true },
                    onShareClick = {},
                    onOpenSettingsClick = {},
                    onDismissRequest = {}
                )
            }
        }

        composeRule.onNodeWithText("Shields Active").assertIsDisplayed().assertIsToggleable().assertIsOn()
        composeRule.onNodeWithText("Time Saved (2m 5s)").assertIsDisplayed()
        composeRule.onNodeWithText("doubleclick.net").assertIsDisplayed()
        composeRule.onNodeWithText("Ad · ×3").assertIsDisplayed()
        composeRule.onNodeWithText("900 rules").assertIsDisplayed()

        composeRule.onNodeWithText("Refresh").performClick()
        composeRule.waitForIdle()
        assertTrue(refreshTapped)
        assertTrue(shieldEnabled)
    }

    @Test
    fun inAppMiniplayerBar_supportsExpandAndPlayPauseSemantics() {
        var expanded = false
        var toggledPlay = false

        composeRule.setContent {
            val offsetX = remember { Animatable(0f) }
            val offsetY = remember { Animatable(0f) }
            val scope = rememberCoroutineScope()

            AFYouTubeTheme(themeMode = AppThemeMode.LIGHT) {
                InAppMiniplayerBar(
                    dragKey = "slot0",
                    offsetX = offsetX,
                    offsetY = offsetY,
                    scope = scope,
                    title = "Deep Focus Session",
                    author = "Sound Lab",
                    isPlaying = true,
                    positionMs = 30_000L,
                    durationMs = 120_000L,
                    bottomDockPadding = 56.dp,
                    onCutoutPositioned = {},
                    onExpand = { expanded = true },
                    onTogglePlayPause = { toggledPlay = true },
                    onDismiss = {}
                )
                InAppMiniplayerThumbnailOverlay(
                    dragKey = "slot0",
                    offsetX = offsetX,
                    offsetY = offsetY,
                    scope = scope,
                    title = "Deep Focus Session",
                    bottomCutoutPadding = 58.dp,
                    onExpand = { expanded = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Deep Focus Session").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("Expand miniplayer for Deep Focus Session").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pause miniplayer").performClick()
        composeRule.waitForIdle()
        assertTrue(expanded)
        assertTrue(toggledPlay)
    }

    @Test
    fun connectionErrorOverlay_triggersRetryCallback() {
        var retried = false

        composeRule.setContent {
            AFYouTubeTheme(themeMode = AppThemeMode.DARK) {
                ConnectionErrorOverlay(
                    errorDescription = "ERR_NAME_NOT_RESOLVED",
                    onRetryClick = { retried = true },
                    onOpenSettingsClick = {}
                )
            }
        }

        composeRule.onNodeWithText("Unable to reach YouTube").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        composeRule.waitForIdle()
        assertTrue(retried)
    }

    @Test
    fun privacyClearDialog_togglesCookiesCheckboxAndConfirmsSelection() {
        var confirmedArgs: Triple<Boolean, Boolean, Boolean>? = null

        composeRule.setContent {
            AFYouTubeTheme(themeMode = AppThemeMode.OLED_DARK) {
                PrivacyClearDialog(
                    onConfirm = { cookies, storage, cache ->
                        confirmedArgs = Triple(cookies, storage, cache)
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Cookies & Account Session").assertIsToggleable().assertIsOff().performClick()
        composeRule.onNodeWithText("Clear Selected").performClick()
        composeRule.waitForIdle()
        assertEquals(Triple(true, true, true), confirmedArgs)
    }

    @Test
    fun downloadSheet_switchesBetweenVideoQualitiesAndAudioMp3Presets() {
        var chosenVideo: Pair<Int, String>? = null
        var chosenAudio: AudioQualityPreset? = null

        val sampleProbe = StreamProbeUiState.Ready(
            StreamProbeResult(
                videoUrl = "https://m.youtube.com/watch?v=aqz-KE-bpKQ",
                videoId = "aqz-KE-bpKQ",
                title = "Big Buck Bunny 4K",
                author = "Blender Foundation",
                durationSeconds = 634,
                thumbnailUrl = null,
                videoOptions = listOf(
                    VideoQualityOption(2160, 60, "MP4", 240_000_000L),
                    VideoQualityOption(1080, 60, "MP4 · H.264", 68_000_000L),
                    VideoQualityOption(720, 30, "MP4 · H.264", 35_000_000L)
                ),
                engineVersion = "2026.01"
            )
        )
        val sampleTasks = listOf(
            DownloadTaskState(
                id = "dl_1",
                videoUrl = "https://m.youtube.com/watch?v=aqz-KE-bpKQ",
                title = "Big Buck Bunny 4K",
                author = "Blender",
                mediaType = DownloadMediaType.VIDEO_MP4,
                qualityLabel = "1080p",
                status = DownloadJobStatus.COMPLETED,
                progressPercent = 100,
                fileName = "Big Buck Bunny (1080p).mp4",
                displayLocation = "Gallery · Movies/AF YouTube",
                fileSizeBytes = 68_000_000L
            )
        )

        composeRule.setContent {
            AFYouTubeTheme(themeMode = AppThemeMode.OLED_DARK) {
                DownloadSheet(
                    canPickMediaFromCurrentPage = true,
                    targetTitle = "Big Buck Bunny 4K",
                    targetAuthor = "Blender Foundation",
                    probeState = sampleProbe,
                    tasks = sampleTasks,
                    engineVersion = "2026.01",
                    isUpdatingEngine = false,
                    engineUpdateMessage = null,
                    onRetryProbe = {},
                    onSelectVideoQuality = { h, label -> chosenVideo = h to label },
                    onSelectAudioPreset = { preset -> chosenAudio = preset },
                    onCancelTask = {},
                    onRetryTask = {},
                    onOpenTask = {},
                    onDeleteTask = {},
                    onClearCompleted = {},
                    onUpdateEngine = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("2160p · 4K").assertIsDisplayed()
        composeRule.onNodeWithText("1080p · Full HD").assertIsDisplayed()

        composeRule.onNodeWithText("Audio · MP3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("320 kbps · Studio MP3").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AudioQualityPreset.STUDIO_320, chosenAudio)

        composeRule.onNodeWithText("Library (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Choose Format").performClick()
        composeRule.onNodeWithText("Video · MP4").performClick()
        composeRule.onNodeWithText("1080p · Full HD").performClick()
        composeRule.waitForIdle()
        assertEquals(1080 to "1080p", chosenVideo)
    }

    @Test
    fun playbackOptionsSheet_exposesSelectableSemanticsForSpeedAndSleepTimer() {
        var selectedSpeed = 1.0f
        var selectedSleep = SleepTimerOption.OFF

        composeRule.setContent {
            var speed by remember { mutableStateOf(1.0f) }
            var sleep by remember { mutableStateOf(SleepTimerOption.OFF) }
            AFYouTubeTheme(themeMode = AppThemeMode.OLED_DARK) {
                PlaybackOptionsSheet(
                    currentSpeed = speed,
                    currentSleepOption = sleep,
                    isFullscreenExtended = false,
                    onSelectSpeed = {
                        speed = it
                        selectedSpeed = it
                    },
                    onSelectSleepTimer = {
                        sleep = it
                        selectedSleep = it
                    },
                    onToggleExtendedMode = {},
                    onEnterPip = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("1.0x").assertIsSelectable().assertIsSelected()
        composeRule.onNodeWithText("1.5x").assertIsSelectable().assertIsNotSelected().performClick()
        composeRule.onNodeWithText("Off").assertIsSelectable().assertIsSelected()
        composeRule.onNodeWithText("30 min").assertIsSelectable().assertIsNotSelected().performClick()
        composeRule.waitForIdle()

        assertEquals(1.5f, selectedSpeed)
        assertEquals(SleepTimerOption.MINUTES_30, selectedSleep)
        composeRule.onNodeWithText("1.5x").assertIsSelected()
        composeRule.onNodeWithText("30 min").assertIsSelected()
    }
}
