# A/F YouTube — Ad Free YouTube (`com.af.youtube`)

A dedicated YouTube-watching Android application inspired by Brave Browser's Shields and content-blocking technology.

> **Note:** This is NOT a general-purpose web browser. It has exactly one purpose:  
> **Open YouTube immediately and provide the cleanest possible advertisement-free YouTube viewing experience.**

---

## Showcase

![A/F YouTube Showcase](docs/af-youtube-showcase.gif)

*20-second feature overview: multi-stage network & scriptlet Shields, SponsorBlock auto-skip, zero-reload swipe-down in-app miniplayer, live Shield Details Sheet, and OLED Black / Dark / Light adaptive themes.*

---

## 1. Architectural Overview

A/F YouTube is built with native Android technologies:
- **Language & Runtime:** Kotlin 2.0+ on Java 21 LTS
- **UI Framework:** Jetpack Compose with Material 3 (OLED True Black `#000000` & Light themes)
- **Web Rendering:** AndroidX WebKit + Hardened Android WebView (with `BuildConfig.DEBUG`-scoped devtools inspection)
- **Concurrency:** Kotlin Coroutines & Flows
- **Local Persistence:** Jetpack DataStore Preferences
- **Background Audio Service:** Dedicated Android Foreground Media Service (`MediaPlaybackService`) with system `MediaSession` lock screen controls
- **Networking & Filtering:** Multi-stage ABP / EasyList Content Blocking Engine with Inverted Domain Trie, Token-Bucket Rule Indexing, and Scriptlet Injection.

### Architecture Diagram

```
                 +-----------------------------------------+
                 |       A/F YouTube Android App           |
                 +-----------------------------------------+
                                      |
          +---------------------------+---------------------------+
          |                                                       |
+---------------------+                                 +-------------------+
| Jetpack Compose UI  |                                 | YouTube WebView   |
| - OLED Dark Theme   |                                 | - Custom Chrome UA|
| - Minimal Pill Bar  |                                 | - Secure Storage  |
| - Realtime Shields  |                                 | - HTML5 Fullscreen|
| - Settings Screen   |                                 +-------------------+
+---------------------+                                           |
          |                                                       | (shouldInterceptRequest)
          v                                                       v
+-----------------------------------------------------------------------------+
|                     AdBlock Engine (Shields Subsystem)                      |
|                                                                             |
|  +--------------------+   +-----------------------+   +-------------------+ |
|  |  Essential Allowed |   | Fast Domain Trie      |   | Pattern Matcher   | |
|  |  (googlevideo.com, |   | (O(depth) sub-micro-  |   | (ABP / EasyList   | |
|  |  Google Accounts)  |   | second domain match)  |   | regex & anchors)  | |
|  +--------------------+   +-----------------------+   +-------------------+ |
|                                   |                                         |
|  +--------------------------------+--------------------------------------+  |
|  | Cosmetic Filter Manager & YouTube Shields Scriptlet                   |  |
|  | - CSS element hiding for promoted search, home feed banners, overlays  |  |
|  | - ytInitialPlayerResponse adPlacements & adSlots stripping            |  |
|  | - Auto-skip video pre-rolls & muting during transient ad detection     |  |
|  +-----------------------------------------------------------------------+  |
|                                   |                                         |
|  +--------------------------------+--------------------------------------+  |
|  | AdBlockStatsRepository (Real-time StateFlow metrics & activity log)    |  |
|  +-----------------------------------------------------------------------+  |
+-----------------------------------------------------------------------------+
```

---

## 2. Content-Blocking & Ad-Prevention Engine

A/F YouTube implements a multi-tier defense inspired by Brave Shields:

1. **Pre-Network Request Interception:**
   - Powered by `WebViewClient.shouldInterceptRequest()` and `ServiceWorkerControllerCompat`.
   - Every network resource requested by YouTube is classified by `ResourceType` (`SCRIPT`, `IMAGE`, `XMLHTTPREQUEST`, `MEDIA`, etc.).
   - Evaluated against active EasyList, EasyPrivacy, and DoubleClick filter rules.
   - Known ad servers (e.g. `*.doubleclick.net`, `*.googleadservices.com`, `pagead2.googlesyndication.com`, `youtube.com/api/stats/ads`) are cancelled before leaving the device by returning an empty `WebResourceResponse`.

2. **Inverted Domain Trie & Token-Bucket Index:**
   - All filter list domain anchors (`||domain^`) are loaded into a reverse suffix trie (`DomainTrie`).
   - Matching happens in $O(\text{domain depth})$ (sub-microsecond execution), preventing any playback lag or buffering.
   - Non-domain network patterns and regexes are indexed into an inverted token-bucket mapping, reducing the rule evaluation search space from $O(N)$ linear scans to $O(M)$ candidate lookups.

3. **Safe Allowlisting Hierarchy:**
   - To guarantee that YouTube accounts, logins, thumbnails, subtitles, and actual video streams never break, vital domains (`*.googlevideo.com`, `*.ytimg.com`, `accounts.google.com`) are prioritized by the allowlist evaluator.

4. **DOM Cosmetic Filtering:**
   - EasyList cosmetic rules (`m.youtube.com##.ad-container`, `ytm-promoted-sparkles-web-renderer`, etc.) are aggregated and injected into the document DOM before page render.
   - Empty banner boxes and promoted video ads are completely collapsed.

5. **YouTube Shields Scriptlet & Anti-Adblock Bypass:**
   - Hooks into `window.ytInitialPlayerResponse` and JSON deserialization to strip `adPlacements` and `adSlots` before YouTube player initialization.
   - Detects any `.ad-showing` or `.ad-interrupting` video states, mutes audio instantly to eliminate audio blasts, fast-forwards the ad stream, and clicks native skip buttons automatically.
   - Aggressively neutralizes YouTube anti-adblock enforcement popups (`ytd-enforcement-message-view-model`), removes backdrop scroll freezes, and auto-resumes video.
   - Integrates with the official SponsorBlock API to auto-skip in-video creator sponsorships, intros, and self-promotions with subtle HUD alerts and haptic feedback.

6. **Flagship Picture-in-Picture & Media Playback:**
   - Native Picture-in-Picture with auto-aspect ratio (16:9 landscape vs 9:16 Shorts) and interactive embedded PiP controls (`Previous`, `Play/Pause`, `Next`).
   - True background listening powered by a dedicated Android `ForegroundService` with low-power lock-screen media notification controls.
   - User-customizable preferred video quality targeting (1080p/4K, 720p, Data Saver, Auto).

---

## 3. Account Support & Google Login

- Embedded WebViews normally trigger Google's `"This browser or app may not be secure"` message because of the `Version/4.0` / `wv` tokens in default User-Agent strings.
- A/F YouTube uses a clean, modern Chrome Mobile User Agent (`Chrome/131.0.0.0 Mobile Safari/537.36`), enabling standard Google account sign-in without credential harvesting.
- Cookies and DOM storage are preserved in local sandboxed storage.

---

## 4. Honest Technical Disclosure & Limitations

As required by professional engineering standards:
- YouTube actively experiments with server-side video ad stitching (injecting ad chunks directly into the video manifest).
- A/F YouTube blocks all identifiable ad servers, trackers, telemetry, promotional banners, and pre-rolls via network interception and scriptlet mutation handlers.
- When server-side stitched ads appear, the scriptlet fast-forwards the player through the segment and auto-skips.
- A/F YouTube respects DRM and does not pirate or redistribute copyrighted content.

---

## 5. Build Instructions

### Prerequisites
- JDK 21+
- Android SDK with API 34+ (Android 14/15) installed

### Building Debug APK
```bash
./gradlew assembleDebug
```
The debug APK will be located at:
`app/build/outputs/apk/debug/app-debug.apk`

### Building Signed Release APK
The project includes a standalone pre-configured release signing keystore (`release.keystore`):
```bash
./gradlew assembleRelease
```
The signed release APK will be located at:
`app/build/outputs/apk/release/app-release.apk`

### Running Unit Tests
```bash
./gradlew test
```

---

## 6. License
Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE) for details.
