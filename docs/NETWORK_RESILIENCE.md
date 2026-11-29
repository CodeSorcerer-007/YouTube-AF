# Network Resilience & Offline Behavior

## Overview

A/F YouTube is designed to function gracefully across varying network conditions, from offline-first scenarios to unreliable mobile connections. This document details the app's network resilience strategies, caching mechanisms, and degradation patterns.

---

## Core Principles

1. **Offline-First Filter Blocking**: Core ad-blocking functionality works without network connectivity
2. **Graceful Degradation**: Features degrade predictably when network is unavailable
3. **Unmetered Preference**: Large updates only occur on Wi-Fi or unmetered connections
4. **Transparent Feedback**: UI clearly indicates when features are unavailable due to network

---

## Component-Level Resilience

### Ad Blocking Engine

#### Offline Capabilities
- **Bundled Filter Lists**: Ships with pre-compiled filter rules in `assets/`
  - `easylist_youtube.txt` – 110 active rules
  - `easyprivacy_trackers.txt` – 13 active rules
  - `youtube_shields_scriptlet.js` – 123 bundled scriptlet rules
- **Local Evaluation**: All blocking decisions happen client-side, no remote lookups
- **Zero Network Dependency**: DomainTrie and UrlPatternMatcher work entirely in-memory

#### Optional Network Features
- **Filter List Updates**: Periodic sync via `FilterSyncWorker`
  - **Trigger**: Weekly WorkManager task (requires unmetered connection)
  - **ETag Caching**: Conditional `If-Modified-Since` requests (304 Not Modified support)
  - **Fallback**: If update fails, continues using bundled/cached rules
  - **User Control**: Can disable automatic updates in Settings

```kotlin
// FilterListManager.kt
suspend fun fetchUpdatedFilterList(url: String): Result<String> {
    return try {
        val etag = cachedETag(url)
        val request = Request.Builder()
            .url(url)
            .header("If-None-Match", etag ?: "")
            .build()
        
        val response = okHttpClient.newCall(request).execute()
        when (response.code) {
            200 -> {
                saveETag(url, response.header("ETag"))
                Result.success(response.body!!.string())
            }
            304 -> Result.success(cachedFilterList(url)) // Not modified
            else -> Result.failure(HttpException(response.code))
        }
    } catch (e: IOException) {
        // Network failure → use bundled fallback
        Result.success(loadBundledFilterList(url))
    }
}
```

---

### Media Playback

#### Network Requirements
- **YouTube Playback**: Requires active network (inherent to streaming)
- **Background Audio**: Continues playing buffered content when network drops temporarily
- **Automatic Reconnection**: WebView handles reconnection transparently

#### Resilience Strategies
1. **Buffering Tolerance**: Media3 pre-buffers to minimize stuttering on poor connections
2. **Quality Adaptation**: YouTube's adaptive bitrate automatically adjusts to available bandwidth
3. **State Persistence**: Playback position saved to DataStore every 5 seconds
   ```kotlin
   // PlaybackSessionManager.kt
   fun savePlaybackPosition(videoId: String, positionMs: Long) {
       viewModelScope.launch {
           userPreferencesRepository.updateLastPlayback(videoId, positionMs)
       }
   }
   ```
4. **Resume on Reconnect**: Automatically resumes from saved position when network returns

#### Error Handling
- **Connection Lost**: Shows buffering indicator, pauses playback after 10s timeout
- **Resume Attempt**: Retries connection every 3s for 30s before showing error
- **User Feedback**: Clear error message with "Retry" action

---

### Downloads

#### Network Requirements
- **Initial Request**: Requires network to fetch video metadata and format list
- **Large Downloads**: Automatically pauses if connection switches from unmetered to metered (configurable)

#### Resilience Features
1. **WorkManager Retry Policy**:
   ```kotlin
   val downloadWorkRequest = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
       .setConstraints(
           Constraints.Builder()
               .setRequiredNetworkType(NetworkType.UNMETERED) // Wi-Fi only
               .setRequiresBatteryNotLow(true)
               .build()
       )
       .setBackoffCriteria(
           BackoffPolicy.EXPONENTIAL,
           WorkRequest.MIN_BACKOFF_MILLIS,
           TimeUnit.MILLISECONDS
       )
       .build()
   ```
2. **Partial Download Recovery**: yt-dlp supports HTTP range requests for resumable downloads
3. **Automatic Pause/Resume**: WorkManager handles network state changes
4. **Progress Persistence**: Download state saved to avoid restarting from 0%

#### Offline Access
- **Downloaded Media**: Fully accessible offline via Android Gallery/Music apps
- **Metadata Caching**: Title, thumbnail, duration saved with download history
- **Playback Integration**: Can load downloaded files back into app for playback (future enhancement)

---

### Quick Settings Tile

#### Network Dependency: None

The `AFQuickTileService` reflects local playback state without network:
- Reads `MediaController` state via bound `MediaPlaybackService`
- Displays live block counts from in-memory `AdBlockStatsRepository`
- Transport actions (Play/Pause/Skip) work on cached/downloaded content

---

## Caching Strategy

### HTTP Response Cache

**WebView**:
- Default Android WebView caching (HTTP Cache-Control headers)
- Persistent across app restarts
- Automatic cache eviction based on system storage pressure

**OkHttp**:
```kotlin
val cacheSize = 10L * 1024L * 1024L // 10 MB
val cacheDir = File(context.cacheDir, "http_cache")
val okHttpClient = OkHttpClient.Builder()
    .cache(Cache(cacheDir, cacheSize))
    .build()
```

### Media Artwork Cache

**Purpose**: High-resolution thumbnails for MediaSession notifications

**Implementation** (`MediaArtworkCache.kt`):
```kotlin
class MediaArtworkCache(private val context: Context) {
    private val cacheDir = File(context.cacheDir, "artwork")
    private val maxCacheSize = 50L * 1024L * 1024L // 50 MB
    
    fun get(videoId: String): Bitmap? {
        val file = File(cacheDir, "$videoId.jpg")
        return if (file.exists()) {
            BitmapFactory.decodeFile(file.path)
        } else null
    }
    
    fun put(videoId: String, bitmap: Bitmap) {
        ensureCacheSize()
        val file = File(cacheDir, "$videoId.jpg")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
    }
    
    private fun ensureCacheSize() {
        val totalSize = cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
        if (totalSize > maxCacheSize) {
            // LRU eviction based on last-modified time
            cacheDir.listFiles()
                ?.sortedBy { it.lastModified() }
                ?.take((totalSize - maxCacheSize * 0.8).toInt() / (1024 * 1024))
                ?.forEach { it.delete() }
        }
    }
}
```

**Lifecycle**:
- Populated on first playback of each video
- Persists across app restarts
- Evicted when cache exceeds 50 MB (LRU)

### DataStore Preferences

**Network Dependency**: None (local protocol buffer storage)

**What's Cached**:
```kotlin
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM_DEFAULT,
    val dynamicColorEnabled: Boolean = false,
    val shieldsEnabled: Boolean = true,
    val lastPlaybackVideoId: String? = null,
    val lastPlaybackPositionMs: Long = 0L,
    val autoSyncFilters: Boolean = true
)
```

**Persistence**:
- Atomic writes via DataStore (protobuf serialization)
- Survives app crashes and system reboots
- Encrypted at rest (Android system encryption)

---

## Network State Monitoring

### Connection Type Detection

```kotlin
// NetworkMonitor.kt (utility)
class NetworkMonitor(context: Context) {
    private val connectivityManager = context.getSystemService<ConnectivityManager>()
    
    val isConnected: StateFlow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }
            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        connectivityManager?.registerDefaultNetworkCallback(callback)
        awaitClose { connectivityManager?.unregisterNetworkCallback(callback) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    
    fun isUnmetered(): Boolean {
        val capabilities = connectivityManager?.getNetworkCapabilities(
            connectivityManager.activeNetwork
        )
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    }
}
```

### UI Indicators

**Network-Dependent Features**:
1. **Filter Update Status**: Shows "Last updated: 2 days ago" or "Offline – using cached rules"
2. **Download Queue**: Displays "Waiting for Wi-Fi" badge
3. **Playback Errors**: Clear "No internet connection" message with retry action

---

## Degradation Patterns

### Feature Matrix

| Feature | Offline | Metered | Unmetered |
|---------|---------|---------|-----------|
| Ad Blocking | ✅ Full | ✅ Full | ✅ Full |
| Video Playback | ❌ Unavailable | ⚠️ Reduced Quality | ✅ Full Quality |
| Background Audio | ⚠️ Buffered Only | ⚠️ Limited | ✅ Full |
| Filter Updates | ❌ Skipped | ❌ Skipped | ✅ Automatic |
| Downloads (New) | ❌ Unavailable | ❌ Paused | ✅ Active |
| Downloaded Playback | ✅ Full | ✅ Full | ✅ Full |
| Settings Changes | ✅ Full | ✅ Full | ✅ Full |

### Graceful Fallbacks

1. **Filter Update Failure** → Continue with bundled rules (no user disruption)
2. **Artwork Load Failure** → Show generic music note icon in notification
3. **Download Probe Failure** → Retry 3x with exponential backoff, then show error
4. **WebView Navigation Failure** → Show error page with "Check connection" and "Retry"

---

## Testing Network Resilience

### Automated Tests

**Unit Tests**:
```kotlin
@Test
fun `filterListManager falls back to bundled on network error`() = runTest {
    val mockOkHttp = mockk<OkHttpClient> {
        every { newCall(any()).execute() } throws IOException("Network unavailable")
    }
    val manager = FilterListManager(mockOkHttp, context)
    
    val result = manager.fetchUpdatedFilterList(EASYLIST_URL)
    
    assertTrue(result.isSuccess)
    assertEquals(BUNDLED_EASYLIST_CONTENT, result.getOrNull())
}
```

**Instrumented Tests**:
```kotlin
@Test
fun adBlockingWorksInAirplaneMode() {
    // Enable airplane mode via adb
    device.executeShellCommand("cmd connectivity airplane-mode enable")
    
    // Launch app and navigate
    composeTestRule.onNodeWithTag("webview").assertExists()
    
    // Verify blocking still active
    val blockedCount = composeTestRule.activity.appContainer
        .adBlockStatsRepository.totalBlocked.first()
    assertTrue(blockedCount > 0)
    
    device.executeShellCommand("cmd connectivity airplane-mode disable")
}
```

### Manual Testing Scenarios

1. **Airplane Mode**:
   - Enable airplane mode
   - Launch app → verify ad blocking active, settings accessible
   - Attempt playback → verify clear error message

2. **Wi-Fi → Mobile Data Transition**:
   - Start download on Wi-Fi
   - Switch to mobile data
   - Verify download pauses with "Waiting for Wi-Fi" notification

3. **Intermittent Connection**:
   - Use `tc` (traffic control) or proxy to simulate packet loss
   - Verify playback buffers gracefully without crashing
   - Verify filter sync retries with exponential backoff

4. **Slow Connection** (< 1 Mbps):
   - Throttle bandwidth
   - Verify playback adjusts quality automatically
   - Verify UI remains responsive (no ANR)

---

## Monitoring & Metrics

### Key Metrics (Future)

1. **Filter Update Success Rate**: % of successful background syncs
2. **Average Resume Time**: Time to restore playback after network return
3. **Cache Hit Rate**: % of artwork requests served from cache
4. **Offline Session Duration**: How long users engage without network

### Logging Strategy

**Production**:
- Error-level logs only for network failures (via Crashlytics in future)
- No verbose network logs (privacy concern)

**Debug**:
```kotlin
if (BuildConfig.DEBUG) {
    Log.d("NetworkMonitor", "Connection state: ${if (isConnected) "Online" else "Offline"}")
    Log.d("FilterSync", "Last sync attempt: $lastSyncTimestamp, Result: $syncResult")
}
```

---

## Related Documentation

- [Architecture Overview](./ARCHITECTURE.md)
- [CI/CD Pipeline](./CI_CD.md)
- [Build & Verification](../README.md#build--verification)

---

**Last Updated**: November 2026 (v2.3.0)  
**Maintainer**: CodeSorcerer-007  
**License**: Apache 2.0
