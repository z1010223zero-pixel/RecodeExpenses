# Release Guide

This guide covers building, signing, verifying, and publishing Android APK and App Bundle (AAB) releases for `RecordExpenses`.

## Build Artifacts

Generated outputs (relative to repository root, excluded from git):

- Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (uses `.debug` `applicationIdSuffix`)
- Signed Release APK: `app/build/outputs/apk/release/app-release.apk`
- Signed Android App Bundle: `app/build/outputs/bundle/release/app-release.aab`

## Build & Verification Commands

Linux / macOS (use `.\gradlew.bat` on Windows PowerShell):

```bash
./gradlew --no-daemon :app:lintDebug :app:testDebugUnitTest
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:bundleRelease
./gradlew --no-daemon :app:connectedDebugAndroidTest
```

Notes:
- `assembleRelease` produces an R8-minified, resource-shrunk universal APK bundling the on-device ML Kit Chinese model and native libraries.
- `bundleRelease` produces an AAB for store distribution (cannot be sideloaded directly as an APK).
- `connectedDebugAndroidTest` requires a connected Android device or emulator.

## Environment Requirements

- **JDK 17+**
- **Android SDK Platform `36.1`** installed (`compileSdk 36.1` / `targetSdk 36` / `minSdk 24`)
- `ANDROID_HOME` configured, or `local.properties` containing `sdk.dir=/path/to/android-sdk`

## Release Signing Configuration

[`app/build.gradle`](app/build.gradle) supports two signing sources for `signingConfigs.release` (never committed to git):

### 1. Local `keystore.properties` (Recommended for Local Releases)

Create `keystore.properties` in the repository root alongside `recordexpenses-release.jks` (`chmod 600` on both):

```properties
storeFile=recordexpenses-release.jks
storePassword=<your-store-password>
keyAlias=recordexpenses
keyPassword=<your-key-password>
```

### 2. Environment Variables / GitHub Actions Secrets (CI Releases)

When `keystore.properties` is absent, Gradle reads all four environment variables if set:

- `ANDROID_KEYSTORE_PATH` — path to the decoded `.jks` file (in CI, decoded from `ANDROID_KEYSTORE_BASE64`)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

[`.github/workflows/release.yml`](.github/workflows/release.yml) automatically uses these four GitHub Repository Secrets when tagging `v*` releases.

## Verifying Artifacts Before Publishing

```bash
# Verify APK v2/v3 signature and inspect signing certificate SHA-256
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk

# Verify AAB JAR signature
jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab

# Generate & verify SHA256SUMS.txt
sha256sum RecordExpenses-v*.apk RecordExpenses-v*.aab > SHA256SUMS.txt
sha256sum -c SHA256SUMS.txt
```

## Security & Upgrade Continuity

- **Never commit** `*.jks`, `*.keystore`, `keystore.properties`, or `local.properties` (all excluded in [`.gitignore`](.gitignore)).
- **Back up your keystore offline**: Android enforces signing certificate continuity for in-place upgrades. Changing `applicationId` or losing the release keystore breaks direct upgrades for existing users.
- If neither `keystore.properties` nor signing env vars are configured, Gradle outputs `app-release-unsigned.apk`, which cannot be installed directly on Android devices.
