# Accessibility Guide

## Implemented Accessibility Support

- **Semantic Labels & Roles**:
  - Top bar actions (`LuxuryTopBar`), shield pill (`SubtleShieldPill`), sheets (`ShieldDetailsSheet`, `PlaybackOptionsSheet`, `DownloadSheet`), miniplayer (`InAppMiniplayerBar`), and settings rows (`SettingsScreen`) expose localized `contentDescription` strings, `Role.Button` / `Role.Switch` / `Role.RadioButton` / `Role.Tab` / `Role.Checkbox` roles, and `heading()` semantics on section titles.
  - Adjacent duplicate labels on the miniplayer thumbnail overlay are suppressed via `clearAndSetSemantics {}` so TalkBack focuses cleanly on the merged title/expand button.
- **Live Regions**:
  - `ConnectionErrorOverlay` error details, `NativePlayerGestureOverlay` brightness/volume HUD percentages, and `ShieldDetailsSheet` stat counters announce updates via `LiveRegionMode.Polite`.
- **Contrast & Typography**:
  - `Color.kt` defines distinct light-polarity and dark-polarity semantic tokens (`AccentCrimsonAccessibleLight`, `ShieldEmeraldAccessibleLight`, `TrackerInfoLight`, `SponsorAmberLight`, `TextPrimary*`, `TextSecondary*`) targeting WCAG 2.1 AA contrast across OLED Black, Dark, Light, and System themes.
  - `TabularNumericStyle` (`fontFeatureSettings = "tnum"`) stabilizes numeric badges and timers.
- **Touch Targets & Haptics**:
  - Standard icon buttons and list rows enforce `48.dp` minimum height/size; compact Material 3 `Surface(onClick = ...)` pills inherit `LocalMinimumInteractiveComponentSize` touch expansion.
  - Haptic feedback can be disabled globally in **Settings -> Haptic Feedback**, which swaps `LocalHapticFeedback` to a no-op implementation in `AFYouTubeTheme`.

## Verification

- Automated Compose semantics and UI interaction checks live in `app/src/androidTest/java/com/af/youtube/UiAndAccessibilityTest.kt` and run via `./gradlew connectedDebugAndroidTest`.
- Manual verification with TalkBack, Switch Access, and 100%-200% system font scaling is recommended on physical Android hardware before major UI changes.
