# Changelog

All notable changes to A/F YouTube will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.3.1] - 2026-12-01

### 🐛 Fixed
- **Download Room Concurrency & Startup Safety**:
  - Guarded `DownloadDao.updateProgress` against overwriting terminal statuses (`COMPLETED`, `FAILED`, `CANCELLED`).
  - Fixed `DownloadDao.markActiveDownloadsCancelled()` to include `FETCHING` and `PROCESSING` (not just `QUEUED`/`DOWNLOADING`), and added `markActiveDownloadsCancelledExcept(activeIds)` so startup recovery checks `WorkManager` first and preserves live jobs.
  - Guarded `DownloadDao.trimToLimit` when `idsToKeep` is empty and serialized `MediaDownloadManager` Room writes via `Dispatchers.IO.limitedParallelism(1)`.
  - Added `migrateLegacyJsonHistoryIfPresent()` in `MediaDownloadManager` to import `af_downloads_history.json` into Room on startup and rename the legacy file to `.migrated`.
- **Ad-Blocking & Scriptlet Precision**:
  - Added pure-JVM `$removeparam` + `$badfilter` stripping (`AdBlockEngine.sanitizeUrl(...)`) wired into `YouTubeWebViewClient.shouldOverrideUrlLoading(...)`.
  - Removed the two over-broad `yt-playability-error-supported-renderers` cosmetic rules from `easylist_youtube.txt` (108 active rules; 121 bundled rules total) and scoped `removeEnforcementModals()` in `youtube_shields_scriptlet.js` to anti-adblock enforcement text so normal unavailable/geo-blocked/age-restricted video error cards remain visible.
- **UI Cleanup**:
  - Removed dead `expandCd` allocation in `InAppMiniplayerBar.kt`.
- **Instrumented & Unit Test Fixes**:
  - Rewrote `AdBlockIntegrationTest` (7 tests) against real `AdBlockEngine`, `FilterListManager`, and `FilterListParser` APIs.
  - Fixed `MediaController.Builder` resource leak and main-thread executor usage in `MediaServiceIntegrationTest`.
  - Added `testMarkActiveDownloadsCancelledIncludesFetchingAndProcessing` in `DownloadDatabaseTest` (9 tests).
  - Tightened `MediaDownloadWorkerTest` and added `$removeparam`/`$badfilter` coverage in `AdBlockEngineTest`.
- **CI/CD & Documentation Cleanup**:
  - Fixed debug APK artifact path in `.github/workflows/pr_checks.yml` (`app/build/outputs/apk/debug/*.apk`).
  - Gated `Create GitHub Release` in `.github/workflows/release.yml` on `HAS_PROD_KEYSTORE == 'true'` so unsigned/ephemeral CI runs never overwrite releases.
  - Removed 8 redundant status/release markdown files (`10_OUT_OF_10_SUMMARY.md`, `BUILD_INSTRUCTIONS.md`, `DEVICE_TESTING_GUIDE.md`, `IMPROVEMENTS_SUMMARY.md`, `NEXT_STEPS.md`, `TESTING_STATUS.md`, `V2.3.0_RELEASE_NOTES.md`, `docs/V2.2.0_IMPROVEMENTS.md`) and updated `README.md`, `CONTRIBUTING.md`, `CHANGELOG.md`, and `docs/*` to match the codebase.

### 🧪 Verified
- `testDebugUnitTest`: `46` passed, `0` failed, `0` skipped (`11` test classes)
- `connectedDebugAndroidTest` on Pixel 3a XL (Android 12 / API 32): `29` passed, `0` failed, `0` skipped
- `lintDebug` & `lintVitalRelease`: `0` errors
- Signed release `v2.3.1` (`versionCode 8`) installed and smoke-tested on physical Pixel 3a XL

---

## [2.3.0] - 2026-11-29

### 🎯 Highlights
Initial `v2.3.0` release introducing video quality presets with AAC transcoding, Room database persistence (`DownloadDatabase`, `DownloadEntity`, `DownloadDao`), and GitHub Actions CI/CD workflows.

### ✨ Added
- **Download Quality Engine**:
  - `VideoQualityPreset` enum (`1080p · Full HD`, `720p · HD`, `480p · Standard`, `360p · Compact`)
  - Instant preset selection cards in `DownloadSheet` eliminating stream probing delay
  - Automatic fallback quality cards when yt-dlp probing encounters network timeouts
  - AAC audio transcoding during video merge (`Merger:-c:a aac`) for Android Gallery decoding compatibility
  - Default auto-quality selector capped at 1080p H.264/AAC to avoid multi-gigabyte stalls on 4K streams
- **Contributing Guidelines**:
  - [CONTRIBUTING.md](CONTRIBUTING.md) for open-source contributors
- **GitHub Actions CI/CD Workflows**:
  - `.github/workflows/pr_checks.yml` – PR validation with lint, unit tests, and debug APK build
  - `.github/workflows/release.yml` – Automated signed APK builds with SHA-256 checksums
  - `.github/workflows/security.yml` – Security scanning (CodeQL, dependency checks, ProGuard validation)

- **Room Database for Download History**:
  - `DownloadDatabase`, `DownloadEntity`, and `DownloadDao` replacing JSON history persistence
  - Atomic transactions with Flow-based reactive updates
  - `androidx.room:room-runtime:2.6.1`, `androidx.room:room-ktx:2.6.1`, and KSP annotation processing

- **Integration Tests Added**:
  - `AdBlockIntegrationTest`, `DownloadDatabaseTest`, and `MediaServiceIntegrationTest`

### 🔧 Changed
- **Download Persistence Layer**:
  - Migrated active download history store to Room DAOs (JSON-to-Room file migration completed in `2.3.1`)
  - Startup cleanup marks orphaned active downloads as interrupted/cancelled
  - Trims history to 40 most recent items
- **Build Configuration**:
  - Added KSP (`2.0.21-1.0.28`) for Room code generation
  - Version bump: `versionCode 6 → 7`, `versionName 2.2.0 → 2.3.0`

---

## [2.2.0] - 2026-11-28

### ✨ Added
- **Documentation Suite**:
  - [Architecture Overview](docs/ARCHITECTURE.md)
  - [Network Resilience Guide](docs/NETWORK_RESILIENCE.md)
  - [CI/CD Pipeline Blueprint](docs/CI_CD.md)
  - [Accessibility Compliance Guide](docs/ACCESSIBILITY.md)
  - [Documentation Index](docs/README.md)
- **ProGuard Configuration Documentation**:
  - Annotated R8/ProGuard rules in `app/proguard-rules.pro`
- **Accessibility Support**:
  - TalkBack labels, Switch Access / D-pad focus support, Material 3 contrast tokens, 48dp minimum touch targets, font scaling support

### 🔧 Changed
- **SDK & Dependencies (`compileSdk 35`, `targetSdk 35`, `minSdk 26`)**:
  - `androidx.core:core-ktx:1.15.0`
  - `androidx.core:core-splashscreen:1.0.1`
  - `androidx.lifecycle:lifecycle-*:2.8.7`
  - `androidx.activity:activity-compose:1.9.3`
  - `androidx.media3:media3-*:1.5.1`
  - `androidx.work:work-runtime-ktx:2.10.0`
  - `androidx.webkit:webkit:1.12.1`
  - `androidx.datastore:datastore-preferences:1.1.1`
  - `kotlinx-coroutines-android:1.9.0`
- **Version Bump**:
  - `versionCode`: 5 → 6
  - `versionName`: 2.1.0 → 2.2.0
- All third-party dependencies audited for known vulnerabilities
- No new permissions added (maintains minimal permission footprint)

---

## [2.1.0] - 2024-12-XX

### ✨ Added
- **Multi-Quality Offline Downloads**:
  - `DownloadSheet` bottom sheet with per-video format picker
  - MP4 at all available quality tiers (4K→360p)
  - MP3 at 128/192/320 kbps
  - Powered by yt-dlp via `yt-dlp-android`, WorkManager resilience
  - MediaStore export to Android Gallery/Music

- **Download System Components**:
  - `MediaDownloadEngine.kt` – yt-dlp wrapper (format probing, download, merge via FFmpeg)
  - `MediaDownloadWorker.kt` – WorkManager worker with progress updates
  - `MediaDownloadManager.kt` – Coordinator with atomic history persistence
  - `MediaStoreExporter.kt` – Gallery/Music integration via MediaStore API
  - `DownloadFormatSelector.kt` – Best format combination picker

- **UI Components**:
  - `DownloadSheet` composable for quality selection
  - Download progress notifications with pause/resume controls

### 🔧 Changed
- Enhanced `PlaybackOptionsSheet` with download trigger
- Improved error handling for network failures during downloads

### 🐛 Fixed
- WorkManager cleanup race condition in download cancellation
- MediaStore scoped storage compatibility (Android 10+)

### 🧪 Testing
- Added `MediaDownloadWorkerTest` unit tests
- Added `DownloadFormatSelectorTest` unit tests
- Verified downloads on Android 10, 11, 12 (scoped storage)

---

## [2.0.0] - 2024-11-XX

### 🎯 Highlights
Major architecture refactor with Jetpack Compose migration, Material 3 redesign, and enhanced ad-blocking.

### ✨ Added
- **Full Jetpack Compose UI**:
  - Migrated from XML layouts to declarative Compose
  - Material 3 design system with dynamic color support
  - OLED Black, Dark, Light, and System Default themes

- **Four-Layer Ad Blocking**:
  - Pre-network `DomainTrie` + `$1p`/`$3p` + `$badfilter` interception
  - Early CSS injection via `CosmeticFilterManager`
  - Scriptlet XHR/Fetch/JSON response pruning
  - DOM `MutationObserver` cleanup

- **Background Audio & Media3**:
  - `MediaPlaybackService` with `SimpleBasePlayer`
  - Cached thumbnail artwork in notification shade
  - Scrubbable seekbar, `-10s`/`+10s` actions
  - AudioFocus ducking, `ACTION_AUDIO_BECOMING_NOISY` pause

- **Hardware Picture-in-Picture**:
  - `PipController` class with `sourceRectHint` optimization
  - Android 12+ seamless resize
  - `RemoteAction` transport buttons
  - De-bounced `setPictureInPictureParams` updates

- **Native OS Entry Points**:
  - Quick Settings tile (`AFQuickTileService`)
  - Launcher App Shortcuts (Search, Resume, Shields)
  - Predictive Back (`enableOnBackInvokedCallback`)
  - Adaptive + Monochrome icon

- **Dual-Slot Miniplayer**:
  - Axis-locked swipe-down minimize-to-bar
  - Shared fullscreen edge gestures (left-brightness, right-volume)
  - Portrait-to-landscape orientation recovery

### 🔧 Changed
- Minimum SDK: 21 → 26 (Android 8.0+)
- Target SDK: 30 → 35 (Android 15)
- Kotlin: 1.8 → 2.0.21
- Gradle: 8.0 → 8.7.2

### 🗑️ Removed
- Legacy XML layouts
- ActionBar/Toolbar (replaced with Compose TopAppBar)
- Fragment-based navigation

### 🧪 Testing
- 46 unit tests (AdBlockEngine, DomainTrie, PlaybackManager, ViewModels)
- 10 instrumented tests (UI, Accessibility, ServiceWorkerInterception)
- Lint: 0 errors, 18 warnings (dependency advisories)

---

## [1.0.0] - 2024-09-XX

### 🎯 Initial Release
- Basic YouTube WebView client with ad-blocking
- Simple EasyList filter integration
- Play/Pause controls in notification
- Basic PiP support
- Material 2 Dark/Light themes

---

## Versioning Policy

### Version Format: `MAJOR.MINOR.PATCH`

- **MAJOR**: Breaking changes, architecture refactors, minimum SDK bumps
- **MINOR**: New features, enhancements, non-breaking API changes
- **PATCH**: Bug fixes, dependency updates, documentation improvements

### Release Schedule

- **Major Releases**: Annually or when significant architecture changes occur
- **Minor Releases**: Quarterly or when feature-complete milestones are reached
- **Patch Releases**: As needed for critical bug fixes or security updates

### Support Policy

- **Latest Major Version**: Full support (bug fixes, features, security updates)
- **Previous Major Version**: Security updates only for 6 months after new major release
- **Older Versions**: End of life (no support)

---

## Links

- [GitHub Releases](https://github.com/CodeSorcerer-007/YouTube-AF/releases)
- [Documentation](docs/README.md)
- [Contributing Guide](CONTRIBUTING.md)
- [Issue Tracker](https://github.com/CodeSorcerer-007/YouTube-AF/issues)

---

**Maintained by**: CodeSorcerer-007  
**License**: Apache 2.0
