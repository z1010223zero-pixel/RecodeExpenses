<div align="center">

# RecordExpenses · 记账助手

**An offline Android expense tracker that syncs to your own storage.**

**English** · [简体中文](README_ZH.md) · Android 7.0+ · [MIT](LICENSE) · [Changelog](CHANGELOG.md)

**[Download signed APK · RC14 preview](https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc14/RecordExpenses-v1.3.0-rc14-release.apk)** · [SHA-256](https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc14/SHA256SUMS.txt) · [All releases](https://github.com/z1010223zero-pixel/RecodeExpenses/releases)

</div>

No sign-up required. Lunch costs 25.80, with a 3.00 coupon and a 0.25 packaging fee. Type `25.8 − 3 + 0.25` on the keypad and save **23.05** as one entry.

<p align="center">
  <img src="docs/assets/app/03-cand-home-light.png" width="31%" alt="Monthly balance">
  <img src="docs/assets/app/04-cand-calc-expr.png" width="31%" alt="Calculate a payment">
  <img src="docs/assets/app/09-cand-charts.png" width="31%" alt="Spending trends">
</p>

RC13 emulator screenshots with sample transactions. The app interface shown is in Chinese.

> **This is a pre-release.** Export a backup before upgrading. If Android reports a signature conflict, stop and keep the existing installation. [Known limitations](doc/release-readiness.md)

> **Public Preview (`v1.3.0-rc14`)** — Current pre-release **`v1.3.0-rc14`** (`versionCode = 16`, 54 suites / 318 JVM unit tests passing, `:app:lintDebug` 0 errors) adds history-backed quick-note suggestions and replaces all legacy Android date/time/month/year dialogs with unified Material 3 bottom sheets. Commercial GA checks remain open (multi-version real-device upgrades and live WebDAV/S3 strong-ETag conditional-write tests). Use for personal/early-adopter testing only and always keep an exported backup. See [Release Readiness](doc/release-readiness.md).

## From a receipt to a reconciled balance

- **Catch up on yesterday.** Pick a date in the calendar or repeat a similar entry with a long press. Chinese receipt recognition runs on device.
- **Review the month.** Find peak spending days, then drill into categories. Transfers stay out of income and expenses.
- **Reconcile without inventing income.** With 35.05 spent and 1,000 left, balance calibration calculates an opening balance of 1,035.05.

<p align="center">
  <img src="docs/assets/app/07-cand-calendar.png" width="31%" alt="Daily entries">
  <img src="docs/assets/app/06-cand-monthly-report.png" width="31%" alt="Monthly report">
  <img src="docs/assets/app/10d-cand-asset-calibrated.png" width="31%" alt="Reconcile a balance">
</p>

[See dark theme](docs/assets/app/11-cand-home-dark.png) · [Report a bug](https://github.com/z1010223zero-pixel/RecodeExpenses/issues/new/choose) · [Discuss](https://github.com/z1010223zero-pixel/RecodeExpenses/discussions) · [Contribute](CONTRIBUTING.md)

## Where does my data go?

Entries live on your device. Export CSV for analysis or create an encrypted `.rebk` backup with a passphrase. For multiple devices, opt into WebDAV or S3-compatible sync. Google Drive snapshots are a separate backup option. Sync is not a backup. Review the data boundaries below before enabling cloud or AI features.

<details>
<summary><strong>Installation, upgrades, sync and privacy limits</strong></summary>

### Option A — Install Pre-Built APK

1. Download the signed APK and matching SHA256SUMS.txt above. You do not need the debug APK or AAB.
2. Verify the SHA-256 checksum and APK signature before installing:
   ```bash
   sha256sum -c SHA256SUMS.txt --ignore-missing
   apksigner verify --verbose --print-certs RecordExpenses-v1.3.0-rc14-release.apk
   ```
3. Install on Android 7.0+ (API 24–36). Note that the debug package uses the `.debug` applicationId suffix so it installs alongside the release package without sharing data.

## Upgrading from Earlier Versions

1. **Export a ZIP backup first** on every device running an older build (`< 1.3.0-rc2`) and keep it safe. Upgrading runs Room `MIGRATION_8_9`, converting legacy `Double` amounts to integer cents (`HALF_UP` decimal rounding) while keeping transaction IDs and receipt links. **Do not downgrade** after upgrading.
2. **Designate one primary device**: verify your ledger, configure a strong backup passphrase (≥12 characters, stored offline separately from backup files), export an encrypted `.rebk` backup, and run the initial bidirectional cloud sync (`.sync-v1`, auto-sync is off by default).
3. **Secondary devices start from an empty ledger**: configure the exact same passphrase, endpoint, and path, then run **Pull Only** first. Devices with independent imported histories do not share record UUIDs and merging them directly can create duplicates — never wipe your only copy.
4. Changing your passphrase does not re-encrypt older cloud files; when rotating passphrases, keep the old passphrase and switch to a new remote path. Plaintext CSV is for data exchange only, not secure archival.

---

## Privacy, Data Boundaries & Known Limitations

- **Pre-Release Candidate Scope (`1.3.0-rc14`)**: Intended for internal/early-adopter testing; not yet cleared for commercial paid distribution. See [Release Readiness](doc/release-readiness.md) for full test evidence.
- **ML Kit & Optional Network Services**: Receipt OCR uses the bundled Chinese ML Kit model; images and extracted text are processed locally, while Google ML Kit SDK may transmit usage and performance metrics per [ML Kit Terms](https://developers.google.com/ml-kit/terms) — therefore this app should **not** be described as 100% network-silent. Optional AI parsing, system speech recognition, and WebDAV/S3 sync only connect when explicitly configured and triggered. Settings provides storage paths, network disclosures, and a system Clear Data entry.
- **Backup Scope & Limits**: Local `.rebk` (`REBK0002`) enforces 512 MiB decompressed total, 8 MiB per text entry, and 4,096 entries; cloud `.sync-v1` still uses the RC2 archive format (32 MiB compressed / 64 MiB decompressed cap). Backups exclude budgets, reminders, recycle bin, unused empty ledgers, custom category definitions, and app settings. The local Room database is not SQLCipher-encrypted.
- **Pending GA Validation**: Multi-version physical device coverage (Android 7/13/15/16) including `1.3.0-rc13` → `rc14` in-place upgrades, tilted/glare real-world receipt OCR, near-512 MiB low-storage backup recovery, and live WebDAV/S3 strong-ETag conditional-write (`If-Match` / `If-None-Match`) verification remain on the GA checklist. Some secondary UI/CSV/statistics interfaces still pass `Double` wrappers over the integer-cents database.

---

**data integrity check:** In Settings, locate invalid receipt and journal references by date, category and ID. Restore a missing file from the same cloud record, choose a replacement or confirm removing one reference. Edits propagate at the next sync. Keep originals after a partial backup and export again after repair.

**Changing storage:** S3 key rotation preserves the baseline at the same endpoint, bucket and path. If keys changed before upgrading, supply only the former Access Key ID, never the secret. Before moving an archive, remember its baseline in the check dialog, stay in Settings, change and save the configuration, then scan again and confirm inheritance. Link as independent data only for disjoint collections to avoid duplicates.

### Account balances and device migration

Upgrade in place with the same package and signing certificate. Room 9 to 10 adds `asset_openings` without rewriting transactions. Opening the profile or exporting a full backup imports legacy BeeCount opening balances from private `bee-data.json` only if no openings exist. The source is kept. Net assets use integer cents; transactions without an account and incoming transfers count toward the default account.

Before changing devices, export an encrypted backup and keep its passphrase separately. Current full backups include `assets-v1.json`; conflicting opening balances in a ledger of the same name cancel restoration. Older backups and CSV lack opening balances. WebDAV/S3 sync includes them. Android 12+ device transfer excludes `secure_prefs.xml`, so set up your PIN and sync credentials again. Do not downgrade or uninstall to upgrade.

### Optional Google Drive snapshots

Set a backup passphrase before enabling Drive. Google Play services and the Drive API are required; the Android OAuth client must match the package and certificate. This feature requests `drive.file` access on opt-in and creates a private backup folder in My Drive.

WorkManager checks the local date every six hours. The first run creates a backup, then one per day as scheduling allows. Manual backups create additional files. The app checks decryption before upload and verifies ownership, sharing, folder and SHA-256 before removing a queued copy. Failed uploads remain encrypted for retry. Pausing retains the queue and history. Check available space and the last successful backup; do not share or delete the folder.

Back up current data first. Test the selected snapshot in an empty environment using its original passphrase. Merge restore combines records; it does not roll your ledger back to a previous date.

</details>

<details>
<summary><strong>Developer guide: build, architecture, testing and roadmap</strong></summary>

[Release guide](RELEASE.md) · [Agent guide](AGENT_GUIDE.md) · [Security](SECURITY.md)

### Option B — Build from Source

Requires **JDK 17+** and **Android SDK Platform `36.1`** (`ANDROID_HOME` set, or `sdk.dir=...` in `local.properties`).

```bash
git clone https://github.com/z1010223zero-pixel/RecodeExpenses.git
cd RecodeExpenses

# Run lint & all 54 JVM unit test suites (318 tests)
./gradlew --no-daemon :app:lintDebug :app:testDebugUnitTest

# Build Debug APK, signed/unsigned Release APK & Release AAB
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:bundleRelease

# Run Android instrumentation tests (requires connected device or emulator)
./gradlew --no-daemon :app:connectedDebugAndroidTest
```

### Option C — Configure Release Signing

Place `keystore.properties` and your `.jks` in the repo root (both gitignored) or pass `ANDROID_KEYSTORE_PATH` / `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD` environment variables. Full instructions & GitHub Actions Secrets setup are in **[`RELEASE.md`](RELEASE.md)**.

---

## Architecture

<div align="center">

![RecordExpenses v1.3.0-rc14 System Architecture — Jetpack Compose M3 UI, ViewModel & Pure Domain Policies, Room v10 & Android Keystore, ML Kit / Tink / BYOC Sync](docs/assets/architecture-overview.png)

*Layered single-module architecture (`Java 17 + Kotlin 2.2.21`): `Activity/Fragment` lifecycle hosts, Compose M3 screens, `ViewModel (launchIo)` + testable pure `domain/*Policy` rules, Room v10 integer-cents storage, and `CredentialStore` Keystore AES-GCM.*

</div>

```mermaid
flowchart LR
    UI["Jetpack Compose M3 UI\n(Details · Charts · Discover · Mine · Record · 4x1 Widget)"] --> VM["ViewModels & UseCases\n(launchIo · RecordTransactionUseCase)"]
    VM --> DOM["Pure Domain Policies\n(MoneyMath · BudgetPolicy · ReceiptOcrPolicy · PinLockPolicy · CloudSyncPolicy)"]
    VM --> REPO["Repositories & Sync/Transfer\n(Expense · Journal · Reminder · DataTransferManager · BackupArchiveManager)"]

    REPO --> DB[("Room v10 SQLite\namountCents · sync_checkpoint")]
    REPO --> KS["Android Keystore AES-GCM\n(CredentialStore · secure_prefs)"]

    REPO -.->|On-Device| OCR["ML Kit Chinese OCR\n(ReceiptRecognizer)"]
    REPO -.->|Local .rebk| TINK["Tink AesGcmHkdfStreaming\n(REBK0002 · 512 MiB cap)"]
    REPO -.->|Optional BYOC .sync-v1| CLOUD["WebDAV / S3 (SigV4)\n(CloudSyncManager · Worker)"]
```

---

## Headline Features

| Area | Capabilities |
| :--- | :--- |
| **Fast Entry & Integer-Cents Precision** | Expense, income, and inter-ledger transfers (`type = 2`, strictly excluded from income/expense totals); rounded numeric keypad, historical date/time backfilling, `＋ Record Another` continuous entry, instant top `Undo` Snackbar, payment accounts (`WeChat / Alipay / Bank Card / Cash`), recent categories first, history-based category suggestions, comma-separated `#tags`, up to 9 receipt images, and `MoneyMath` / Room `amountCents` (`HALF_UP`) integer-cents persistence & SQL aggregation. |
| **Smart Entry (On-Device OCR / Voice / AI / Pay Notice)** | **Chinese Receipt OCR** via bundled ML Kit (`ReceiptRecognizer` + `ReceiptDialog`) with EXIF correction & 4MP downsampling — extracts merchant, payment channel, category, and paid total into a reviewable draft (never auto-saves). **Voice Entry** (`VoiceEntryPolicy`: Chinese spoken numerals up to 亿), **OpenAI-Compatible AI** (`AiEntryPolicy` + `AiChatClient`), and experimental **Payment Notification Listener** (`PaymentNotificationListenerService` with 60s dedup). |
| **Details, Monthly Budgets & Recycle Bin** | Single-ledger or **All Ledgers Summary** (`ALL_LEDGERS_ID = -1L`) switcher with unique ledger names, rename & safe target-migrating delete; edge double-swipe month switching, amount privacy mask, per-ledger **Monthly Budget** bar (`BudgetPolicy`: remaining budget, daily allowance, `<80%` / `≥80%` / `≥100%` alerts), real-time filtering by category/note/account/`#tag`, tap for quick amount edit or long-press full edit/detail/delete, 7-day JSON-snapshot Recycle Bin (restores transfers, tags, accounts & receipt links), and Monthly / Yearly Bills. |
| **Charts & Anomaly Detection** | Free historical **Week / Month / Year** period navigation (`◀ Prev · Current · Next ▶`), MPAndroidChart donut category breakdown + progress-bar rankings, gradient trend line charts, period-over-period comparison, **Top 5 High-Spend Days**, and **1.8× 30-day category anomaly alerts** (`AnomalyPolicy`). |
| **Discover Light Journal & Mood Calendar** | Three views (**All / Inspiration chat stream / Diary by date**), 5 selectable mood pills (`😊 / 😌 / 🤩 / 😴 / 😟`), inline photo+text publishing, expandable **7-column Month/Week Calendar Grid** with mood emoji & `📷` badges, tap any card for same-day income/expense summary + edit/delete, full-screen image preview with retry, and escaped `LIKE` search. |
| **Encrypted Backups & CSV Transfer** | **Scoped CSV Export** (`ExportCsvScopeDialog`: this month / this year / all time × active or all ledgers, 7 columns), **Smart CSV Import** (5/6/7-column UTF-8 & GBK with multiline quoted fields, SHA-256 duplicate-file fingerprint warning, dry-run preview, single-transaction batch insert, batch & single-row inline retry, error report export). **Local `.rebk` (`REBK0002`)** uses PBKDF2-HMAC-SHA256 (600k rounds) + Tink `AesGcmHkdfStreaming` (512 MiB decompressed cap, backward-compatible with `REBK0001` & legacy ZIP). |
| **BYOC Cloud Sync (WebDAV / S3)** | Zero-SDK **Jianguoyun / Custom WebDAV** (`MKCOL`/`PUT`/`GET`) and **S3-Compatible** (AWS SigV4, Path-Style & opt-in **Virtual-Hosted-Style**) encrypted bidirectional sync (`.sync-v1`). Uses persistent UUIDs, `SyncMerge` three-way merge, common-ancestor summaries, and tombstones; stops automatic merge on concurrent dual-device edits for explicit local/cloud choice. Local credentials protected via Keystore AES-GCM (`CredentialStore`). |
| **Security Lock, Reminders & 4×1 Widget** | Salted PBKDF2-HMAC-SHA256 PIN lock (`PinLockPolicy` + RFC 8018 `Pbkdf2Sha256` fallback for Android 7.0/7.1, legacy hash auto-upgrade, exponential backoff lockout, single-flight unlock guard), `ProcessLifecycleOwner` + `ACTION_SCREEN_ON` lock gate, system-picker exemption, `FLAG_SECURE` recents shielding, daily & recurring reminders (monthly day / every N days with missed-day catch-up), and **4×1 Quick Record AppWidget** (`QuickRecordWidgetProvider`). |

---

## Verification & Quality

- **JVM Unit Tests (`:app:testDebugUnitTest` — 54 suites / 318 tests passing)**: Covers pure `domain/*Policy` rules (including `NoteSuggestionPolicy` and `DatePickerPolicy`), `Pbkdf2Sha256` RFC 8018 compatibility, `MoneyMath` cents arithmetic, `AmountExpression`, `AccountChoices`, `RepeatEntry`, `AssetOverview` (including target-balance calibration), `SpendingReport`, `LedgerMonth`, `EntrySelection`, `StatsRepository` bucket counts / multi-period comparisons & drill-down sorting, `BudgetPolicy`, `AppUpdatePolicy`, `PaymentNotificationPolicy` deduplication, `CsvExpenseParser` / `CsvRetryEngine` / `DataTransferManager` import/export & retry, `Migration5To6Test`–`Migration9To10Test` schema & migration integrity, `ArchiveIO` / `BackupCipher` / `StreamingBackupTest` / `BackupSyncResilienceTest` / Google Drive durable backup state & ledger rename sync tests, and `LedgerAndDayRangeTest`.
- **Instrumentation Tests (`:app:connectedDebugAndroidTest` — 4 suites)**: `DatabaseMigrationTest` (`1→10` Room migration chain), `CommercialReadinessTest`, `ReceiptRecognitionTest`, and `SyncIntegrationTest`.
- **GitHub Actions Workflows**:
  - [`android-ci.yml`](.github/workflows/android-ci.yml) runs `:app:testDebugUnitTest :app:assembleDebug` on every `push` (`main`, `ai-team/**`) and `pull_request`, uploading test reports and Debug APKs.
  - [`android-migration-test.yml`](.github/workflows/android-migration-test.yml) runs unit tests, `:app:lintDebug`, `:app:assembleRelease`, and emulator instrumentation tests on PRs.
  - [`release.yml`](.github/workflows/release.yml) runs tagged (`v*`) builds and optional GitHub Secrets signing/publishing.

<details>
<summary><strong>Repository Layout</strong></summary>

```text
.
├── README.md                                  # English overview (this file)
├── README_ZH.md                               # 简体中文完整文档
├── RELEASE.md                                 # APK / AAB signing & release guide
├── CHANGELOG.md                               # Bilingual version history
├── SECURITY.md                                # Security architecture & private reporting
├── CONTRIBUTING.md                            # Contribution & testing guidelines
├── CODE_OF_CONDUCT.md                         # Contributor Covenant v2.1
├── AGENT_GUIDE.md                             # Developer & agent architecture baseline
├── REVIEW_FIXES.md                            # Historical code review & UI upgrade log
├── doc/                                       # PRD, progress milestones, release readiness
├── docs/assets/                               # Social preview, feature showcase & architecture diagrams
├── .github/                                   # CI, migration emulator checks, release workflow, Dependabot & templates
└── app/
    ├── build.gradle                           # AGP 8.13.2, Compose M3, Tink, ML Kit, R8 & signing config
    ├── proguard-rules.pro                     # R8 keep rules (Room, MPAndroidChart, WorkManager, Widget)
    ├── schemas/                               # Exported Room schema JSONs (v6–v10)
    └── src/
        ├── main/java/com/example/recordexpenses/
        │   ├── RecordExpensesApp.kt           # Application entry & ProcessLifecycleOwner PIN lock gate
        │   ├── AppContainer.kt                # Dependency wiring
        │   ├── domain/                        # Pure testable policies (MoneyMath, Budget, OCR, Sync, PIN, Voice, AI)
        │   ├── data/                          # RoomTransactionStore
        │   ├── database/                      # AppDatabase (v10) & DatabaseProvider (1→10 migrations)
        │   ├── dao/ & model/                  # Room DAOs & Entities
        │   ├── sync/                          # CloudStorageClient (WebDAV/S3), CloudSyncManager, SyncMerge, Worker
        │   ├── notify/                        # DailyReminderWorker, CycleReminderWorker, PaymentNotificationListener
        │   ├── widget/                        # 4×1 QuickRecordWidgetProvider
        │   └── ui/                            # 100% Jetpack Compose M3 screens & ViewModels
        ├── test/                              # 54 JVM unit test suites (318 tests)
        └── androidTest/                       # 4 Android instrumentation suites
```

</details>

---

## Roadmap

- [x] **v1.0.0 – v1.1.0**: PRD V1/V1.5/V2 closure, `ViewModel + launchIo` async consolidation, full Jetpack Compose M3 migration, salted PBKDF2 PIN lock & `FLAG_SECURE`
- [x] **v1.2.0**: Per-ledger monthly budgets, All-Ledgers view, historical chart navigator & donut chart, 7-column mood calendar, 7-column CSV scoped export, 4×1 AppWidget, R8 + Android 15/16 Edge-to-Edge, initial WebDAV/S3 sync
- [x] **v1.3.0-rc1 – rc14**: Keystore AES-GCM `CredentialStore`, Room v10 `amountCents` + `asset_openings` + `sync_checkpoint`, ledger calendar & monthly spending report, cross-month search, repeat entry, history-backed quick-note suggestions, unified M3 `MonthPickerSheet` / `YearPickerSheet` / `DateTimePickerSheet` (legacy view pickers eradicated), annual/monthly bill & charts trend-count/multi-period comparison/drill-down sorting, narrow-screen header & calculator expression & chart X-axis polish, asset balance calibration & single-line opening subtitle & account history, searchable custom account picker, `+/-` calculation keypad with draft persistence, payment-notification dedupe & CSV 3-pass ledger resolution & sync ledger rename handling, draft-gated release & before/after emulator acceptance workflow, fail-closed in-app GitHub Releases updater, on-device ML Kit Chinese receipt OCR, Tink `REBK0002` streaming encryption (512 MiB), Android 7 PBKDF2 fallback, CI & open-source standardization
- [ ] **v1.3.0 GA**: Multi-version physical device regression (Android 7–16), real-world glare/tilted receipt OCR & low-storage 512 MiB recovery drills, live WebDAV/S3 strong-ETag & conditional-write matrix, per-item conflict picker & tombstone GC, and store privacy policy publication

</details>

## Star & Support

If **RecordExpenses** helps you track your finances privately or learn modern Jetpack Compose + Room + Tink Android architecture, consider giving this repo a **Star ⭐**!

Questions, bug reports, or ideas? Open an [Issue](https://github.com/z1010223zero-pixel/RecodeExpenses/issues), join [Discussions](https://github.com/z1010223zero-pixel/RecodeExpenses/discussions), or submit a [Pull Request](CONTRIBUTING.md).

## License

MIT — see [LICENSE](LICENSE).
