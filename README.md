<div align="center">

<h1>A/F YouTube</h1>

<p>
  <strong>Privacy-first Android client for YouTube.</strong><br />
  Four-layer on-device ad filtering, Jetpack Media3 background audio, hardware Picture-in-Picture, and Material 3 OLED &amp; Light interfaces in a 2.15 MB APK.
</p>

<p>
  <a href="https://github.com/CodeSorcerer-007/YouTube-AF/releases/tag/v2.1.0">
    <img src="https://img.shields.io/badge/Release-v2.1.0-D6193B?style=flat-square&logo=android&logoColor=white" alt="Release v2.1.0" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%E2%80%9315_(API_26%E2%80%9335)-141417?style=flat-square" alt="Android 8.0 to 15" />
  <img src="https://img.shields.io/badge/Signed_APK-~192_MB-0B7A3B?style=flat-square" alt="Signed APK ~192 MB (includes yt-dlp)" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-Apache_2.0-2C2C32?style=flat-square" alt="Apache 2.0 License" />
  </a>
</p>

<p>
  <a href="https://github.com/CodeSorcerer-007/YouTube-AF/releases/latest">Download APK</a> &middot;
  <a href="#architecture">Architecture</a> &middot;
  <a href="#android-os-integration">Android Integrations</a> &middot;
  <a href="#build--verification">Build &amp; Tests</a>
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
├── webview/                         # YouTubeWebView, YouTubeWebViewClient, YouTubeWebChromeClient
├── pip/
│   └── PipController.kt             # Encapsulates all PiP lifecycle, params, and RemoteAction buttons
├── download/
│   ├── DownloadModels.kt            # Data models: DownloadTaskState, DownloadMediaType, AudioQualityPreset, StreamProbeResult
│   ├── MediaDownloadEngine.kt       # yt-dlp wrapper (format probing, download, merge via FFmpeg)
│   ├── MediaDownloadWorker.kt       # WorkManager worker with progress updates and NonCancellable cleanup
│   ├── MediaDownloadManager.kt      # Coordinator; persists download history atomically via temp-file rename
│   ├── MediaStoreExporter.kt        # Saves finished files to Gallery/Music via MediaStore API
│   └── DownloadFormatSelector.kt    # Picks best format combination for requested quality and type
└── ui/
│   ├── theme/                       # Color.kt, Type.kt, Theme.kt (LocalAFSemanticColors)
│   ├── viewmodel/MainViewModel.kt   # Unified UI state, dual-slot miniplayer & shield sheet state
│   ├── screens/                     # MainScreen.kt, SettingsScreen.kt
│   └── components/                  # LuxuryTopBar, SubtleShieldPill, ShieldDetailsSheet, InAppMiniplayerBar, PlaybackOptionsSheet, DownloadSheet
```

### Filter Engine Pipeline

- **Network Stage (`AdBlockEngine`)**: Evaluates WebView resource requests and Service Worker fetches before network dispatch using a reversed-domain `DomainTrie`, token-bucket rule indexing, boundary-safe `DomainMatcher`, exception rules (`@@`), `$badfilter` overrides, and `$removeparam` tracking query sanitization (`?si=`, `?pp=`).
- **Bundled + Optional Sync (`FilterListManager`)**: Ships offline with `easylist_youtube.txt` (`110` active rules), `easyprivacy_trackers.txt` (`13` active rules), and `youtube_shields_scriptlet.js` (`123` bundled network rules total), plus optional unmetered conditional `ETag` / `If-Modified-Since` updates via `FilterSyncWorker`.
- **Cosmetic &amp; SponsorBlock Stage (`YouTubeWebView` + Scriptlet)**: Injects cosmetic CSS on `onPageStarted`, scrubs ad keys from player JSON/XHR/Fetch responses, fast-forwards ad breaks, cleans dynamic DOM promos via `MutationObserver`, and skips SponsorBlock segments when enabled.

### Technical Scope &amp; Limitations

- **Server-Stitched Video Segments (SSAI / SABR)**: Client-side pre-network interception blocks external ad networks, telemetry endpoints, and client-requested ad payloads. Media segments streamed inline from `*.googlevideo.com` under server-side ad insertion are preserved at the network layer so playback remains resilient without breaking Google Sign-In.
- **Session Privacy**: Cookies and WebStorage stay scoped inside the local Android WebView profile (`usesCleartextTraffic="false"`, `allowBackup="false"`), with one-tap wiping under **Settings &rarr; Clear Browsing Data**.

---

## Build &amp; Verification

### Signed APK Verification (`v2.1.0`)

- **Application ID**: `com.af.youtube` (`versionCode` `5`, `minSdk` `26`, `targetSdk` `35`)
- **Asset**: `AF-YouTube-v2.1.0.apk` (≈192 MB universal, includes yt-dlp binary; R8 minification &amp; resource shrinking enabled)
- **SHA-256**: `d30429360411a0b3d26852ebaf19dfb3ead037e3ee1686c8aee97ef78cbcc63a`
- **APK Signer SHA-256**: `ff71b01944c2d1a295fd22479566e0b8b17f21b2d009dd964a8599f595365dee`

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

# Run instrumented Compose UI & Accessibility tests on a connected Android device
.\gradlew.bat connectedDebugAndroidTest
```

Latest verified suite results (`v2.1.0`):
- **Unit Tests (`testDebugUnitTest`)**: `41` passed, `0` failed, `0` skipped across `10` test classes (includes `MediaDownloadWorkerTest`).
- **Android Lint (`lintDebug` &amp; `lintVitalRelease`)**: `0` errors.
- **Instrumented UI, Accessibility &amp; AdBlock (`connectedDebugAndroidTest`)**: `6`+ passed, `0` failed, `0` skipped on Pixel 3a XL (Android 12) (includes `ServiceWorkerInterceptionTest`).
- **End-to-End ADB Hardware Suite &amp; Release Smoke Check**: `50/50` checks passed (`0` failed, `0` fatal crashes/ANRs/AF errors) + signed release APK (`v2.1.0`, `versionCode 5`) verified on Pixel 3a XL.

---

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
