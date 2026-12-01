# CI/CD Pipeline

A/F YouTube uses three GitHub Actions workflows under `.github/workflows/`.

## 1. PR Validation (`.github/workflows/pr_checks.yml`)
Triggered on pull requests to `main` and `develop`:
- **`lint`**: Runs `./gradlew lintDebug` and uploads `app/build/reports/lint-*.html`.
- **`unit-tests`**: Runs `./gradlew testDebugUnitTest`, uploads HTML reports, and publishes JUnit XML results from `app/build/test-results/testDebugUnitTest/*.xml`.
- **`instrumented-tests`**: Runs `./gradlew connectedDebugAndroidTest` on `x86_64` `google_apis` emulators across API levels `26`, `30`, and `34` with KVM acceleration.
- **`build-debug`**: Runs `./gradlew assembleDebug` and uploads `app/build/outputs/apk/debug/*.apk`.

## 2. Security Scanning (`.github/workflows/security.yml`)
Triggered on pushes/PRs to `main` and `develop`, plus a weekly Sunday cron:
- **`dependency-audit`**: Runs `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` and uploads `dependencies.txt`.
- **`proguard-validation`**: Runs `./gradlew assembleRelease` to verify R8 minification and mapping generation.
- **`codeql-analysis`**: Runs GitHub CodeQL (`java-kotlin`) over `./gradlew assembleDebug`.

## 3. Release Build (`.github/workflows/release.yml`)
Triggered on `v*` tag pushes or manual `workflow_dispatch`:
- Decodes `secrets.RELEASE_KEYSTORE_BASE64` when configured (`HAS_PROD_KEYSTORE=true`); otherwise falls back to an ephemeral CI keystore so build verification still succeeds without overwriting signed releases.
- Runs `./gradlew assembleRelease` to produce per-ABI (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) and `universal` APKs plus `SHA256SUMS.txt`.
- Publishes the GitHub Release via `softprops/action-gh-release@v2` when `HAS_PROD_KEYSTORE == 'true'`.

### Repository Secrets for Automated Release Publishing
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`
