# A/F YouTube Architecture Overview

## Overview

A/F YouTube is a privacy-first Android YouTube client built with Kotlin, Jetpack Compose, Material 3, Jetpack Media3, Room, and WorkManager around a hardened `WebView` runtime.

## Technology Stack

- **Language**: Kotlin `2.0.21` + Coroutines `1.9.0`
- **UI**: Jetpack Compose (BOM `2024.11.00`) + Material 3
- **Build System**: Gradle `9.7.1`, Android Gradle Plugin `8.7.2`, KSP `2.0.21-1.0.28`
- **Android SDK**: `minSdk 26` (Android 8.0), `compileSdk 35` / `targetSdk 35` (Android 15)
- **Media & Background**: Media3 `1.5.1` (`media3-common`, `media3-session`), WorkManager `2.10.0`
- **Persistence & Networking**: Room `2.6.1`, DataStore Preferences `1.1.1`, OkHttp `4.12.0`
- **Offline Downloads**: `youtubedl-android` (`library` & `ffmpeg` `0.18.1`)

## Module Structure

```text
app/src/main/java/com/af/youtube/
├── AFYouTubeApp.kt                  # Application startup, filter init, periodic sync scheduling
├── MainActivity.kt                  # Single-activity host, MediaController bridge, deep links, Predictive Back
├── di/AppContainer.kt               # Application-scoped manual dependency injection container
├── data/UserPreferencesRepository.kt# DataStore preferences & last-playback resume state
├── adblock/
│   ├── engine/                      # AdBlockEngine, DomainTrie, UrlPatternMatcher, CosmeticFilterManager
│   ├── filter/                      # FilterListParser, FilterListManager (ETag/304), FilterSyncWorker
│   ├── model/                       # AdBlockRule (NetworkRule, CosmeticRule), DomainMatcher, BlockedRequest, ResourceType, RuleType
│   └── stats/                       # AdBlockStatsRepository (deduplicated counts & time-saved estimates)
├── playback/PlaybackManager.kt      # PlaybackCommand, PlaybackController, PlaybackSessionManager, SleepTimerOption
├── service/                         # MediaPlaybackService (Media3), AFQuickTileService, MediaArtworkCache, MediaActionReceiver
├── webview/                         # YouTubeWebView, YouTubeWebViewClient, YouTubeWebChromeClient, YouTubeUrlSanitizer, FullscreenEdgeGestureHelper
├── pip/PipController.kt             # Picture-in-Picture lifecycle, sourceRectHint, RemoteAction buttons
├── download/
│   ├── DownloadModels.kt            # Download models + DownloadFormatSelector
│   ├── MediaDownloadEngine.kt       # yt-dlp format probing, download execution, FFmpeg muxing/MP3 transcoding
│   ├── MediaDownloadWorker.kt       # WorkManager foreground dataSync worker with NonCancellable cleanup
│   ├── MediaDownloadManager.kt      # Coordinator, WorkManager scheduling, serialized Room DB updates
│   ├── MediaStoreExporter.kt        # Scoped MediaStore (API 29+) & legacy public export to Movies/Music
│   └── db/                          # DownloadDatabase, DownloadDao, DownloadEntity (Room 2.6.1)
└── ui/
    ├── theme/                       # Color.kt, Type.kt, Theme.kt (LocalAFSemanticColors)
    ├── viewmodel/MainViewModel.kt   # Unified MainUiState, probe state, download & filter actions
    ├── screens/                     # MainScreen.kt, SettingsScreen.kt
    └── components/                  # LuxuryTopBar, SubtleShieldPill, ShieldDetailsSheet, InAppMiniplayerBar, PlaybackOptionsSheet, DownloadSheet, FullscreenVideoOverlay, WebViewSlotHost, ConnectionErrorOverlay, NativePlayerGestureOverlay, PrivacyClearDialog
```

## Key Data Flows

### 1. Four-Layer Ad & Sponsor Filtering
1. **Network Interception**: `YouTubeWebViewClient.shouldInterceptRequest()` and `ServiceWorkerClientCompat` call `AdBlockEngine.evaluate()` using `DomainTrie` lookups, token-bucket rule matching, `DomainMatcher` party/origin checks, `@@` exceptions, and `$badfilter` overrides.
2. **Query Sanitization**: `YouTubeUrlSanitizer` and `AdBlockEngine.sanitizeUrl()` strip tracking query parameters (`?si=`, `?pp=`, and `$removeparam` rules) during main-frame navigation and deep links.
3. **Cosmetic Filtering**: `CosmeticFilterManager` injects domain-scoped CSS hiding rules on page start/commit.
4. **Runtime Scriptlet**: `youtube_shields_scriptlet.js` (registered via `WebViewCompat.addDocumentStartJavaScript`) scrubs player ad payloads (`adPlacements`, `playerAds`, `adSlots`), fast-forwards/mutes active ad slots, handles UMP Part 35 SABR backoff inspection, and skips SponsorBlock segments via `https://sponsor.ajay.app/api/skipSegments`.

### 2. Media3 Background Audio & PiP
- `youtube_shields_scriptlet.js` reports `media_state` and `player_bounds` over `WebViewCompat.addWebMessageListener` (`afBridge`).
- `MainActivity` updates `PlaybackSessionManager.snapshotFlow` and `PipController`.
- `MediaPlaybackService` (`MediaSessionService`) wraps `WebMediaPlayer` (`SimpleBasePlayer`) to expose lockscreen/shade transport controls, cached video artwork, `-10s`/`+10s` custom commands, `ACTION_AUDIO_BECOMING_NOISY` pausing, sleep timer countdown, and screen-off `PARTIAL_WAKE_LOCK`.
- Transport actions dispatch back through `PlaybackManager` (`WeakReference<PlaybackController>`) to `YouTubeWebView`.

### 3. Offline Download Pipeline
- `DownloadSheet` triggers `MainViewModel.probeVideoFormats()` (`yt-dlp --no-playlist`) while offering instant quality presets.
- Enqueued tasks are persisted to Room (`DownloadDatabase` / `DownloadDao`) via a serialized `Dispatchers.IO.limitedParallelism(1)` dispatcher to guarantee FIFO state transitions (`QUEUED` -> `DOWNLOADING` -> `PROCESSING` -> `COMPLETED`/`FAILED`/`CANCELLED`).
- `MediaDownloadWorker` runs `MediaDownloadEngine.downloadAndExport()` inside a `foregroundServiceType="dataSync"` notification, then exports to `Movies/AF YouTube` or `Music/AF YouTube` via `MediaStoreExporter`.

## Security & Privacy Model
- `android:usesCleartextTraffic="false"` and `network_security_config.xml` block all cleartext HTTP traffic.
- `android:allowBackup="false"` prevents cloud backup of session cookies and preferences.
- `YouTubeUrlSanitizer` restricts WebView navigation and `intent://` / `vnd.youtube://` redirects to verified YouTube/Google origins.
- Release builds apply R8 minification, resource shrinking, and `Log.v`/`d`/`i` stripping via `app/proguard-rules.pro`.
