<div align="center">

![RecordExpenses](docs/assets/social-preview.png)

# RecordExpenses (`v1.3.0-rc13`)

**Privacy-First Android Personal Finance & Light Journal — Jetpack Compose M3, Room v10 Integer Cents, On-Device Chinese Receipt OCR, Tink Streaming AEAD Backup & BYOC WebDAV/S3 Cloud Sync**

[![Android CI](https://github.com/z1010223zero-pixel/RecodeExpenses/actions/workflows/android-ci.yml/badge.svg)](https://github.com/z1010223zero-pixel/RecodeExpenses/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/z1010223zero-pixel/RecodeExpenses?include_prereleases&color=blueviolet)](https://github.com/z1010223zero-pixel/RecodeExpenses/releases)
[![Stars](https://img.shields.io/github/stars/z1010223zero-pixel/RecodeExpenses?style=flat&color=gold)](https://github.com/z1010223zero-pixel/RecodeExpenses/stargazers)
[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?logo=android&logoColor=white)](app/build.gradle)
[![Kotlin 2.2 · Compose M3](https://img.shields.io/badge/Kotlin-2.2%20%C2%B7%20Compose%20M3-7F52FF?logo=kotlin&logoColor=white)](app/build.gradle)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

**English** · [简体中文](README_ZH.md) · [Release Guide](RELEASE.md) · [Changelog](CHANGELOG.md) · [Release Readiness](doc/release-readiness.md) · [Agent Guide](AGENT_GUIDE.md)

</div>

---

> **Fast daily expense tracking paired with a calm timeline journal — no mandatory account, no proprietary backend, integer-cents Room persistence, Tink streaming encryption, and BYOC cloud sync you own.**
> Current build **`1.3.0-rc13`** (`versionCode = 15`, Room Schema **v10**) is an open release candidate for internal and early-adopter testing; see [Release Readiness](doc/release-readiness.md) for verified scope and remaining GA checks.

**RC6 data integrity check:** In Settings, locate invalid receipt and journal references by date, category and ID. Restore a missing file from the same cloud record, choose a replacement or confirm removing one reference. Edits propagate at the next sync. Keep originals after a partial backup and export again after repair.

**Changing storage:** S3 key rotation preserves the baseline at the same endpoint, bucket and path. If keys changed before upgrading, supply only the former Access Key ID, never the secret. Before moving an archive, remember its baseline in the check dialog, stay in Settings, change and save the configuration, then scan again and confirm inheritance. Link as independent data only for disjoint collections to avoid duplicates.

## Why RecordExpenses?

Most personal finance apps either lock your ledger behind a proprietary cloud subscription or feel heavy when you just want to record lunch in 5 seconds and jot down a quick memory at night. `RecordExpenses` solves both in a single native Android codebase:

- **Offline-First & Ownership-First**: Your books live locally in Room SQLite (`amountCents` integer cents). Export clean CSVs, create Tink `REBK0002` encrypted `.rebk` archives, or sync across devices using **your own** Jianguoyun / WebDAV / S3-compatible bucket (`.sync-v1`).
- **5–8 Second Fast Entry + Light Journal**: Rounded numeric keypad, recent categories surfaced first, instant Undo Snackbar, inter-ledger transfers, 7-day recycle bin, monthly budgets, and a built-in mood & photo timeline journal (`Discover`).

---

## Feature Showcase

<div align="center">

![RecordExpenses v1.3.0-rc13 Feature Showcase — Monthly Details & Budgets, Fast Entry & Receipt OCR, Charts, Mood Calendar & Cloud Sync](docs/assets/feature-showcase.png)

*Three core pillars in Jetpack Compose Material 3: monthly cashflow & budget tracking, multi-modal entry (custom keypad, on-device Chinese receipt OCR, voice, AI), and analytics + light journal + encrypted backup/sync.*

</div>

---

## Architecture

<div align="center">

![RecordExpenses v1.3.0-rc13 System Architecture — Jetpack Compose M3 UI, ViewModel & Pure Domain Policies, Room v10 & Android Keystore, ML Kit / Tink / BYOC Sync](docs/assets/architecture-overview.png)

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

## Quick Start

### Option A — Install Pre-Built APK

1. Check [GitHub Releases](https://github.com/z1010223zero-pixel/RecodeExpenses/releases) for published builds and matching checksums. The example uses RC6 filenames; if unavailable, build from source using Option B.
2. Verify the SHA-256 checksum and APK signature before installing:
   ```bash
   sha256sum -c SHA256SUMS.txt --ignore-missing
   apksigner verify --verbose --print-certs RecordExpenses-v1.3.0-rc13-release.apk
   ```
3. Install on Android 7.0+ (API 24–36). Note that the debug package uses the `.debug` applicationId suffix so it installs alongside the release package without sharing data.

### Option B — Build from Source

Requires **JDK 17+** and **Android SDK Platform `36.1`** (`ANDROID_HOME` set, or `sdk.dir=...` in `local.properties`).

```bash
git clone https://github.com/z1010223zero-pixel/RecodeExpenses.git
cd RecodeExpenses

# Run lint & all 52 JVM unit test suites (297 tests)
./gradlew --no-daemon :app:lintDebug :app:testDebugUnitTest

# Build Debug APK, signed/unsigned Release APK & Release AAB
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:bundleRelease

# Run Android instrumentation tests (requires connected device or emulator)
./gradlew --no-daemon :app:connectedDebugAndroidTest
```

### Option C — Configure Release Signing

Place `keystore.properties` and your `.jks` in the repo root (both gitignored) or pass `ANDROID_KEYSTORE_PATH` / `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD` environment variables. Full instructions & GitHub Actions Secrets setup are in **[`RELEASE.md`](RELEASE.md)**.

---

## Upgrading from Earlier Versions

1. **Export a ZIP backup first** on every device running an older build (`< 1.3.0-rc2`) and keep it safe. Upgrading runs Room `MIGRATION_8_9`, converting legacy `Double` amounts to integer cents (`HALF_UP` decimal rounding) while keeping transaction IDs and receipt links. **Do not downgrade** after upgrading.
2. **Designate one primary device**: verify your ledger, configure a strong backup passphrase (≥12 characters, stored offline separately from backup files), export an encrypted `.rebk` backup, and run the initial bidirectional cloud sync (`.sync-v1`, auto-sync is off by default).
3. **Secondary devices start from an empty ledger**: configure the exact same passphrase, endpoint, and path, then run **Pull Only** first. Devices with independent imported histories do not share record UUIDs and merging them directly can create duplicates — never wipe your only copy.
4. Changing your passphrase does not re-encrypt older cloud files; when rotating passphrases, keep the old passphrase and switch to a new remote path. Plaintext CSV is for data exchange only, not secure archival.

---

## Privacy, Data Boundaries & Known Limitations

- **Pre-Release Candidate Scope (`1.3.0-rc13`)**: Intended for internal/early-adopter testing; not yet cleared for commercial paid distribution. See [Release Readiness](doc/release-readiness.md) for full test evidence.
- **ML Kit & Optional Network Services**: Receipt OCR uses the bundled Chinese ML Kit model; images and extracted text are processed locally, while Google ML Kit SDK may transmit usage and performance metrics per [ML Kit Terms](https://developers.google.com/ml-kit/terms) — therefore this app should **not** be described as 100% network-silent. Optional AI parsing, system speech recognition, and WebDAV/S3 sync only connect when explicitly configured and triggered. Settings provides storage paths, network disclosures, and a system Clear Data entry.
- **Backup Scope & Limits**: Local `.rebk` (`REBK0002`) enforces 512 MiB decompressed total, 8 MiB per text entry, and 4,096 entries; cloud `.sync-v1` still uses the RC2 archive format (32 MiB compressed / 64 MiB decompressed cap). Backups exclude budgets, reminders, recycle bin, unused empty ledgers, custom category definitions, and app settings. The local Room database is not SQLCipher-encrypted.
- **Pending GA Validation**: Multi-version physical device coverage (Android 7/13/15/16) including `1.3.0-rc11` → `rc13` in-place upgrades, tilted/glare real-world receipt OCR, near-512 MiB low-storage backup recovery, and live WebDAV/S3 strong-ETag conditional-write (`If-Match` / `If-None-Match`) verification remain on the GA checklist. Some secondary UI/CSV/statistics interfaces still pass `Double` wrappers over the integer-cents database.

---

## Verification & Quality

- **JVM Unit Tests (`:app:testDebugUnitTest` — 52 suites / 310 tests passing)**: Covers pure `domain/*Policy` rules, `Pbkdf2Sha256` RFC 8018 compatibility, `MoneyMath` cents arithmetic, `AmountExpression`, `AccountChoices`, `RepeatEntry`, `AssetOverview` (including target-balance calibration), `SpendingReport`, `LedgerMonth`, `EntrySelection`, `StatsRepository` bucket counts / multi-period comparisons & drill-down sorting, `BudgetPolicy`, `AppUpdatePolicy`, `PaymentNotificationPolicy` deduplication, `CsvExpenseParser` / `CsvRetryEngine` / `DataTransferManager` import/export & retry, `Migration5To6Test`–`Migration9To10Test` schema & migration integrity, `ArchiveIO` / `BackupCipher` / `StreamingBackupTest` / `BackupSyncResilienceTest` / Google Drive durable backup state & ledger rename sync tests, and `LedgerAndDayRangeTest`.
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
        ├── test/                              # 52 JVM unit test suites (297 tests)
        └── androidTest/                       # 4 Android instrumentation suites
```

</details>

---

## Roadmap

- [x] **v1.0.0 – v1.1.0**: PRD V1/V1.5/V2 closure, `ViewModel + launchIo` async consolidation, full Jetpack Compose M3 migration, salted PBKDF2 PIN lock & `FLAG_SECURE`
- [x] **v1.2.0**: Per-ledger monthly budgets, All-Ledgers view, historical chart navigator & donut chart, 7-column mood calendar, 7-column CSV scoped export, 4×1 AppWidget, R8 + Android 15/16 Edge-to-Edge, initial WebDAV/S3 sync
- [x] **v1.3.0-rc1 – rc13**: Keystore AES-GCM `CredentialStore`, Room v10 `amountCents` + `asset_openings` + `sync_checkpoint`, ledger calendar & monthly spending report, cross-month search, repeat entry, annual/monthly bill & charts trend-count/multi-period comparison/drill-down sorting, narrow-screen header & calculator expression & chart X-axis polish, asset balance calibration & single-line opening subtitle & account history, searchable custom account picker, `+/-` calculation keypad with draft persistence, payment-notification dedupe & CSV 3-pass ledger resolution & sync ledger rename handling, draft-gated release & before/after emulator acceptance workflow, fail-closed in-app GitHub Releases updater, on-device ML Kit Chinese receipt OCR, Tink `REBK0002` streaming encryption (512 MiB), Android 7 PBKDF2 fallback, CI & open-source standardization
- [ ] **v1.3.0 GA**: Multi-version physical device regression (Android 7–16), real-world glare/tilted receipt OCR & low-storage 512 MiB recovery drills, live WebDAV/S3 strong-ETag & conditional-write matrix, per-item conflict picker & tombstone GC, and store privacy policy publication

## Star & Support

If **RecordExpenses** helps you track your finances privately or learn modern Jetpack Compose + Room + Tink Android architecture, consider giving this repo a **Star ⭐**!

Questions, bug reports, or ideas? Open an [Issue](https://github.com/z1010223zero-pixel/RecodeExpenses/issues), join [Discussions](https://github.com/z1010223zero-pixel/RecodeExpenses/discussions), or submit a [Pull Request](CONTRIBUTING.md).

## License

MIT — see [LICENSE](LICENSE).

### 资产与升级

使用同包名、同签名的新版 APK 覆盖安装，保留应用数据。Room 9 → 10 新增 asset_openings 表，不重写历史账单。首次打开「我的」或导出完整备份时，应用从旧版私有文件 bee-data.json 中读取蜜蜂账本的期初余额。已有期初余额时跳过导入，原始文件保留。净资产按人民币分计算，未指定账户的收支及转入款归入默认账户。

换机或清除数据前，请先用新版导出加密完整备份并妥善保存口令。新版完整备份包含 assets-v1.json，恢复遇到同名账本期初余额冲突时会取消本次恢复。旧版备份和 CSV 不含期初余额；新版完整备份（`assets-v1.json`）及 WebDAV/S3 多设备云同步均已包含期初余额。Android 12+ 系统直连换机（D2D）会迁移本地账本数据库与附件，但会按 `data_extraction_rules.xml` 排除 `secure_prefs.xml`，新机上需重新设置 PIN 与云同步凭据。请勿降级或卸载后再安装。

### Google Drive 每日快照

在设置中先保存备份口令，再开启 Google Drive 每日加密备份。正式签名和包名必须与 Google Cloud 的 Android OAuth 客户端匹配，需 Google Play 服务与 Drive API。授权范围仅为 drive.file。应用会在「我的云端硬盘」创建「记账助手 · 每日加密备份」私有目录。仅在用户主动启用该功能时，应用才会通过 Google Play Services Auth 申请 `drive.file` 授权并与 Google Drive API 通信；未启用时不发起任何 Google 网络请求。

WorkManager 每 6 小时检查一次本地日期，首次运行即备份，每个自然日生成一份。系统休眠、后台限制可能推迟执行。手动「立即新增备份」另存新版本。导出后先解密校验，上传采用新建文件，逐份核对所有权、共享状态、目录和 SHA-256 后才移除本机队列副本。失败保留密文，后续任务补传。暂停不会清空队列或删除历史。请关注上次成功时间和云盘空间，不要共享或删除目标目录。

恢复前先保存现状。下载所需日期的 .rebk，使用当时的口令在空白环境验证。现有「合并恢复」会与本机数据合并，不能把已有账本直接回滚到某天。请分开保存历次口令。
