# A/F YouTube Architecture Documentation

## Overview

A/F YouTube is a privacy-first Android YouTube client built with Jetpack Compose, Material 3, and modern Android architecture components. This document provides a comprehensive technical overview of the app's architecture, design decisions, and implementation patterns.

## Architecture Principles

### Core Tenets

1. **Privacy First**: All blocking happens client-side; no external services or analytics
2. **Separation of Concerns**: Clear boundaries between UI, domain, and data layers
3. **Testability**: Pure business logic, dependency injection, and comprehensive test coverage
4. **Performance**: Hardware acceleration, lazy loading, efficient state management
5. **Maintainability**: Type-safe Kotlin, immutable data classes, predictable state flows

### Technology Stack

- **Language**: Kotlin 2.0.21 with coroutines
- **UI Framework**: Jetpack Compose with Material 3
- **Build System**: Gradle 9.7.1 with Kotlin DSL
- **Target Platform**: Android 8.0+ (API 26-36)
- **Media Framework**: Jetpack Media3 1.11.1
- **Background Tasks**: WorkManager 2.12.0
- **Local Storage**: DataStore Preferences 1.3.0

---

## Layer Architecture

```
┌─────────────────────────────────────────────────────────┐
│                     UI Layer (Compose)                   │
│  - Screens, ViewModels, Theme, Navigation               │
│  - Stateless composables with lifted state              │
└──────────────────┬──────────────────────────────────────┘
                   │
┌──────────────────▼──────────────────────────────────────┐
│                   Domain Layer                           │
│  - PlaybackManager, AdBlockEngine, PipController        │
│  - Business logic, use cases, state machines            │
└──────────────────┬──────────────────────────────────────┘
                   │
┌──────────────────▼──────────────────────────────────────┐
│                    Data Layer                            │
│  - Repositories, MediaDownloadManager                    │
│  - DataStore, MediaStore, File I/O                      │
└─────────────────────────────────────────────────────────┘
```

---

## Module Structure

### `/app/src/main/java/com/af/youtube/`

#### **Core Application**
- `AFYouTubeApp.kt` – Application entry point, WorkManager initialization
- `MainActivity.kt` – Single-activity architecture, PiP coordination, back navigation
- `di/AppContainer.kt` – Manual dependency injection container (scoped singletons)

#### **Ad Blocking System** (`adblock/`)

**Engine** (`adblock/engine/`)
- `AdBlockEngine.kt` – Request evaluation, rule matching, stats tracking
- `DomainTrie.kt` – Reversed-domain prefix tree for O(k) domain lookups
- `UrlPatternMatcher.kt` – Pattern matching with wildcards, regex, exact strings
- `CosmeticFilterManager.kt` – CSS injection coordinator

**Filter Management** (`adblock/filter/`)
- `FilterListParser.kt` – ABP/uBO syntax parser (network, cosmetic, scriptlets)
- `FilterListManager.kt` – ETag-aware HTTP fetching, bundled asset fallback
- `FilterSyncWorker.kt` – Periodic unmetered background sync

**Models** (`adblock/model/`)
- `AdBlockRule.kt` – Sealed class hierarchy: `NetworkRule`, `CosmeticRule`, `ScriptletRule`
- `DomainMatcher.kt` – Boundary-safe domain matching with wildcard support
- `BlockedRequest.kt` – Telemetry model for blocked resources

**Statistics** (`adblock/stats/`)
- `AdBlockStatsRepository.kt` – Deduplicated count tracking, time-saved estimates

#### **Playback System** (`playback/`)
- `PlaybackManager.kt` – Playback commands, session lifecycle, sleep timer state machine
- `PlaybackSessionManager.kt` – Manages playback session metadata and resume state

#### **Media Services** (`service/`)
- `MediaPlaybackService.kt` – Media3 `MediaSessionService` with `SimpleBasePlayer` backing
- `AFQuickTileService.kt` – Quick Settings tile integration, live playback reflection
- `MediaArtworkCache.kt` – High-resolution thumbnail caching for notification artwork
- `MediaActionReceiver.kt` – PiP and notification transport action dispatcher

#### **WebView Integration** (`webview/`)
- `YouTubeWebView.kt` – Configured WebView with scriptlet injection, edge gestures
- `YouTubeWebViewClient.kt` – `shouldInterceptRequest`, cosmetic injection, ad pruning
- `YouTubeWebChromeClient.kt` – Fullscreen callbacks, progress updates, console logs
- `YouTubeUrlSanitizer.kt` – Query param sanitization, `youtu.be` / `vnd.youtube://` handling
- `FullscreenEdgeGestureHelper.kt` – Left-brightness / Right-volume swipe gestures

#### **Picture-in-Picture** (`pip/`)
- `PipController.kt` – Encapsulates all PiP lifecycle, `sourceRectHint`, `RemoteAction` buttons

#### **Download System** (`download/`)
- `DownloadModels.kt` – State models, quality presets, probe results
- `MediaDownloadEngine.kt` – yt-dlp wrapper, format selection, FFmpeg merging
- `MediaDownloadWorker.kt` – WorkManager worker with foreground notification, NonCancellable cleanup
- `MediaDownloadManager.kt` – Coordinator, atomic history persistence via temp-file rename
- `MediaStoreExporter.kt` – Saves finished files to Android Gallery/Music via MediaStore API
- `DownloadFormatSelector.kt` – Best format combination picker for quality + media type

#### **UI Layer** (`ui/`)

**Theme** (`ui/theme/`)
- `Color.kt` – Material 3 color tokens for OLED, Dark, Light, Dynamic Color palettes
- `Type.kt` – Typography scale with tabular metrics for timestamps
- `Theme.kt` – Themeable `AFYouTubeTheme` with `LocalAFSemanticColors` composition local

**ViewModels** (`ui/viewmodel/`)
- `MainViewModel.kt` – Unified UI state, miniplayer state, shield sheet state, user preferences flow

**Screens** (`ui/screens/`)
- `MainScreen.kt` – Primary navigation, dual-slot miniplayer, fullscreen video overlay
- `SettingsScreen.kt` – Preferences UI, theme selector, clear browsing data, stats display

**Components** (`ui/components/`)
- `LuxuryTopBar.kt` – Top app bar with shield pill indicator
- `SubtleShieldPill.kt` – Live block count badge
- `ShieldDetailsSheet.kt` – Bottom sheet with per-resource-type breakdown
- `InAppMiniplayerBar.kt` – Swipe-down minimized playback bar
- `PlaybackOptionsSheet.kt` – Speed, sleep timer, aspect, manual PiP controls
- `DownloadSheet.kt` – Quality picker bottom sheet (4K→360p video, 128→320 kbps audio)
- `FullscreenVideoOverlay.kt` – Gesture-aware fullscreen controls
- `WebViewSlotHost.kt` – WebView lifecycle management with slot pattern

#### **Utilities** (`util/`)
- Extension functions, constants, helper classes

---

## Data Flow

### Ad Blocking Pipeline

```
1. WebView Resource Request
   ↓
2. YouTubeWebViewClient.shouldInterceptRequest()
   ↓
3. AdBlockEngine.shouldBlock(url, resourceType, mainUrl)
   ↓
4. DomainTrie + UrlPatternMatcher evaluation
   ↓
5. Exception rules (@@), $badfilter overrides, $removeparam
   ↓
6. Block decision → WebResourceResponse(null) OR Allow → Continue
   ↓
7. AdBlockStatsRepository.recordBlocked(url, type, timestamp)
```

### Playback State Flow

```
User Interaction (UI)
   ↓
MainViewModel dispatches PlaybackCommand
   ↓
PlaybackManager.handleCommand(command)
   ↓
State Machine (Idle, Buffering, Playing, Paused, Ended)
   ↓
MediaPlaybackService via MediaController
   ↓
Media3 Player → WebView JavaScript injection
   ↓
State feedback → StateFlow → UI recomposes
```

### Download Workflow

```
1. User selects quality in DownloadSheet
   ↓
2. MainViewModel dispatches download request
   ↓
3. MediaDownloadManager.enqueue(url, quality, type)
   ↓
4. WorkManager schedules MediaDownloadWorker
   ↓
5. MediaDownloadEngine.probe(url) → available formats
   ↓
6. DownloadFormatSelector.selectBest(formats, quality)
   ↓
7. yt-dlp + FFmpeg execution (video+audio merge for high quality)
   ↓
8. MediaStoreExporter.export(file, type) → Gallery/Music
   ↓
9. Notification with completion status
```

---

## State Management

### ViewModel Pattern

All ViewModels use:
- **StateFlow** for UI state (single source of truth)
- **SharedFlow** for one-time events (navigation, toasts)
- Immutable data classes for state snapshots
- State reducers for predictable updates

Example:
```kotlin
data class MainUiState(
    val playbackState: PlaybackState = PlaybackState.Idle,
    val shieldStats: ShieldStats = ShieldStats(),
    val miniplayerVisible: Boolean = false,
    val fullscreenActive: Boolean = false
)

class MainViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()
    
    fun updateState(reducer: (MainUiState) -> MainUiState) {
        _uiState.update(reducer)
    }
}
```

### Composition Locals

Custom composition locals for theme-aware colors and semantic tokens:
```kotlin
val LocalAFSemanticColors = compositionLocalOf<AFSemanticColors> {
    error("No AFSemanticColors provided")
}

@Composable
fun AFYouTubeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors
    CompositionLocalProvider(LocalAFSemanticColors provides semanticColors) {
        MaterialTheme(colorScheme = ..., content = content)
    }
}
```

---

## Dependency Injection

Manual DI via `AppContainer` for explicit, testable dependencies:

```kotlin
class AppContainer(private val context: Context) {
    // Lazy singletons
    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(context.dataStore)
    }
    
    val adBlockEngine: AdBlockEngine by lazy {
        AdBlockEngine(filterListManager, cosmeticFilterManager, adBlockStatsRepository)
    }
    
    val playbackManager: PlaybackManager by lazy {
        PlaybackManager(userPreferencesRepository)
    }
    
    // ... more dependencies
}

class MainActivity : ComponentActivity() {
    private val appContainer by lazy { (application as AFYouTubeApp).appContainer }
    private val viewModel: MainViewModel by viewModels {
        MainViewModelFactory(appContainer)
    }
}
```

**Benefits**:
- Zero magic, explicit dependency graph
- Easy testing with constructor injection
- No annotation processing overhead
- Full compile-time safety

---

## Testing Strategy

### Unit Tests (JVM)

**What**: Business logic, data transformations, state machines
**Where**: `app/src/test/`
**Tools**: JUnit 4, MockK, Coroutines Test, Robolectric

Examples:
- `AdBlockEngineTest` – Rule matching, exception handling, $badfilter
- `DomainTrieTest` – Reversed domain insertion, longest-match lookups
- `PlaybackManagerTest` – State transitions, sleep timer countdown
- `MainViewModelTest` – State updates, command dispatching

### Instrumented Tests (Android)

**What**: UI behavior, accessibility, OS integrations
**Where**: `app/src/androidTest/`
**Tools**: Compose UI Testing, Espresso, MockK Android

Examples:
- `UiAndAccessibilityTest` – Semantic roles, content descriptions, tap targets
- `ServiceWorkerInterceptionTest` – Ad blocking in Service Worker context
- `MediaPlaybackServiceTest` – MediaSession integration, transport controls

### Test Coverage Goals

| Layer | Coverage | Priority |
|-------|----------|----------|
| Domain (Business Logic) | 90%+ | Critical |
| ViewModels | 85%+ | High |
| Repositories | 80%+ | High |
| UI Components | 70%+ | Medium |
| Services | 75%+ | High |

---

## Performance Optimizations

### Rendering
- Hardware acceleration enabled globally
- Compose lazy layouts for scrollable content
- State hoisting to minimize recomposition scope
- `derivedStateOf` for computed values

### Memory
- Bitmap recycling in `MediaArtworkCache`
- WebView DOM cleanup via `MutationObserver`
- Lazy initialization of heavy dependencies
- Proper lifecycle-aware collection (`.flowWithLifecycle()`)

### Network
- ETag caching for filter list updates
- Conditional requests (304 Not Modified)
- Unmetered-only sync for large filter lists
- OkHttp connection pooling

### Storage
- DataStore for preferences (async, type-safe)
- Atomic writes via temp-file + rename pattern
- Scoped storage with MediaStore API
- Proper cleanup in WorkManager `doWork()`

---

## Security Considerations

### Data Privacy
- No external analytics or telemetry
- Local-only WebView profile (`usesCleartextTraffic="false"`)
- Scoped to app-specific storage
- One-tap browsing data wipe

### Code Security
- R8 minification and resource shrinking in release
- ProGuard rules preserve reflection-critical classes
- Signed APKs with published SHA-256 checksums
- No hardcoded secrets (keystore via local.properties or env vars)

### Input Validation
- URL sanitization before WebView navigation
- Intent filter validation for external links
- Escaped SQL/query parameters (not applicable; no SQL)
- Proper file path validation in download exports

---

## Offline Behavior

### Network Resilience
- Bundled filter lists ship offline in `assets/`
- Optional sync only on unmetered connections
- Cached artwork for offline playback notifications
- Resume state persists across app restarts

### Cache Strategy
- WebView HTTP cache (default system behavior)
- DataStore for user preferences (always available)
- Download history persisted as JSON (atomic writes)
- No remote dependency for core functionality

---

## Future Architecture Improvements

### Planned Enhancements
1. **Room Database** for download history (currently JSON)
2. **Paging 3** for large downloaded media lists
3. **Hilt/Dagger** migration (optional, if complexity grows)
4. **Kotlin Multiplatform Shared Business Logic** (if expanding to iOS)
5. **Baseline Profiles** for faster cold start
6. **Jetpack Benchmark** integration for regression detection

### Scalability Considerations
- Current architecture supports up to ~1000 filter rules efficiently
- DomainTrie scales to ~100k domains (not bottleneck)
- Download queue supports parallel tasks via WorkManager
- UI state management is linear (no nested ViewModel graph)

---

## Related Documentation

- [Build & Verification Guide](../README.md#build--verification)
- [ProGuard Rules Reference](../app/proguard-rules.pro)
- [Network Resilience Strategies](./NETWORK_RESILIENCE.md)
- [CI/CD Pipeline Documentation](./CI_CD.md)
- [Accessibility Testing Guide](./ACCESSIBILITY.md)

---

**Last Updated**: November 2026 (v2.3.0)  
**Maintainer**: CodeSorcerer-007  
**License**: Apache 2.0
