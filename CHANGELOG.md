# RecordExpenses Changelog

## v1.3.0-rc6 · 2026-12-19

### English

- Added per-image diagnostics, cloud recovery, replacement and confirmed removal in Settings. Backup results now survive configuration changes.
- Migrate only the exact legacy S3 checkpoint, atomically retiring it. Moving archives requires explicit confirmation and UUID checks. Expired recycle-bin entries no longer block ledger merges.

### 中文

- 设置新增数据完整性检查，支持定位附件、云端恢复、重新选图和确认移除单个失效引用。备份统计由 ViewModel 保存。
- 仅自动迁移精确匹配的旧 S3 基线，同事务清除旧行。跨配置继承需确认并校验云端 UUID。账本合并前先清理过期回收站记录。

## v1.3.0-rc5 · 2026-12-19

### English

- Recover missing attachments from the same verified remote row or stop sync. Warn about skipped image references in local backups.
- Preserve S3 sync identities through access key rotation and migrate RC4 checkpoints. WebDAV remains account-specific.
- Migrate recycled ledger references atomically. The merge confirmation now includes permanent removal of recycled transfers between the merged ledgers.

### 中文

- 同步仅从对应云端记录补回缺图，无法确认时停止；本地整包备份明确提示跳过的图片引用数量。
- S3 轮换密钥时保留同步身份，兼容 RC4 同步基线；WebDAV 继续按账号隔离。
- 合并账本时在同一事务迁移回收站，确认框明确提示永久清理两账本之间的互转记录（包括回收站）。

## v1.3.0-rc4 · 2026-12-18

### English

- **Android 7 PIN Lock Compatibility & Concurrency Guard (`#8`, `6796241`)**:
  - Extracted shared RFC 8018 `Pbkdf2Sha256` helper (`SecretKeyFactory` with automatic `NoSuchAlgorithmException` fallback to pure-JCA `HmacSHA256` for Android 7.0/7.1 API 24–25) reused by both `PinLockPolicy` and `BackupCipher`.
  - Added `verifying` UI state in `LockScreen` and single-flight `PinVerifyGuard` + `finishOnce` protection in `LockActivity` to eliminate double-tap failure counting and concurrent `finish()` races.
- **Backup & Cloud Sync Resilience (`#9`, `7e40e9e`)**:
  - Added deterministic `resolveExpenseTimestamp` fallback (`exp.date` → positive `createdAt` → `0L`) across `BackupArchiveManager` and `SyncBook`.
  - Gracefully degraded missing/invalid transfer target ledgers (`type == 2`) without aborting whole-DB backup/sync while preserving valid transfers.
  - Safely skipped legacy `content://` and missing/unreadable local images during export while keeping strict validation on restore.
- **Ledger Name Uniqueness, Rename & Safe Delete/Migrate UI (`#10`, `10287cf`)**:
  - Enforced trimmed case-insensitive ledger name uniqueness (`LOWER(TRIM(name))`) in `LedgerDao` and `ExpenseRepository.createLedger` / `renameLedger`.
  - Added `deleteLedger(id, targetLedgerId)` protecting default/last ledgers and migrating expenses/transfers in a single transaction, plus Rename & Delete/Migrate dialogs in `LedgerManageScreen`.
- **S3 Virtual-Hosted-Style & SigV4 Support (`#11` Part 1, `7e40e9e`)**:
  - Added opt-in `useVirtualHostedStyle` (`<bucket>.<host>`) URL resolution and AWS SigV4 canonical host/URI signing across `CloudSyncPolicy`, `CloudStorageClient`, `ProfileStore`, and `SettingsScreen` (retaining Path-Style as the default).
- **Day-Range `BETWEEN` Boundary Fix (`#13`, `10287cf`)**:
  - Unified `ExpenseRepository.createDayRange(Date)` returning `[00:00:00.000, 23:59:59.999]` across `DiscoverViewModel`, `QuickRecordWidgetProvider`, and `RecordViewModel` (including 30-day anomaly window upper bound).
- **CI, Release Workflow & Dependency Hygiene (`#12`, `e8f879e`, PRs `#18`–`#22`, `#24`)**:
  - Added `adb wait-for-device` + `sys.boot_completed` + `pm path android` readiness polling to `android-migration-test.yml`, split Release/Debug steps in `release.yml`, grouped/bounded `dependabot.yml`, and expanded JVM tests to **27 suites / 181 tests**.

### 中文

- **Android 7 PIN 锁兼容降级与并发防抖（`#8`，`6796241`）**：
  - 抽离共享 RFC 8018 `Pbkdf2Sha256` 派生工具（优先 `SecretKeyFactory`，在 Android 7.0/7.1 API 24–25 缺算法时自动降级纯 JCA `HmacSHA256`），由 `PinLockPolicy` 与 `BackupCipher` 共同复用。
  - 在 `LockScreen` 与 `LockActivity` 补齐 `verifying` 禁用态、`PinVerifyGuard` 单飞闸门与 `finishOnce`，彻底消除快速双击导致的误计次与重复回调竞态。
- **本地加密备份与云同步异常数据容错（`#9`，`7e40e9e`）**：
  - `BackupArchiveManager` 与 `SyncBook` 新增 `resolveExpenseTimestamp` 确定性兜底（`exp.date` → 正向 `createdAt` → `0L`），并安全降级缺失转账目标账本与失效 `content://` / 丢失图片引用，不再阻塞整库备份与同步。
- **账本重名校验、重命名与安全迁移删除（`#10`，`10287cf`）**：
  - 在 `LedgerDao` 与 `ExpenseRepository` 强制去首尾空白且大小写不敏感的账本唯一性校验；在 `LedgerManageScreen` 补齐「重命名」与「安全删除并迁移账单/转账」弹窗（保护默认与唯一账本）。
- **S3 Virtual-Hosted-Style 与 SigV4 支持（`#11` 第一阶段，`7e40e9e`）**：
  - 在 `CloudSyncPolicy`、`CloudStorageClient`、`ProfileStore` 与 `SettingsScreen` 新增可选 `<bucket>.<host>` Virtual-Hosted-Style URL 与 AWS SigV4 规范主机/路径签名（默认保留 Path-Style 兼容，并补齐黄金单测）。
- **单日 `BETWEEN` 边界修复（`#13`，`10287cf`）**：
  - 统一 `ExpenseRepository.createDayRange(Date)` 返回 `[00:00:00.000, 23:59:59.999]`，修复 `DiscoverViewModel`、`QuickRecordWidgetProvider` 与 `RecordViewModel` 跨次日零点多算 1 毫秒的问题。
- **CI、Release 流水线与依赖治理（`#12`，`e8f879e`，PR `#18`–`#22`、`#24`）**：
  - 为 `android-migration-test.yml` 补齐模拟器 `sys.boot_completed` 与 `package` 服务就绪等待，拆分 `release.yml` Release/Debug 打包步骤，优化 `dependabot.yml` 分组与版本上限，JVM 单元测试扩充至 **27 套 / 181 项**。

---

## v1.3.0-rc3 · 2026-12-18

### English

- **On-Device Chinese Receipt OCR (`d4ceb71`)**:
  - Integrated Google ML Kit Chinese Text Recognition (`text-recognition-chinese:16.0.1`) via `ReceiptRecognizer`, `ReceiptDialog`, and `ReceiptOcrPolicy`.
  - Applies EXIF orientation correction and 4MP downsampling; extracts merchant, payment account, recommended category, and actual paid amount for human review before filling the draft (never auto-saves silently).
- **Tink Streaming Authenticated Encryption Backup (`REBK0002`)**:
  - Upgraded local `.rebk` archives to PBKDF2-HMAC-SHA256 (600,000 iterations) + Google Tink `AesGcmHkdfStreaming` (`1.24.0`), supporting up to 512 MiB decompressed payload (8 MiB per text entry, 4,096 entries max) while preserving backward recovery for `REBK0001` and legacy ZIP archives.
- **Privacy Management & Open-Source Wrap-Up (`d4ceb71`, `10ed2b2`)**:
  - Added privacy disclosure in Settings (storage location, ML Kit / AI / Voice network usage, and system Clear Data entry).
  - Added `.github/workflows/android-ci.yml`, `Migration8To9Test`, and `DataTransferManagerTest`; standardized repository governance (`LICENSE`, `SECURITY.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, bilingual READMEs, Issue/PR templates, Dependabot, and `release.yml`).

### 中文

- **本机中文票据图片识别（`d4ceb71`）**：
  - 接入随包安装的 Google ML Kit 中文文字识别（`ReceiptRecognizer`、`ReceiptDialog`、`ReceiptOcrPolicy`），支持 EXIF 方向校正与 4MP 降采样。
  - 自动提取商户、支付方式、推荐分类与实付金额，经人工核对后填入记账草稿，不静默自动保存。
- **Tink 流式认证加密备份（`REBK0002`）**：
  - 本地 `.rebk` 备份升级为 PBKDF2-HMAC-SHA256（600,000 次迭代）+ Google Tink `AesGcmHkdfStreaming`，支持最高 512 MiB 解压载荷（单文本上限 8 MiB、最多 4,096 个条目），并兼容恢复 `REBK0001` 与旧 ZIP 归档。
- **隐私披露与开源规范收口（`d4ceb71`、`10ed2b2`）**：
  - 设置页新增数据位置说明、ML Kit / AI / 语音联网披露与系统清除本机数据入口。
  - 补齐 `android-ci.yml`、`Migration8To9Test` 与 `DataTransferManagerTest`；完善开源社区治理文档、中英双语 README、架构/功能展示图、Dependabot 与 Release 自动化发布流水线。

---

## v1.3.0-rc2 · 2026-12-12

### English

- **Room Schema v9 & Integer-Cents Migration (`68330e1`)**:
  - Migrated `expenses.amount` to `amountCents` (`INTEGER NOT NULL`) via `MIGRATION_8_9` using decimal `HALF_UP` rounding (`MoneyMath.toCents`), preserving transaction IDs, `toLedgerId`, `tags`, and receipt image associations.
  - Updated `ExpenseDao` aggregations to sum integer cents in SQL before converting to yuan; added `sync_checkpoint` table.
- **Conflict-Aware Multi-Device Cloud Sync (`.sync-v1`) & Encrypted `.rebk` (`REBK0001`)**:
  - Rebuilt cloud sync around persistent UUIDs, `SyncMerge` three-way merging, common-ancestor summaries, and tombstones (`.sync-v1`), stopping auto-merge on concurrent edits for explicit local/cloud resolution.
  - Introduced PBKDF2-HMAC-SHA256 (600,000 rounds) + AES-GCM encrypted local `.rebk` backups (`REBK0001`).

### 中文

- **Room Schema v9 与整数分精度迁移（`68330e1`）**：
  - 通过 `MIGRATION_8_9` 将 `expenses` 浮点金额按十进制 `HALF_UP` 四舍五入迁移为 `amountCents` 整数分，完整保留账单 ID、转账目标账本、标签与票据关联；SQL 聚合先按分求和再换算元，并新增 `sync_checkpoint` 基线表。
- **冲突感知多端云同步（`.sync-v1`）与本地加密备份（`REBK0001`）**：
  - 云端同步重构为基于持久 UUID、`SyncMerge` 三路合并、共同版本摘要与删除标记的冲突感知双向同步，双端并发修改时暂停自动合并并交由用户抉择；本地备份切换为 PBKDF2（600,000 轮）+ AES-GCM 加密 `.rebk`。

---

## v1.3.0-rc1 · 2026-12-12

### English

- **Credential Hardening & Data Reliability (`82c330f`)**:
  - Merged CSV single-row inline edit/retry UI and Discover full-screen image error placeholder with tap-to-retry (`ab6a46a`).
  - Added `CredentialStore` using Android Keystore AES-GCM bound with endpoint AAD to protect AI keys, backup passphrases, and WebDAV/S3 credentials.
  - Fixed same-second same-amount deduplication over-counting and ensured corrupted journal records cannot silently skip transaction rollback across expenses/ledgers.

### 中文

- **凭据硬件级加密与数据可靠性加固（`82c330f`）**：
  - 合并 CSV 失败单行编辑重试 UI 与手帐全屏图片失败点击重试（`ab6a46a`）。
  - 新增 `CredentialStore`（Android Keystore AES-GCM + 绑定 `endpoint` AAD）保护敏感凭据；修复同秒同额账单去重误判与坏手帐导致账单/账本事务一致性问题。

---

## v1.2.0 · 2026-11-07

### English

- **Multi-Device BYOC Sync & Android 15/16 Edge-to-Edge (`9c188ab`, `231035d`, `0ff69f3`)**:
  - Added zero-SDK WebDAV (Jianguoyun / custom WebDAV) & AWS SigV4 S3 sync (`CloudStorageClient`, `CloudSyncManager`, `CloudSyncWorker`).
  - Shipped per-ledger monthly budgets & 3-tier warnings (`BudgetPolicy`), `ALL_LEDGERS_ID` summary view, historical chart period navigator + MPAndroidChart donut chart, 7-column mood calendar grid, 7-column CSV scoped export + SHA-256 duplicate-import guard, payment accounts, 4×1 `QuickRecordWidgetProvider`, Release R8 + `shrinkResources`, and Android 15/16 Edge-to-Edge WindowInsets fixes.

### 中文

- **多设备 BYOC 云端同步、预算小组件与 Edge-to-Edge 适配（`9c188ab`、`231035d`、`0ff69f3`）**：
  - 零第三方 SDK 接入坚果云/WebDAV 与 S3 兼容协议（AWS SigV4）；落地按账本独立月度预算与三级预警、全账本汇总视图、图表历史周期切换与环形饼图、7 列心情日历网格、7 列范围筛选 CSV 导出与 SHA-256 防重导入、支付账户维度、4×1 桌面快捷小组件、Release R8 混淆加固以及 Android 15/16 Edge-to-Edge 适配。

---

## v1.1.0 · 2026-10-29

### English

- **100% Jetpack Compose Material 3 Migration & Security Review Fixes (`e665bc6`, `e4d4c4b`)**:
  - Migrated all screens from legacy XML/Controller classes to Jetpack Compose + Material 3 and removed residual View components.
  - Completed first security & correctness batch audit: salted PBKDF2 PIN lock + exponential lockout backoff + `ProcessLifecycleOwner`/`ACTION_SCREEN_ON` + `FLAG_SECURE`, `secure_prefs` backup exclusions, CSV transfer row fidelity, Room v8 migration & emulator regression fixes.

### 中文

- **全量 Jetpack Compose Material 3 迁移与首轮安全/正确性审查收口（`e665bc6`、`e4d4c4b`）**：
  - 全部页面迁移至 Jetpack Compose + Material 3 并清理遗留 XML/View 控件；完成加盐 PBKDF2 PIN 锁与退避锁定、`FLAG_SECURE`、`secure_prefs` 备份隔离、CSV 转账保真与模拟器回归修复。

---

## v1.0.0 · 2026-10-28

### English

- **PRD V1/V1.5/V2 Functional Baseline (`a0c3446` – `cad7f02`)**:
  - Completed `ViewModel + launchIo` async consolidation, daily/cycle/anomaly reminders, instant undo + 7-day recycle bin, inter-ledger transfers, journal search, category learning, receipt images & tags, voice entry, OpenAI-compatible AI text parsing, and experimental payment notification listener.

### 中文

- **PRD V1/V1.5/V2 功能基线落地（`a0c3446` – `cad7f02`）**：
  - 完成全工程 `ViewModel + launchIo` 异步收口、每日/周期/异常提醒、保存即时撤销与 7 天回收站、账本间转账、手帐搜索、自动分类推荐、票据图片与标签、语音记账、OpenAI 兼容 AI 解析及实验性支付通知监听。
