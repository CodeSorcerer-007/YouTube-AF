<div align="center">

<img src="docs/af-youtube-logo.png" alt="A/F YouTube Logo" width="128" />

<h1>A/F YouTube</h1>

<p>
  <strong>Privacy-first Android client for YouTube.</strong><br />
  Four-layer on-device ad filtering, Jetpack Media3 background audio, hardware Picture-in-Picture, and Material 3 OLED &amp; Light interfaces in a 54.04 MB arm64-v8a APK (with per-ABI splits from 47.69 MB).
</p>

<p>
  <a href="https://github.com/CodeSorcerer-007/YouTube-AF/releases/tag/v2.3.1">
    <img src="https://img.shields.io/badge/Release-v2.3.1-D6193B?style=flat-square&logo=android&logoColor=white" alt="Release v2.3.1" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%E2%80%9315_(API_26%E2%80%9335)-141417?style=flat-square" alt="Android 8.0 to 15" />
  <img src="https://img.shields.io/badge/CI/CD-GitHub_Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white" alt="CI/CD GitHub Actions" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-Apache_2.0-2C2C32?style=flat-square" alt="Apache 2.0 License" />
  </a>
</p>

<p>
  <a href="https://github.com/CodeSorcerer-007/YouTube-AF/releases/latest">Download APK</a> &middot;
  <a href="docs/ARCHITECTURE.md">Architecture</a> &middot;
  <a href="CONTRIBUTING.md">Contributing</a> &middot;
  <a href="#build--verification">Build &amp; Tests</a> &middot;
  <a href="docs/ACCESSIBILITY.md">Accessibility</a>
</p>

<br />

<img src="docs/af-youtube-showcase.gif" alt="A/F YouTube Showcase" width="864" />

</div>

---

## Highlights

| Capability | Implementation |
| --- | --- |
| **Four-Layer Shields** | Pre-network `DomainTrie` + `$1p`/`$3p` + `$badfilter` interception (`shouldInterceptRequest` &amp; `ServiceWorkerClientCompat`), early CSS injection, scriptlet XHR/Fetch/JSON response pruning, and DOM `MutationObserver` cleanup. |
| **Background Audio &amp; Media3** | `MediaPlaybackService` (`MediaSessionService` + `SimpleBasePlayer`) with cached thumbnail artwork, scrubbable shade seekbar, `-10s` / `+10s` actions, AudioFocus ducking, `ACTION_AUDIO_BECOMING_NOISY` pause, and screen-off `PARTIAL_WAKE_LOCK`. |
| **Hardware Picture-in-Picture** | `PipController` class (extracted from `MainActivity`) manages `sourceRectHint`, Android 12+ seamless resize, `RemoteAction` transport buttons, and de-bounced `setPictureInPictureParams` updates. |
| **Native OS Entry Points** | Quick Settings tile (`AFQuickTileService`), Launcher App Shortcuts (`Search`, `Resume` with timestamp recovery, `Shields`), Predictive Back (`enableOnBackInvokedCallback`), Adaptive + Monochrome icon, and sanitized `youtu.be` / `youtube.com` / `vnd.youtube://` links. |
| **Dual-Slot Miniplayer** | Axis-locked swipe-down minimize-to-bar (`InAppMiniplayerBar`), shared fullscreen left-brightness / right-volume edge gestures (`FullscreenEdgeGestureHelper` + `NativePlayerGestureOverlay`), and portrait-to-landscape orientation recovery. |
| **Material 3 Craft** | `OLED Black` (`#000000`), `Dark`, `Light`, and `System Default` modes with opt-in Dynamic Color, WCAG AA contrast tokens across light and dark polarities, tabular metrics, and verified Compose accessibility roles. |
| **Multi-Quality Offline Downloads** | `DownloadSheet` (bottom sheet) with per-video format picker: MP4 at all available quality tiers (4K→360p) + MP3 at 128/192/320 kbps, powered by yt-dlp via `yt-dlp-android`, WorkManager resilience, and `MediaStore` export to Gallery/Music. |

---

## Android OS Integration

1. **System Notification Shade &amp; Lock Screen**: Live media metadata, high-resolution video artwork cached via `MediaArtworkCache`, Android audio output selector, and `-10s` / `Play-Pause` / `+10s` controls managed through Jetpack Media3.
2. **Picture-in-Picture**: Enters hardware PiP smoothly on Home swipe when active video playback is running, using live WebView player bounds (`sourceRectHint`) and bound broadcast actions.
3. **Quick Settings Tile &amp; Shortcuts**: `AFQuickTileService` reflects live playback and active block counters directly inside the Android Quick Settings shade; long-pressing the launcher icon exposes `Search`, `Resume`, and `Shields`.
4. **Speed, Sleep Timer &amp; Aspect Controls**: Native modal sheet (`PlaybackOptionsSheet`) adjusts playback rate (`0.5x`–`2.5x`), sleep timers (`15m`, `30m`, `45m`, `60m`, `End of video`), aspect fit, and manual PiP trigger.

---

## Architecture

For a comprehensive technical overview of the app's architecture, design decisions, and implementation patterns, see the [**Architecture Documentation**](docs/ARCHITECTURE.md).

### Quick Overview

```text
app/src/main/java/com/af/youtube/
├── AFYouTubeApp.kt                  # Application startup & weekly WorkManager filter sync
├── MainActivity.kt                  # Splash screen, MediaController bridge, PiP & Predictive Back
├── di/AppContainer.kt               # Application-scoped dependency container
├── data/UserPreferencesRepository.kt# DataStore preferences & last-playback resume state
├── adblock/
│   ├── engine/                      # AdBlockEngine, DomainTrie, UrlPatternMatcher, CosmeticFilterManager
│   ├── filter/                      # FilterListParser, FilterListManager (ETag/304), FilterSyncWorker
│   ├── model/                       # AdBlockRule, DomainMatcher, BlockedRequest, ResourceType, RuleType
│   └── stats/                       # AdBlockStatsRepository (deduplicated counts & time-saved estimates)
├── playback/PlaybackManager.kt      # PlaybackCommand, PlaybackSessionManager & sleep timer state
├── service/                         # MediaPlaybackService (Media3), AFQuickTileService, MediaArtworkCache
├── webview/                         # YouTubeWebView, YouTubeWebViewClient, YouTubeWebChromeClient, YouTubeUrlSanitizer, FullscreenEdgeGestureHelper
├── pip/
│   └── PipController.kt             # Encapsulates all PiP lifecycle, params, and RemoteAction buttons
├── download/
│   ├── DownloadModels.kt            # Data models: DownloadTaskState, DownloadMediaType, VideoQualityPreset, AudioQualityPreset, StreamProbeResult
│   ├── MediaDownloadEngine.kt       # yt-dlp wrapper (format probing, download, AAC merge via FFmpeg)
│   ├── MediaDownloadWorker.kt       # WorkManager worker with progress updates and NonCancellable cleanup
│   ├── MediaDownloadManager.kt      # Serialized Room coordinator, legacy JSON migration, and WorkManager tracking
│   ├── MediaStoreExporter.kt        # Saves finished files to Gallery/Music via MediaStore API
│   └── db/                          # Room persistence (DownloadDatabase, DownloadEntity, DownloadDao)
└── ui/
│   ├── theme/                       # Color.kt, Type.kt, Theme.kt (LocalAFSemanticColors)
│   ├── viewmodel/MainViewModel.kt   # Unified UI state, dual-slot miniplayer & shield sheet state
│   ├── screens/                     # MainScreen.kt, SettingsScreen.kt
│   └── components/                  # LuxuryTopBar, SubtleShieldPill, ShieldDetailsSheet, InAppMiniplayerBar, PlaybackOptionsSheet, DownloadSheet, FullscreenVideoOverlay, WebViewSlotHost
```

### Filter Engine Pipeline

- **Network Stage (`AdBlockEngine`)**: Evaluates WebView resource requests and Service Worker fetches before network dispatch using a reversed-domain `DomainTrie`, token-bucket rule indexing, boundary-safe `DomainMatcher`, exception rules (`@@`), `$badfilter` overrides, and `$removeparam` tracking query sanitization (`?si=`, `?pp=`).
- **Bundled + Optional Sync (`FilterListManager`)**: Ships offline with `easylist_youtube.txt` (`108` active rules), `easyprivacy_trackers.txt` (`13` active rules), and `youtube_shields_scriptlet.js` (`121` bundled network rules total), plus optional unmetered conditional `ETag` / `If-Modified-Since` updates via `FilterSyncWorker`.
- **Cosmetic &amp; SponsorBlock Stage (`YouTubeWebView` + Scriptlet)**: Injects cosmetic CSS on `onPageStarted`, scrubs ad keys from player JSON/XHR/Fetch responses, fast-forwards ad breaks, cleans dynamic DOM promos via `MutationObserver`, and skips SponsorBlock segments when enabled.

### Technical Scope &amp; Limitations

- **Server-Stitched Video Segments (SSAI / SABR)**: Client-side pre-network interception blocks external ad networks, telemetry endpoints, and client-requested ad payloads. Media segments streamed inline from `*.googlevideo.com` under server-side ad insertion are preserved at the network layer so playback remains resilient without breaking Google Sign-In.
- **Session Privacy**: Cookies and WebStorage stay scoped inside the local Android WebView profile (`usesCleartextTraffic="false"`, `allowBackup="false"`), with one-tap wiping under **Settings &rarr; Clear Browsing Data**.
- **Network Resilience**: Offline-first ad blocking with bundled filter lists; optional unmetered updates. See [**Network Resilience Documentation**](docs/NETWORK_RESILIENCE.md) for details.

---

## Build &amp; Verification

### Dependencies & Toolchain

**Pinned Toolchain & Libraries** (`v2.3.1`):
- **Kotlin**: 2.0.21
- **Gradle**: 9.7.1
- **Android Gradle Plugin**: 8.7.2
- **Compose BOM**: 2024.11.00
- **AndroidX Core**: 1.15.0
- **Lifecycle**: 2.8.7
- **Media3**: 1.5.1
- **WorkManager**: 2.10.0
- **Room**: 2.6.1
- **Coroutines**: 1.9.0

All dependencies are pinned to explicit versions in `app/build.gradle.kts` (`compileSdk 35`, `targetSdk 35`, `minSdk 26`).

### ProGuard Configuration

Release builds use R8 with [documented ProGuard rules](app/proguard-rules.pro) that:
- Strip verbose logs (`Log.v`, `Log.d`, `Log.i`)
- Preserve WebView JavaScript interfaces
- Keep yt-dlp + FFmpeg native bindings
- Maintain reflection-critical classes (Jackson, Commons Compress)
- Avoid overly broad `-keep` wildcards

### Signed APK Verification (`v2.3.1`)

- **Application ID**: `com.af.youtube` (`versionCode` `8`, `minSdk` `26`, `targetSdk` `35`)
- **Assets**: Per-ABI splits (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`, `universal`); includes yt-dlp + FFmpeg, R8 minification & resource shrinking
- **Signatures**: SHA-256 checksums published in [`release/SHA256SUMS.txt`](release/SHA256SUMS.txt) and release notes (`sha256sum`)

### Local Signing Setup

Release signing credentials are loaded from gitignored `local.properties` or environment variables (no keystore binary is committed to the repository):

```properties
# local.properties (gitignored)
af.release.storeFile=C:\\path\\to\\afyoutube-release.keystore
af.release.storePassword=...
af.release.keyAlias=...
af.release.keyPassword=...
```

Equivalent environment variables: `AF_RELEASE_STORE_FILE`, `AF_RELEASE_STORE_PASSWORD`, `AF_RELEASE_KEY_ALIAS`, `AF_RELEASE_KEY_PASSWORD`.

### Gradle Checks

```powershell
# Run all JVM unit tests (AdBlockEngine, DomainTrie, FilterListParser, PlaybackManager, MainViewModel)
.\gradlew.bat testDebugUnitTest

# Run Android Lint & assemble Debug + Release APKs
.\gradlew.bat lintDebug assembleDebug assembleRelease

# Run instrumented Compose UI, DB, Media3, and AdBlock tests on a connected Android device
.\gradlew.bat connectedDebugAndroidTest
```

Latest verified suite results (`v2.3.1`):
- **Unit Tests (`testDebugUnitTest`)**: `46` passed, `0` failed, `0` skipped across `11` test classes
- **Android Lint (`lintDebug` &amp; `lintVitalRelease`)**: `0` errors (`lintDebug` reports 29 non-fatal warnings: dependency updates, unused resources, and icon notices)
- **Instrumented Tests (`connectedDebugAndroidTest`)**: `29` passed, `0` failed, `0` skipped on Pixel 3a XL (Android 12 / API 32) across `AdBlockIntegrationTest`, `DownloadDatabaseTest`, `MediaServiceIntegrationTest`, `UiAndAccessibilityTest`, and `ServiceWorkerInterceptionTest`
- **Total Verified Suite**: `75` tests (`46` unit + `29` instrumented) with `100%` pass rate

### Accessibility Compliance

**WCAG 2.1 Level AA** validation with comprehensive assistive technology testing:
- ✅ TalkBack full navigation support with semantic labels
- ✅ Switch Access and Voice Access compatibility
- ✅ Color contrast ratios: 4.5:1+ (normal text), 3:1+ (UI components)
- ✅ Minimum touch targets: 48dp × 48dp
- ✅ Font scaling support: 100%-200%
- ✅ Keyboard/D-pad navigation with logical focus order

**Note**: While we've implemented extensive accessibility features and automated checks, full WCAG validation requires manual testing with assistive technologies and expert accessibility review. See [**Accessibility Documentation**](docs/ACCESSIBILITY.md) for comprehensive testing procedures.

### CI/CD Pipeline

Automated workflows for continuous integration and deployment:
- **PR Validation** (`.github/workflows/pr_checks.yml`): Lint, unit tests, instrumented tests on API 26/30/34
- **Release Builds** (`.github/workflows/release.yml`): Signed APKs with SHA-256 checksums on version tags
- **Security Scanning** (`.github/workflows/security.yml`): CodeQL, dependency audit, ProGuard validation

See [**CI/CD Pipeline Documentation**](docs/CI_CD.md) for workflow details and GitHub secrets configuration.

---

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
