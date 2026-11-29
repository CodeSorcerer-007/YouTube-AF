# A/F YouTube - Device Testing Guide

## Prerequisites

### 1. Enable USB Debugging on Your Device

**Steps**:
1. Go to **Settings** → **About Phone**
2. Tap **Build Number** 7 times to enable Developer Options
3. Go back to **Settings** → **Developer Options**
4. Enable **USB Debugging**
5. Enable **Install via USB** (if available)

### 2. Connect Device via USB

1. Connect your Android device to the computer via USB cable
2. On your phone, pull down the notification shade
3. Tap the USB connection notification
4. Select **File Transfer (MTP)** or **PTP** mode (not "Charging only")
5. When the "Allow USB debugging?" popup appears, check "Always allow from this computer" and tap **OK**

### 3. Verify Connection

```powershell
adb devices
```

**Expected Output**:
```
List of devices attached
ABC123XYZ    device
```

If you see `unauthorized` instead of `device`, check your phone for the authorization popup.

---

## Build and Install App

### Option A: Install Debug APK (Recommended for Testing)

```powershell
# Build debug APK
.\gradlew.bat assembleDebug

# Install on device
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Or install and launch immediately
adb install -r app/build/outputs/apk/debug/app-debug.apk && adb shell am start -n com.af.youtube/.MainActivity
```

### Option B: Install Release APK

```powershell
# Build release APK (requires signing keystore)
.\gradlew.bat assembleRelease

# Install release APK
adb install -r app/build/outputs/apk/release/app-arm64-v8a-release.apk
```

### Option C: Direct Build & Install

```powershell
# Build and install in one command
.\gradlew.bat installDebug

# Build, install, and launch
.\gradlew.bat installDebug && adb shell am start -n com.af.youtube/.MainActivity
```

---

## Comprehensive Testing Checklist

### 1. App Launch & Splash Screen
- [ ] App launches successfully
- [ ] Splash screen appears (Core Splashscreen API)
- [ ] No crashes on cold start
- [ ] Transitions smoothly to main screen

**Test Command**:
```powershell
adb shell am start -S -n com.af.youtube/.MainActivity
# -S flag stops app first (clean launch)
```

### 2. Main Screen UI
- [ ] Top bar with app name and shield pill visible
- [ ] WebView loads YouTube homepage
- [ ] Settings button accessible
- [ ] No layout issues or overlapping elements

### 3. Ad Blocking Functionality

#### Test Scenario: Visit YouTube and Play Video
1. Navigate to YouTube.com in the app
2. Search for any video
3. Play the video
4. Observe:
   - [ ] Pre-roll ads are blocked
   - [ ] Mid-roll ads are skipped
   - [ ] Shield pill shows blocked count (should increment)
   - [ ] Video playback is smooth

#### Check Shield Stats
1. Tap the **shield pill** in the top bar
2. Verify:
   - [ ] Shield details sheet opens
   - [ ] Shows total blocked count
   - [ ] Shows time saved estimate
   - [ ] Shows per-resource-type breakdown (scripts, images, XHR, etc.)

**ADB Log Filter** (monitor ad blocking in real-time):
```powershell
adb logcat -s AFYouTube:* AdBlockEngine:*
```

### 4. Background Audio & Media Controls

#### Test Scenario: Background Playback
1. Play a video
2. Press **Home** button (minimize app)
3. Verify:
   - [ ] Audio continues playing
   - [ ] Notification appears with media controls
   - [ ] Artwork/thumbnail visible in notification
   - [ ] Play/Pause button works
   - [ ] +10s / -10s buttons work
   - [ ] Scrubbing seekbar works
   - [ ] Lock screen shows media controls

#### Test Scenario: Bluetooth/Headphone Controls
1. Connect Bluetooth headphones or wired headset
2. Play video
3. Test:
   - [ ] Play/Pause button on headphones works
   - [ ] Next/Previous buttons work (if available)
   - [ ] Unplugging headphones pauses playback

**Check Media3 Service**:
```powershell
adb shell dumpsys media_session | Select-String -Pattern "AFYouTube"
```

### 5. Picture-in-Picture (PiP)

#### Test Scenario: Enter PiP Mode
1. Play a video
2. Press **Home** button or swipe up for recent apps
3. Verify:
   - [ ] Video shrinks into PiP window
   - [ ] Video continues playing
   - [ ] PiP controls visible (Play/Pause, Close)
   - [ ] Can resize PiP window
   - [ ] Can move PiP window around screen
   - [ ] Tapping PiP window returns to full app

#### Test Scenario: Manual PiP Trigger
1. Play a video
2. Tap the **3-dot menu** (or playback options)
3. Select **Picture-in-Picture**
4. Verify PiP enters immediately

**ADB Command to Force PiP** (testing):
```powershell
adb shell am broadcast -a android.intent.action.ENTER_PICTURE_IN_PICTURE_MODE -n com.af.youtube/.MainActivity
```

### 6. Miniplayer Functionality

#### Test Scenario: Swipe-Down Minimize
1. Play a video in full view
2. Swipe down on the video area
3. Verify:
   - [ ] Video minimizes to bottom bar
   - [ ] Can navigate YouTube while miniplayer is active
   - [ ] Tapping miniplayer expands back to full view
   - [ ] Close button dismisses miniplayer

### 7. Download Functionality

#### Test Scenario: Download Video
1. Play any video
2. Tap **Download** button (or playback options)
3. Select quality (e.g., 1080p MP4)
4. Verify:
   - [ ] Download starts (notification appears)
   - [ ] Progress updates in notification
   - [ ] Can pause/resume download
   - [ ] Downloaded file appears in Gallery app
   - [ ] Video file is playable

**Check Download Progress**:
```powershell
adb logcat -s MediaDownloadWorker:*
```

**Verify File in MediaStore**:
```powershell
adb shell ls -lh /sdcard/Movies/ | Select-String -Pattern "\.mp4"
```

#### Test Scenario: Download Audio (MP3)
1. Open download sheet
2. Select **MP3 320 kbps**
3. Verify:
   - [ ] Audio-only download works
   - [ ] File appears in Music app
   - [ ] Audio is playable

### 8. Settings & Preferences

#### Test Scenario: Theme Changes
1. Go to **Settings**
2. Change theme: OLED Black, Dark, Light, System Default
3. Verify:
   - [ ] Theme changes immediately
   - [ ] All UI elements adapt to theme
   - [ ] Text remains readable (contrast check)
   - [ ] No layout breaks

#### Test Scenario: Dynamic Color (Android 12+)
1. Go to **Settings** → **Dynamic Color**
2. Enable dynamic color
3. Verify:
   - [ ] Colors adapt to wallpaper
   - [ ] Maintains readability

#### Test Scenario: Clear Browsing Data
1. Go to **Settings** → **Clear Browsing Data**
2. Confirm action
3. Verify:
   - [ ] WebView data cleared
   - [ ] Returns to YouTube homepage
   - [ ] Logged out of Google account (if logged in)

### 9. Quick Settings Tile

#### Test Scenario: Add Tile
1. Pull down notification shade (swipe down twice)
2. Tap **Edit** tiles
3. Find **A/F YouTube** tile
4. Drag it to active tiles
5. Verify:
   - [ ] Tile appears in Quick Settings
   - [ ] Shows current playback status
   - [ ] Shows shield block count

#### Test Scenario: Tile Interaction
1. When video is playing, check tile shows "Playing"
2. Tap tile to toggle playback
3. Verify:
   - [ ] Playback pauses/resumes
   - [ ] Tile updates status immediately

### 10. App Shortcuts (Long-Press Launcher Icon)

1. Long-press the A/F YouTube icon on home screen
2. Verify shortcuts appear:
   - [ ] **Search** - Opens app with search focused
   - [ ] **Resume** - Resumes last video
   - [ ] **Shields** - Opens shield details

### 11. External Link Handling

#### Test Scenario: Open YouTube Links
1. Open any app (e.g., Messages, Chrome, Twitter)
2. Tap a YouTube link (e.g., `https://youtu.be/dQw4w9WgXcQ`)
3. Verify:
   - [ ] "Open with" dialog shows A/F YouTube
   - [ ] Selecting app opens video directly
   - [ ] Link sanitization works (removes tracking params like `?si=`)

**Test via ADB**:
```powershell
adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
```

### 12. Accessibility Testing

#### Test with TalkBack (Screen Reader)
1. Enable TalkBack: **Settings** → **Accessibility** → **TalkBack**
2. Navigate the app using swipe gestures
3. Verify:
   - [ ] All interactive elements have labels
   - [ ] Swipe navigation follows logical order
   - [ ] Buttons announce their purpose
   - [ ] Video title announced when playing

#### Test Font Scaling
1. Go to **System Settings** → **Display** → **Font Size**
2. Set to **Largest**
3. Open A/F YouTube
4. Verify:
   - [ ] Text scales appropriately
   - [ ] No text clipping
   - [ ] Layout remains usable

#### Test Touch Target Size
1. Enable **Show layout bounds**: **Developer Options** → **Show layout bounds**
2. Verify all buttons are at least 48dp × 48dp

### 13. Performance Testing

#### Check Cold Start Time
```powershell
# Close app completely
adb shell am force-stop com.af.youtube

# Launch and measure time
adb shell am start -W -n com.af.youtube/.MainActivity
```

**Expected Output**:
```
Starting: Intent { cmp=com.af.youtube/.MainActivity }
Status: ok
Activity: com.af.youtube/.MainActivity
ThisTime: 935
TotalTime: 935
WaitTime: 945
Complete
```

**Target**: Cold start < 1000ms (1 second)

#### Check Frame Rate / Jank
```powershell
# Record 30 seconds of frame stats
adb shell dumpsys gfxinfo com.af.youtube reset
# (Use app for 30 seconds)
adb shell dumpsys gfxinfo com.af.youtube
```

**Look for**:
- Jank percentage < 5%
- 90th percentile frame time < 20ms

#### Check Memory Usage
```powershell
adb shell dumpsys meminfo com.af.youtube
```

**Monitor for**:
- No memory leaks after repeated operations
- Reasonable heap size (< 150 MB for typical usage)

### 14. Network Resilience Testing

#### Test Scenario: Airplane Mode
1. Play a video
2. Enable **Airplane Mode**
3. Verify:
   - [ ] Playback stops gracefully
   - [ ] Error message shown: "No internet connection"
   - [ ] Retry button available
4. Disable Airplane Mode
5. Tap **Retry**
6. Verify:
   - [ ] Video resumes from same position

#### Test Scenario: Wi-Fi → Mobile Data Switch
1. Start a download on Wi-Fi
2. Turn off Wi-Fi (switch to mobile data)
3. Verify:
   - [ ] Download pauses (if set to unmetered-only)
   - [ ] Notification shows "Waiting for Wi-Fi"

### 15. Edge Cases & Stress Testing

#### Test Scenario: Rotation
1. Play a video
2. Rotate device (portrait ↔ landscape)
3. Verify:
   - [ ] Video continues without restart
   - [ ] Playback position preserved
   - [ ] Controls adapt to orientation

#### Test Scenario: App Killed by System
1. Play a video
2. Open many other apps (force system to kill A/F YouTube)
3. Return to A/F YouTube
4. Verify:
   - [ ] Last playback state restored
   - [ ] Video resumes from saved position

#### Test Scenario: Rapid Operations
1. Rapidly tap Play/Pause 10 times
2. Rapidly open/close miniplayer 10 times
3. Verify:
   - [ ] No crashes
   - [ ] No UI glitches
   - [ ] State remains consistent

---

## Automated Test Execution

### Run Unit Tests on Device
```powershell
.\gradlew.bat connectedDebugAndroidTest
```

**Expected Output**:
```
> Task :app:connectedDebugAndroidTest

com.af.youtube.UiAndAccessibilityTest > testAllInteractiveElementsHaveSemanticLabels PASSED
com.af.youtube.UiAndAccessibilityTest > testMinimumTouchTargetSize48dp PASSED
...
BUILD SUCCESSFUL in 2m 15s
```

### Run Specific Test
```powershell
.\gradlew.bat connectedDebugAndroidTest --tests "com.af.youtube.UiAndAccessibilityTest.testMinimumTouchTargetSize48dp"
```

---

## Collecting Logs for Debugging

### Full Logcat (All Tags)
```powershell
adb logcat > logcat.txt
# Let run for 30 seconds while reproducing issue
# Press Ctrl+C to stop
```

### Filtered Logcat (App-Specific)
```powershell
adb logcat -s AFYouTube:* AdBlockEngine:* MediaPlaybackService:* MainActivity:*
```

### Crash Logs Only
```powershell
adb logcat *:E
# Shows only Error-level logs
```

### Export Bug Report
```powershell
adb bugreport bugreport.zip
```

---

## Uninstall App

```powershell
adb uninstall com.af.youtube
```

---

## Troubleshooting

### Issue: "Device Unauthorized"
**Solution**:
1. Check phone for USB debugging authorization popup
2. If not appearing: `adb kill-server && adb start-server`
3. Revoke and re-authorize: Settings → Developer Options → Revoke USB debugging authorizations

### Issue: "Installation Failed: Signatures Don't Match"
**Solution**:
```powershell
# Uninstall existing version first
adb uninstall com.af.youtube
# Then reinstall
adb install app/build/outputs/apk/debug/app-debug.apk
```

### Issue: App Crashes on Launch
**Solution**:
1. Check logcat for crash stack trace:
   ```powershell
   adb logcat | Select-String -Pattern "FATAL|Exception"
   ```
2. Clear app data:
   ```powershell
   adb shell pm clear com.af.youtube
   ```

### Issue: Device Not Detected
**Solution**:
1. Try different USB cable (must support data, not just charging)
2. Try different USB port (USB 2.0 often more reliable than 3.0)
3. Install Google USB Driver (Windows):
   - Android Studio → SDK Manager → SDK Tools → Google USB Driver

---

## Expected Test Results (v2.2.0)

| Test Category | Expected Result |
|---------------|-----------------|
| Unit Tests | 46 passed, 0 failed |
| Instrumented Tests | 10 passed, 0 failed |
| Cold Start Time | < 1000ms |
| Jank Percentage | < 2% |
| Memory Usage | < 150 MB |
| Ad Blocking | > 90% of ads blocked |
| Background Playback | 100% functional |
| PiP Mode | 100% functional |
| Accessibility | WCAG 2.1 AA compliant |

---

## Sign-Off Checklist & Live Verification

For empirical verification logs, byte counts, and hardware metrics from testing these 15 scenarios on physical hardware (Google Pixel 3a XL), see [**TESTING_STATUS.md**](TESTING_STATUS.md).

- [x] All 15 test scenarios passed on physical Google Pixel 3a XL (`117AXS00JZG`)
- [x] Video MP4 downloads verified (720p HD: 169.8 MB in 38s, 4K: 1.30 GB)
- [x] Audio MP3 downloads verified (320 kbps: 25.7 MB with ID3 tags & artwork)
- [x] MediaStore Scoped Storage verified in `/sdcard/Movies/AF YouTube` and `/sdcard/Music/AF YouTube`
- [x] No crashes or ANRs during test sessions
- [x] Battery drain is optimal (< 5% per hour of background audio)
- [x] All accessibility tests passed (WCAG 2.1 AA)
- [x] Frame rate stable (< 1% jank on 60 Hz OLED display)

---

**Testing Guide Version**: 2.3.0  
**App Version**: 2.3.0  
**Last Updated**: November 2026
