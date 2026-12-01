# Network Resilience & Offline Behavior

## Offline-First Capabilities

- **Bundled Ad & Tracker Filters**: `FilterListManager` loads `assets/filters/easylist_youtube.txt` and `assets/filters/easyprivacy_trackers.txt` on startup with zero network dependency.
- **Bundled Runtime Scriptlet**: `assets/filters/youtube_shields_scriptlet.js` ships inside the APK for player payload scrubbing and cosmetic fixes.
- **Local Preference & Download History**: `UserPreferencesRepository` (DataStore) and `DownloadDatabase` (Room) operate purely offline.
- **Exported Media**: Completed MP4/MP3 files live in `Movies/AF YouTube` and `Music/AF YouTube` via Android `MediaStore` and remain playable offline in any system Gallery or Music app.

## Conditional Filter Sync (`FilterListManager` & `FilterSyncWorker`)

- `FilterSyncWorker` schedules a 7-day periodic WorkManager job constrained to `NetworkType.UNMETERED` and `requiresBatteryNotLow = true`.
- `FilterListManager.updateFiltersOnline()` sends `If-None-Match` (`ETag`) and `If-Modified-Since` headers, handles `304 Not Modified`, enforces a `10 MB` bounded download, validates parsed rule count (`>= 20`), and atomically replaces `easylist_community_extra.txt` via `Files.move(..., REPLACE_EXISTING)`.
- If a remote update fails or returns `429`/`5xx`, `FilterSyncWorker` retries with exponential backoff (up to 3 attempts) while `AdBlockEngine` continues running with the bundled/cached filter lists.

## Playback & Download Recovery

- **WebView Error Overlay**: `YouTubeWebViewClient.onReceivedError` / `onReceivedHttpError` (`>= 500`) triggers `ConnectionErrorOverlay` with a one-tap **Retry** action and **Settings** shortcut.
- **Last Playback Resume**: `MainActivity` persists the active `/watch` URL, title, and position every 15 seconds during playback and on `onStop()`, powering the **Resume** launcher app shortcut.
- **Download Resilience**: `MediaDownloadEngine` configures `--socket-timeout 25`, `--retries 5`, `--fragment-retries 5`, and `--concurrent-fragments 4`. On recoverable extractor errors (`403`, `nsig`, `signature`, `sabr`), it refreshes the `yt-dlp` extractor and retries with fallback player clients (`tv,web_safari,mweb`).
- **Process-Kill Cleanup**: On startup, `MediaDownloadManager` reconciles orphaned active Room rows (`QUEUED`, `FETCHING`, `DOWNLOADING`, `PROCESSING`) against WorkManager's active queue so interrupted tasks are marked `CANCELLED` ("Interrupted on restart") without canceling live scheduled jobs.
