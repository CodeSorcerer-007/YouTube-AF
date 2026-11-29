# Build Instructions for A/F YouTube v2.3.0

## Prerequisites

### Required Software

1. **Android Studio** (latest stable)
   - Download: https://developer.android.com/studio
   - Or IntelliJ IDEA with Android plugin

2. **JDK 21** (Temurin/Eclipse or Oracle)
   - Verify: `java -version` should show 21.x.x
   - Download: https://adoptium.net/

3. **Android SDK** (via Android Studio SDK Manager)
   - **SDK Platform**: Android 14.0 (API 34) - **REQUIRED**
   - **Build Tools**: 34.0.0 - **REQUIRED**
   - **Command Line Tools**: latest

4. **Git** (for version control)

### Recommended Tools

- **Gradle**: Wrapper included (gradlew.bat), no manual install needed
- **Device/Emulator**: For instrumented testing (API 26-34 recommended)

---

## Setup Steps

### 1. Clone Repository

```bash
git clone https://github.com/CodeSorcerer-007/YouTube-AF.git
cd YouTube-AF
```

### 2. Install Android SDK 34 (If Missing)

#### Via Android Studio GUI:
1. Open **Android Studio** → **Tools** → **SDK Manager**
2. Navigate to **SDK Platforms** tab
3. Check **Android 14.0 (API 34)**
4. Click **Apply** and wait for download

#### Via Command Line:
```bash
# Windows
%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager "platforms;android-34"
%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager "build-tools;34.0.0"

# Linux/Mac
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "platforms;android-34"
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "build-tools;34.0.0"
```

### 3. Configure Signing (For Release Builds)

#### Option A: Use Existing Keystore

Create `local.properties` in project root:
```properties
af.release.storeFile=C:\\path\\to\\afyoutube-release.keystore
af.release.storePassword=YOUR_KEYSTORE_PASSWORD
af.release.keyAlias=YOUR_KEY_ALIAS
af.release.keyPassword=YOUR_KEY_PASSWORD
```

#### Option B: Generate New Keystore

```bash
keytool -genkey -v \
  -keystore afyoutube-release.keystore \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -alias afyoutube

# Windows: Use `keytool.exe` from JDK bin folder
```

Then create `local.properties` with new keystore path.

#### Option C: Skip Signing (Debug Only)

Skip `local.properties` - debug builds use debug keystore automatically.

#### Option D: GitHub Actions Secrets (For Automated Releases)

Encode your release keystore to Base64:
```bash
# Linux/macOS
base64 -w 0 afyoutube-release.keystore

# Windows PowerShell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("afyoutube-release.keystore"))
```
In your GitHub repository, navigate to **Settings → Secrets and variables → Actions** and add:
- `RELEASE_KEYSTORE_BASE64`: The base64 output string
- `RELEASE_KEYSTORE_PASSWORD`: Keystore password
- `RELEASE_KEY_ALIAS`: Keystore alias (e.g. `afyoutube`)
- `RELEASE_KEY_PASSWORD`: Key password

*Note*: If repository secrets are not yet configured, the release workflow automatically provisions an ephemeral release keystore so CI runs never fail.

---

## Build Commands

### Full Clean Build

```powershell
# Windows
.\gradlew.bat clean assembleDebug

# Linux/Mac
./gradlew clean assembleDebug
```

**Output**: `app/build/outputs/apk/debug/app-debug.apk`

### Release Build (Signed APKs)

```powershell
# Requires local.properties with signing config
.\gradlew.bat assembleRelease
```

**Output** (5 APK variants):
- `app/build/outputs/apk/release/app-armeabi-v7a-release.apk` (~48 MB)
- `app/build/outputs/apk/release/app-arm64-v8a-release.apk` (~54 MB)
- `app/build/outputs/apk/release/app-x86-release.apk` (~52 MB)
- `app/build/outputs/apk/release/app-x86_64-release.apk` (~56 MB)
- `app/build/outputs/apk/release/app-universal-release.apk` (~193 MB)

**Recommendation**: Use `arm64-v8a` for modern devices (2019+), `armeabi-v7a` for older devices.

### Generate SHA-256 Checksums

```powershell
# Windows PowerShell
cd app\build\outputs\apk\release
Get-FileHash *.apk -Algorithm SHA256 | Format-Table Hash, Path

# Linux/Mac
cd app/build/outputs/apk/release
sha256sum *.apk > checksums.txt
```

---

## Testing

### Unit Tests (Fast, No Device Required)

```powershell
.\gradlew.bat testDebugUnitTest
```

**Coverage**: 46 tests across 11 test classes
- AdBlock engine (DomainTrie, UrlPatternMatcher, FilterParser)
- Download manager (FormatSelector, Worker)
- Playback (PlaybackManager)
- UI (MainViewModel)
- Utilities (YouTubeUrlSanitizer)

**Reports**: `app/build/reports/tests/testDebugUnitTest/index.html`

### Integration Tests (Requires Device/Emulator)

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

**Prerequisites**:
- Connected Android device (USB debugging enabled) OR
- Running Android Emulator (API 26-34 recommended)

**Coverage**: 15 integration tests
- AdBlock: Filter loading → Rule evaluation → Blocking decisions
- Room Database: CRUD, Flow reactivity, transactions
- MediaService: PlaybackManager ↔ MediaPlaybackService coordination

**Reports**: `app/build/reports/androidTests/connected/index.html`

### Lint Checks

```powershell
.\gradlew.bat lintDebug
```

**Expected**: 0 errors, 0 warnings (all dependencies at latest stable)

**Reports**: `app/build/reports/lint-results-debug.html`

---

## Troubleshooting

### Error: "Failed to find target android-34"

**Cause**: Android SDK 34 not installed

**Solution**:
```bash
# Install via Android Studio SDK Manager (see Setup Step 2)
# OR via command line:
sdkmanager "platforms;android-34"
```

### Error: "Failed to find Build Tools revision 34.0.0"

**Cause**: Build Tools 34.0.0 not installed

**Solution**:
```bash
sdkmanager "build-tools;34.0.0"
```

### Error: "Execution failed for task ':app:kspDebugKotlin'"

**Cause**: Room code generation failed (usually due to syntax error in DAO)

**Solution**:
1. Check `DownloadDao.kt` for SQL syntax errors
2. Rebuild project: `.\gradlew.bat clean`
3. Verify KSP plugin version matches Kotlin version in `build.gradle.kts`

### Error: "Could not resolve com.google.devtools.ksp:..."

**Cause**: KSP plugin version mismatch or offline mode

**Solution**:
```bash
# Remove --offline flag and retry
.\gradlew.bat assembleDebug
```

### Build Succeeds But APK Won't Install

**Cause**: ABI mismatch (e.g., arm64-v8a APK on armeabi-v7a device)

**Solution**:
- Use `universal` APK (works on all devices, largest size)
- OR build specific ABI: `.\gradlew.bat assembleDebug -Pandroid.injected.build.abi=armeabi-v7a`

### Tests Fail with "No connected devices"

**Cause**: Device/emulator not detected by ADB

**Solution**:
```bash
# Check device connection
adb devices

# If empty, reconnect device or restart emulator
# Then retry: .\gradlew.bat connectedDebugAndroidTest
```

---

## Verifying Room Database Integration

### 1. Check KSP Generated Files

After successful build:
```
app/build/generated/ksp/debug/kotlin/com/af/youtube/download/db/
├── DownloadDao_Impl.kt
└── DownloadDatabase_Impl.kt
```

**If missing**: Room code generation failed (see troubleshooting)

### 2. Inspect Database on Device

```bash
# Install debug APK
adb install app/build/outputs/apk/debug/app-debug.apk

# Launch app and perform download (or enqueue one)

# Pull database file
adb exec-out run-as com.af.youtube cat databases/af_downloads.db > af_downloads.db

# Inspect with sqlite3
sqlite3 af_downloads.db
> .tables
> SELECT * FROM downloads;
```

Expected: `downloads` table with columns matching `DownloadEntity.kt`

---

## CI/CD Setup (Optional)

### For GitHub Actions

1. **Generate Keystore** (if not exists):
   ```bash
   keytool -genkey -v -keystore afyoutube-release.keystore -keyalg RSA -keysize 2048 -validity 10000 -alias afyoutube
   ```

2. **Encode Keystore to Base64**:
   ```bash
   # Linux/Mac
   base64 -w 0 afyoutube-release.keystore > keystore.base64

   # Windows PowerShell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("afyoutube-release.keystore")) | Out-File keystore.base64
   ```

3. **Add GitHub Secrets** (Settings → Secrets → Actions):
   - `RELEASE_KEYSTORE_BASE64`: Contents of `keystore.base64`
   - `RELEASE_KEYSTORE_PASSWORD`: Your keystore password
   - `RELEASE_KEY_ALIAS`: Your key alias
   - `RELEASE_KEY_PASSWORD`: Your key password

4. **Enable GitHub Actions**:
   - Settings → Actions → General → "Allow all actions"

5. **Test Workflows**:
   - Create PR → Verify `.github/workflows/pr_checks.yml` runs
   - Push tag `v2.3.0` → Verify `.github/workflows/release.yml` creates release

See `docs/CI_CD.md` for detailed workflow documentation.

---

## Development Workflow

### Recommended IDE Setup

1. **Android Studio**:
   - Open project → Wait for Gradle sync
   - Build → Make Project (Ctrl+F9)
   - Run → Select device → app (Shift+F10)

2. **IntelliJ IDEA**:
   - Install Android plugin
   - Same workflow as Android Studio

### Quick Iteration Loop

```bash
# 1. Make code changes
# 2. Run unit tests (fast feedback)
.\gradlew.bat testDebugUnitTest --tests "*YourTestClass*"

# 3. Build debug APK
.\gradlew.bat assembleDebug

# 4. Install to device
adb install -r app\build\outputs\apk\debug\app-debug.apk

# 5. Launch app
adb shell am start -n com.af.youtube/.MainActivity
```

### Pre-Commit Checklist

- [ ] Unit tests pass: `.\gradlew.bat testDebugUnitTest`
- [ ] Lint clean: `.\gradlew.bat lintDebug`
- [ ] Code formatted (Ctrl+Alt+L in Android Studio)
- [ ] No hardcoded secrets (check `git diff`)

---

## Performance Profiling

### APK Size Analysis

```powershell
.\gradlew.bat assembleRelease
cd app\build\outputs\apk\release

# Inspect APK contents
unzip -l app-arm64-v8a-release.apk

# Or use Android Studio APK Analyzer:
# Build → Analyze APK → Select app-arm64-v8a-release.apk
```

### Method Count (DEX Analysis)

```powershell
.\gradlew.bat assembleRelease

# Count methods
dexdump app\build\intermediates\dex\release\*.dex | findstr "method_ids_size"
```

**Limit**: 64K methods per DEX (multidex enabled in `build.gradle.kts`)

### Build Time Optimization

```properties
# Add to gradle.properties
org.gradle.daemon=true
org.gradle.parallel=true
org.gradle.caching=true
org.gradle.configureondemand=true
kotlin.incremental=true
```

Expected build times (Ryzen 5 / 16GB RAM):
- Clean build: ~60 seconds
- Incremental build: ~10 seconds

---

## Deployment Checklist

### Pre-Release

- [ ] Update `versionCode` and `versionName` in `app/build.gradle.kts`
- [ ] Update `CHANGELOG.md` with release notes
- [ ] Update README.md badges (version, download links)
- [ ] Run full test suite: `.\gradlew.bat test connectedAndroidTest`
- [ ] Run lint: `.\gradlew.bat lintRelease`
- [ ] Build release APKs: `.\gradlew.bat assembleRelease`
- [ ] Generate SHA-256 hashes
- [ ] Test APK on physical device (Pixel 3a XL or similar)

### Release

- [ ] Commit and push: `git commit -am "Release v2.3.0" && git push`
- [ ] Create git tag: `git tag v2.3.0 && git push origin v2.3.0`
- [ ] GitHub Actions creates release (if CI/CD configured)
- [ ] Manual release: Upload APKs + SHA-256 files to GitHub Releases
- [ ] Update release notes on GitHub

### Post-Release

- [ ] Monitor crash reports (if analytics enabled)
- [ ] Check GitHub Issues for user feedback
- [ ] Update documentation if needed

---

## Additional Resources

- **Contributing Guide**: `CONTRIBUTING.md`
- **Testing Status & Report**: `TESTING_STATUS.md`
- **Architecture**: `docs/ARCHITECTURE.md`
- **CI/CD**: `docs/CI_CD.md`
- **Accessibility**: `docs/ACCESSIBILITY.md`
- **Network Resilience**: `docs/NETWORK_RESILIENCE.md`
- **Changelog**: `CHANGELOG.md`
- **License**: `LICENSE` (Apache 2.0)

---

**Last Updated**: November 2026  
**Version**: 2.3.0  
**Build**: 7
