# Contributing to RecordExpenses

Thank you for your interest in contributing! Bug reports, regression tests, documentation fixes, and well-scoped PRs are welcome.

## Development Setup

### Requirements
- **JDK 17+** (Gradle toolchain configured for Java 17 bytecode)
- **Android SDK** with `platforms;android-36.1` installed (`minSdk 24`, `compileSdk 36.1`, `targetSdk 36`)
- Configure `ANDROID_HOME` or create a local `local.properties` (`sdk.dir=/path/to/android-sdk`)

```bash
git clone https://github.com/z1010223zero-pixel/RecodeExpenses.git
cd RecodeExpenses
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

## Verification Before Opening a PR

Run unit tests, lint, and debug build locally:

```bash
./gradlew --no-daemon :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

If you have an Android emulator or test device connected and modify Room entities, migrations, OCR, or backup/sync integration:

```bash
./gradlew --no-daemon :app:connectedDebugAndroidTest
```

## Architecture & Coding Guidelines

- **UI Layer**: All screens live in `app/src/main/java/com/example/recordexpenses/ui/<feature>/*Screen.kt` using **Jetpack Compose + Material 3**. Activities and Fragments serve strictly as lifecycle and system-launcher hosts.
- **Async Discipline**: Never introduce raw `new Thread(...)` or `runOnUiThread(...)` in business code. Run background I/O through `ViewModel` + `launchIo` (`ui/ViewModelIo.kt`) or `WorkManager`.
- **Financial Precision**: Persist and aggregate transaction amounts as integer cents (`amountCents: Long`) via `MoneyMath` (`HALF_UP` rounding). Avoid introducing new floating-point `Double` arithmetic in financial paths.
- **Room Schema & Migrations**: Whenever modifying `@Entity` classes, update `AppDatabase` version, add a deterministic `Migration` in `DatabaseProvider`, commit the exported schema JSON under `app/schemas/`, and add both a JVM consistency test (`Migration*Test.kt`) and an instrumentation migration test (`DatabaseMigrationTest.java`).
- **PIN Lock Safety**: Any Activity/Fragment launching an external system activity (gallery picker, SAF file picker, speech recognizer, system settings) **must** call `RecordExpensesApp.suppressNextForegroundLock(context)` beforehand.
- **Secrets & Privacy**: Never commit `*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, real API keys, or personal datasets. Keep backups/credentials aligned with [`SECURITY.md`](SECURITY.md).

## Pull Request Checklist

- Keep changes focused and add JVM unit tests under `app/src/test/` for domain policies, parsers, math, encryption, or Room migrations.
- Update `README.md`, `README_ZH.md`, `CHANGELOG.md`, or `doc/progress.md` when changing user-facing features, schema versions, or release readiness.
