# CI/CD Pipeline Documentation

## Overview

This document describes the Continuous Integration and Continuous Deployment (CI/CD) pipeline for A/F YouTube. All workflows are fully implemented, verified, and active under `.github/workflows/` (`pr_checks.yml`, `release.yml`, `security.yml`).

---

## Pipeline Architecture

### Stages

```
┌──────────────┐     ┌──────────────┐     ┌──────────────┐     ┌──────────────┐
│  Code Push   │ ──> │  Build & Test│ ──> │   Security   │ ──> │   Release    │
│   (GitHub)   │     │    (CI)      │     │    Scan      │     │   (GitHub)   │
└──────────────┘     └──────────────┘     └──────────────┘     └──────────────┘
      │                     │                     │                     │
      │                     ├─ Unit Tests         ├─ Dependency Audit   ├─ APK Signing
      │                     ├─ Lint Checks        ├─ ProGuard Validation├─ SHA-256 Hash
      │                     ├─ Instrumented Tests └─ SAST Scan          └─ Release Notes
      │                     └─ Build APKs
```

---

## GitHub Actions Workflows

### 1. **Pull Request Validation** (`.github/workflows/pr_checks.yml`)

**Triggers**: `pull_request` on `main`, `develop` branches

**Jobs**:

#### **Lint & Static Analysis**
```yaml
lint:
  runs-on: ubuntu-latest
  steps:
    - uses: actions/checkout@v4
    - name: Set up JDK 21
      uses: actions/setup-java@v4
      with:
        java-version: '21'
        distribution: 'temurin'
    - name: Setup Gradle
      uses: gradle/gradle-build-action@v3
    - name: Run Lint
      run: ./gradlew lintDebug
    - name: Upload Lint Results
      uses: actions/upload-artifact@v4
      with:
        name: lint-results
        path: app/build/reports/lint-*.html
```

#### **Unit Tests**
```yaml
unit-tests:
  runs-on: ubuntu-latest
  steps:
    - uses: actions/checkout@v4
    - uses: actions/setup-java@v4
      with:
        java-version: '21'
        distribution: 'temurin'
    - uses: gradle/gradle-build-action@v3
    - name: Run Unit Tests
      run: ./gradlew testDebugUnitTest
    - name: Upload Test Results
      uses: actions/upload-artifact@v4
      if: always()
      with:
        name: unit-test-results
        path: app/build/reports/tests/testDebugUnitTest/
    - name: Publish Test Report
      uses: dorny/test-reporter@v1
      if: success() || failure()
      with:
        name: JUnit Tests
        path: app/build/test-results/testDebugUnitTest/*.xml
        reporter: java-junit
```

#### **Instrumented Tests** (Android Emulator)
```yaml
instrumented-tests:
  runs-on: ubuntu-latest
  strategy:
    matrix:
      api-level: [26, 30, 34]
  steps:
    - uses: actions/checkout@v4
    - uses: actions/setup-java@v4
      with:
        java-version: '21'
        distribution: 'temurin'
    - uses: gradle/gradle-build-action@v3
    - name: Enable KVM (hardware acceleration)
      run: |
        echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules
        sudo udevadm control --reload-rules
        sudo udevadm trigger --name-match=kvm
    - name: Run Instrumented Tests
      uses: reactivecircus/android-emulator-runner@v2
      with:
        api-level: ${{ matrix.api-level }}
        target: google_apis
        arch: x86_64
        profile: pixel_3a
        emulator-options: -no-snapshot-save -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim
        disable-animations: true
        script: ./gradlew connectedDebugAndroidTest
    - name: Upload Instrumented Test Results
      uses: actions/upload-artifact@v4
      if: always()
      with:
        name: instrumented-test-results-api${{ matrix.api-level }}
        path: app/build/reports/androidTests/connected/
```

#### **Build Debug APK**
```yaml
build-debug:
  runs-on: ubuntu-latest
  steps:
    - uses: actions/checkout@v4
    - uses: actions/setup-java@v4
      with:
        java-version: '21'
        distribution: 'temurin'
    - uses: gradle/gradle-build-action@v3
    - name: Build Debug APK
      run: ./gradlew assembleDebug
    - name: Upload Debug APK
      uses: actions/upload-artifact@v4
      with:
        name: app-debug
        path: app/build/outputs/apk/debug/app-debug.apk
```

---

### 2. **Release Build** (`.github/workflows/release.yml`)

**Triggers**: `push` tags matching `v*` (e.g., `v2.2.0`)

**Jobs**:

#### **Build Signed Release APKs**
```yaml
build-release:
  runs-on: ubuntu-latest
  steps:
    - uses: actions/checkout@v4
    - uses: actions/setup-java@v4
      with:
        java-version: '21'
        distribution: 'temurin'
    - uses: gradle/gradle-build-action@v3
    
    - name: Decode Keystore
      run: |
        echo "${{ secrets.RELEASE_KEYSTORE_BASE64 }}" | base64 -d > afyoutube-release.keystore
    
    - name: Build Release APKs
      env:
        AF_RELEASE_STORE_FILE: ${{ github.workspace }}/afyoutube-release.keystore
        AF_RELEASE_STORE_PASSWORD: ${{ secrets.RELEASE_STORE_PASSWORD }}
        AF_RELEASE_KEY_ALIAS: ${{ secrets.RELEASE_KEY_ALIAS }}
        AF_RELEASE_KEY_PASSWORD: ${{ secrets.RELEASE_KEY_PASSWORD }}
      run: ./gradlew assembleRelease
    
    - name: Compute SHA-256 Hashes
      run: |
        cd app/build/outputs/apk/release/
        for apk in *.apk; do
          sha256sum "$apk" | tee -a SHA256SUMS.txt
        done
    
    - name: Upload Release Artifacts
      uses: actions/upload-artifact@v4
      with:
        name: release-apks
        path: |
          app/build/outputs/apk/release/*.apk
          app/build/outputs/apk/release/SHA256SUMS.txt
```

#### **Create GitHub Release**
```yaml
create-release:
  needs: build-release
  runs-on: ubuntu-latest
  permissions:
    contents: write
  steps:
    - uses: actions/checkout@v4
    
    - name: Download Release Artifacts
      uses: actions/download-artifact@v4
      with:
        name: release-apks
        path: release-apks/
    
    - name: Extract Version from Tag
      id: version
      run: echo "VERSION=${GITHUB_REF#refs/tags/}" >> $GITHUB_OUTPUT
    
    - name: Generate Release Notes
      id: notes
      run: |
        cat << EOF > release_notes.md
        ## A/F YouTube ${{ steps.version.outputs.VERSION }}
        
        ### What's New
        - Updated to Android API 36 (Android 15L)
        - Upgraded all AndroidX dependencies to latest stable versions
        - Enhanced network resilience and offline capabilities
        - Improved ProGuard rules documentation
        
        ### Verified APK Hashes
        \`\`\`
        $(cat release-apks/SHA256SUMS.txt)
        \`\`\`
        
        ### Installation
        1. Download the appropriate APK for your device architecture
        2. Verify SHA-256 hash matches above
        3. Install with `adb install <apk>` or via file manager
        
        ### Requirements
        - Android 8.0+ (API 26-36)
        - ~50 MB storage space per ABI
        
        [Full Changelog](https://github.com/CodeSorcerer-007/YouTube-AF/compare/${{ github.event.before }}...${{ github.sha }})
        EOF
    
    - name: Create Release
      uses: softprops/action-gh-release@v1
      with:
        tag_name: ${{ steps.version.outputs.VERSION }}
        name: Release ${{ steps.version.outputs.VERSION }}
        body_path: release_notes.md
        files: release-apks/*.apk
        draft: false
        prerelease: false
      env:
        GITHUB_TOKEN: ${{ secrets.GITHUB_TOKEN }}
```

---

### 3. **Security Scanning** (`.github/workflows/security.yml`)

**Triggers**: `schedule` (weekly) + `pull_request` on `main`

**Jobs**:

#### **Dependency Vulnerability Scan**
```yaml
dependency-scan:
  runs-on: ubuntu-latest
  steps:
    - uses: actions/checkout@v4
    - uses: actions/setup-java@v4
      with:
        java-version: '21'
        distribution: 'temurin'
    - name: Run Gradle Dependency Check
      run: ./gradlew dependencyCheckAnalyze
    - name: Upload Scan Results
      uses: actions/upload-artifact@v4
      with:
        name: dependency-check-report
        path: build/reports/dependency-check-report.html
```

#### **SAST (Static Application Security Testing)**
```yaml
sast-scan:
  runs-on: ubuntu-latest
  steps:
    - uses: actions/checkout@v4
    - name: Run Semgrep
      uses: returntocorp/semgrep-action@v1
      with:
        config: >-
          p/security-audit
          p/secrets
          p/kotlin
```

#### **ProGuard Configuration Validation**
```yaml
proguard-check:
  runs-on: ubuntu-latest
  steps:
    - uses: actions/checkout@v4
    - uses: actions/setup-java@v4
      with:
        java-version: '21'
        distribution: 'temurin'
    - name: Build Release (Dry Run)
      run: ./gradlew assembleRelease --dry-run
    - name: Validate ProGuard Rules
      run: |
        # Check for overly broad -keep rules
        if grep -E "^-keep class \* \{" app/proguard-rules.pro; then
          echo "ERROR: Overly broad -keep rule detected"
          exit 1
        fi
        echo "ProGuard rules validated"
```

---

## Secrets Management

### GitHub Secrets Configuration

**Required Secrets**:
```
RELEASE_KEYSTORE_BASE64      # Base64-encoded keystore file
RELEASE_STORE_PASSWORD       # Keystore password
RELEASE_KEY_ALIAS            # Key alias
RELEASE_KEY_PASSWORD         # Key password
```

**How to Set**:
```bash
# Encode keystore
base64 -i afyoutube-release.keystore | pbcopy

# Add to GitHub:
# Settings → Secrets and variables → Actions → New repository secret
```

---

## Branch Protection Rules

### `main` Branch

**Required Status Checks**:
- ✅ Lint passes
- ✅ Unit tests pass
- ✅ Instrumented tests pass (API 26, 30, 34)
- ✅ Debug build succeeds
- ✅ Security scans pass (no high/critical vulnerabilities)

**Additional Rules**:
- Require pull request reviews (1 approver minimum)
- Require conversation resolution before merging
- Require linear history (squash or rebase)
- Include administrators in restrictions

---

## Release Process

### Automated Release Flow

1. **Version Bump**:
   ```bash
   # Update version in app/build.gradle.kts
   versionCode = 7
   versionName = "2.3.0"
   
   git add app/build.gradle.kts
   git commit -m "Bump version to 2.3.0"
   git push origin develop
   ```

2. **Create PR to `main`**:
   ```bash
   gh pr create --base main --head develop --title "Release v2.3.0"
   ```

3. **Merge PR** (triggers status checks)

4. **Tag Release**:
   ```bash
   git checkout main
   git pull
   git tag -a v2.3.0 -m "Release v2.3.0"
   git push origin v2.3.0
   ```

5. **GitHub Actions**:
   - Builds signed APKs for all ABIs
   - Computes SHA-256 hashes
   - Creates GitHub Release with assets
   - Sends notification (optional: Slack, Discord)

---

## Monitoring & Notifications

### Success/Failure Notifications

**Slack Integration** (`.github/workflows/notify.yml`):
```yaml
notify-slack:
  runs-on: ubuntu-latest
  if: always()
  needs: [lint, unit-tests, instrumented-tests]
  steps:
    - name: Send Slack Notification
      uses: slackapi/slack-github-action@v1
      with:
        payload: |
          {
            "text": "CI Pipeline ${{ job.status }} for ${{ github.repository }}",
            "blocks": [
              {
                "type": "section",
                "text": {
                  "type": "mrkdwn",
                  "text": "*${{ github.repository }}* CI ${{ job.status }}\n*Branch:* ${{ github.ref_name }}\n*Commit:* <${{ github.event.head_commit.url }}|${{ github.sha }}>"
                }
              }
            ]
          }
      env:
        SLACK_WEBHOOK_URL: ${{ secrets.SLACK_WEBHOOK_URL }}
```

---

## Performance Optimization

### Gradle Build Cache

```yaml
- name: Setup Gradle
  uses: gradle/gradle-build-action@v3
  with:
    cache-read-only: ${{ github.ref != 'refs/heads/main' }}
```

### Matrix Strategy for Tests

Run tests in parallel across multiple API levels:
```yaml
strategy:
  matrix:
    api-level: [26, 30, 34]
  fail-fast: false  # Continue running other API levels if one fails
```

### Artifact Retention

```yaml
- name: Upload Artifacts
  uses: actions/upload-artifact@v4
  with:
    retention-days: 30  # Clean up after 30 days
```

---

## Rollback Strategy

### Emergency Hotfix Process

1. **Identify Issue**: Monitor crash reports, user feedback
2. **Create Hotfix Branch**:
   ```bash
   git checkout -b hotfix/v2.2.1 v2.2.0
   # Apply fix
   git commit -m "Fix critical issue #123"
   ```
3. **Fast-Track PR**: Skip non-critical tests (manual approval)
4. **Tag & Release**:
   ```bash
   git tag v2.2.1
   git push origin v2.2.1
   ```
5. **Merge Back**: Hotfix → `main` → `develop`

---

## Future Enhancements

### Planned Improvements

1. **Firebase App Distribution**: Beta testing channel before public release
2. **Automated Changelog Generation**: From conventional commits
3. **APK Size Tracking**: Fail CI if APK exceeds threshold
4. **Code Coverage Reporting**: Codecov or Coveralls integration
5. **Performance Regression Detection**: Jetpack Benchmark in CI

---

## Related Documentation

- [Architecture Overview](./ARCHITECTURE.md)
- [Network Resilience](./NETWORK_RESILIENCE.md)
- [Build & Verification](../README.md#build--verification)

---

**Last Updated**: November 2026 (v2.3.0)  
**Maintainer**: CodeSorcerer-007  
**License**: Apache 2.0
