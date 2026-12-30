# Agent Guide

这份文档面向进入该仓库继续开发或维护的开发者与 Agent，说明当前代码的真实架构、核心入口与演进约束。

## 一句话概览

这是一个单模块 Android 原生记账与轻手帐应用（Java 17 数据底座 + Kotlin 业务与 Jetpack Compose Material 3 界面，当前版本 **`1.3.0-rc13`**，`versionCode = 15`）。数据库已演进至 **Room v10**（`amountCents` 整数分 + `asset_openings` 期初余额 + `sync_checkpoint`），异步操作统一收口至 `ViewModel + viewModelScope (launchIo)`，核心业务规则抽离为 `domain/*Policy` 纯逻辑类并配有完整 JVM 单测。

## 文档基线

- 产品目标与范围：[doc/prd.md](doc/prd.md)
- 阶段开发进展：[doc/progress.md](doc/progress.md)
- 商用验收与上线清单：[doc/release-readiness.md](doc/release-readiness.md)
- 代码审查与缺陷修复台账：[REVIEW_FIXES.md](REVIEW_FIXES.md)
- 打包与签名说明：[RELEASE.md](RELEASE.md)

## 当前代码基线（重要事实）

1. **UI 已全面迁移至 Jetpack Compose（Material 3，BOM `2024.12.01`）**：
   - 旧文档中提到的 `DetailsScreenController.java`、`ChartsScreenController.java` 及大部分页面业务 XML 布局均已退役。
   - 所有 Activity/Fragment 仅作为生命周期与系统 Launcher（SAF/相册/语音/权限）宿主，实际渲染均在 `ui/<feature>/*Screen.kt` 中完成（桌面微件 `QuickRecordWidgetProvider` 使用 `RemoteViews` + `widget_quick_record.xml`）。
   - `compileSdk 36.1` / `targetSdk 36` / `minSdk 24`；Android 15+ 强制 Edge-to-Edge 适配见 `NavigationActivity`、`styles.xml` 与各 `Screen` 的 `WindowInsets` 避让。
2. **数据库版本为 `version = 10`（整数分 `amountCents` + 账户期初余额 `asset_openings` + 同步基线表 `sync_checkpoint`）**：
   - 位于 [AppDatabase.java](app/src/main/java/com/example/recordexpenses/database/AppDatabase.java) 与 [DatabaseProvider.java](app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java)。
   - `1 → 9` 迁移链完整：`MIGRATION_8_9` 重建 `expenses` 将旧浮点 `amount` 通过 `MoneyMath.toCents` 按十进制 `HALF_UP` 舍入迁移至 `amountCents`（`INTEGER NOT NULL`），并新建 `sync_checkpoint` 表；`ExpenseDao` 聚合查询统一先按 `SUM(amountCents)` 累加再换算元。
   - `app/schemas/` 下存有 `6.json`、`7.json`、`8.json`、`9.json`，并由 `Migration5To6Test`、`Migration6To7Test`、`Migration7To8Test`、`Migration8To9Test` 校验 Schema 与迁移一致性；`DatabaseMigrationTest` 负责真机/模拟器上的 `1→2→…→9` 端到端迁移验证。
3. **无裸线程**：
   - 业务层异步全部通过 `ui/ViewModelIo.kt` 的 `launchIo` 在 `viewModelScope` 中执行，数据库种子与过期回收站清理通过 `DatabaseProvider` 单线程执行器完成；后台提醒与云同步使用 `WorkManager`（`DailyReminderWorker`、`CycleReminderWorker`、`CloudSyncWorker`）。
4. **启动密码（PIN 锁）与外部选择器协同**：
   - `RecordExpensesApp` 通过 `ProcessLifecycleOwner` 和 `ACTION_SCREEN_ON` 管理锁屏闸门（并在暂停时置 `FLAG_SECURE`）。
   - **关键约定**：在任何 Activity/Fragment 中主动拉起系统相册、SAF 文件选择器、语音识别或系统设置页之前，必须调用 `RecordExpensesApp.suppressNextForegroundLock(context)`，避免用户从系统选择器返回时误触发锁屏。
5. **敏感凭据与加密备份边界**：
   - PIN 摘要、AI API Key、备份口令、云同步密码/SecretKey 均存于独立的 `secure_prefs`（已在 `backup_rules.xml` / `data_extraction_rules.xml` 中排除），其中凭据明文通过 [CredentialStore.kt](app/src/main/java/com/example/recordexpenses/CredentialStore.kt) 使用 Android Keystore AES-GCM 并绑定 `endpoint` 作为 AAD 加密存储。
   - 本地加密备份 `.rebk`（`REBK0002`）采用 PBKDF2-HMAC-SHA256（600,000 次）+ Tink 流式 AES-256-GCM-HKDF（解压上限 512 MiB，兼容恢复 `REBK0001` 与旧 ZIP）；云端 `.sync-v1` 使用独立同步协议与 `SyncMerge` 三路冲突合并。

## 关键模块导航

### 1. 导航、首页明细与预算
- [NavigationActivity.kt](app/src/main/java/com/example/recordexpenses/NavigationActivity.kt) + [MainNavScreen.kt](app/src/main/java/com/example/recordexpenses/ui/nav/MainNavScreen.kt)
- [DetailsFragment.kt](app/src/main/java/com/example/recordexpenses/DetailsFragment.kt) + [DetailsScreen.kt](app/src/main/java/com/example/recordexpenses/ui/details/DetailsScreen.kt) + [DetailsViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/DetailsViewModel.kt)
- [BudgetPolicy.kt](app/src/main/java/com/example/recordexpenses/domain/BudgetPolicy.kt)（按账本及全账本汇总月度预算、日均剩余可用额度、三级超支预警）
- **注意**：修改账单时必须通过 `DetailsFragment.copyExpense` 保留 `toLedgerId`（转账目标账本）与 `tags`（标签）；转账（`type = 2`）无分类语义，点击或编辑时走快速金额编辑（`fullEdit = false`）；全账本统计视图使用 `ExpenseRepository.ALL_LEDGERS_ID = -1L`，与写入账本 `resolveWriteLedgerId()` 解耦。

### 2. 记账主链路（语音 / AI / 中文票据 OCR / 转账）
- [RecordActivity.kt](app/src/main/java/com/example/recordexpenses/RecordActivity.kt) + [RecordScreen.kt](app/src/main/java/com/example/recordexpenses/ui/record/RecordScreen.kt) + [RecordViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/RecordViewModel.kt)
- [ReceiptRecognizer.kt](app/src/main/java/com/example/recordexpenses/ReceiptRecognizer.kt) + [ReceiptDialog.kt](app/src/main/java/com/example/recordexpenses/ui/record/ReceiptDialog.kt) + [ReceiptOcrPolicy.kt](app/src/main/java/com/example/recordexpenses/domain/ReceiptOcrPolicy.kt)（ML Kit 本机中文票据识别 → 核对后填入草稿）
- [RecordTransactionUseCase.kt](app/src/main/java/com/example/recordexpenses/domain/RecordTransactionUseCase.kt) + [RoomTransactionStore.kt](app/src/main/java/com/example/recordexpenses/data/RoomTransactionStore.kt) + [MoneyMath.kt](app/src/main/java/com/example/recordexpenses/domain/MoneyMath.kt)
- **注意**：`ExpenseDao.insertExpense` 返回 `long` 生成主键，并由 `RoomTransactionStore` / `ExpenseRepository` 回写到 `expense.setId(id)`，后续保存票据图片 `saveReceipts(expenseId)` 依赖该非零 ID。

### 3. 统计、账单与图表
- [BillActivity.kt](app/src/main/java/com/example/recordexpenses/BillActivity.kt) + [BillScreen.kt](app/src/main/java/com/example/recordexpenses/ui/bill/BillScreen.kt) + [BillViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/BillViewModel.kt)
- [ChartsFragment.kt](app/src/main/java/com/example/recordexpenses/ChartsFragment.kt) + [ChartsScreen.kt](app/src/main/java/com/example/recordexpenses/ui/charts/ChartsScreen.kt) + [ChartsViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/ChartsViewModel.kt)
- **注意**：所有收入/支出汇总（月总览、月账单、年账单、图表、我的页累计金额）均严格排除 `type = 2`（转账）；图表支持 `offset` 周期偏移（历史周/月/年切换）与环比、环形饼图、高消费日 Top 5 与异常消费检测。

### 4. 发现页手帐（全部 / 灵感 / 日记）
- [DiscoverFragment.kt](app/src/main/java/com/example/recordexpenses/DiscoverFragment.kt) + [DiscoverScreen.kt](app/src/main/java/com/example/recordexpenses/ui/discover/DiscoverScreen.kt) + [DiscoverViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/DiscoverViewModel.kt)
- [JournalRepository.java](app/src/main/java/com/example/recordexpenses/JournalRepository.java)
- **注意**：外部选图统一经 [LocalImageStore.kt](app/src/main/java/com/example/recordexpenses/LocalImageStore.kt) 拷贝至 `filesDir/images` 落库本地 `file://` URI，避免 `content://` 临时授权失效；发现页支持 7 列月历/周历网格、心情标签、图文编辑删除及当日收支摘要。

### 5. CSV 导入导出、本地加密备份与回收站
- [SettingsActivity.kt](app/src/main/java/com/example/recordexpenses/SettingsActivity.kt) + [SettingsScreen.kt](app/src/main/java/com/example/recordexpenses/ui/settings/SettingsScreen.kt) + [SettingsViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/SettingsViewModel.kt)
- [DataTransferManager.java](app/src/main/java/com/example/recordexpenses/DataTransferManager.java) + [CsvExpenseParser.java](app/src/main/java/com/example/recordexpenses/CsvExpenseParser.java) + [CsvRetryEngine.java](app/src/main/java/com/example/recordexpenses/CsvRetryEngine.java)
- [BackupArchiveManager.kt](app/src/main/java/com/example/recordexpenses/BackupArchiveManager.kt) + [BackupCipher.kt](app/src/main/java/com/example/recordexpenses/BackupCipher.kt) + [ArchiveIO.kt](app/src/main/java/com/example/recordexpenses/ArchiveIO.kt)
- [RecycleBinActivity.kt](app/src/main/java/com/example/recordexpenses/RecycleBinActivity.kt) + [RecycleBinScreen.kt](app/src/main/java/com/example/recordexpenses/ui/recyclebin/RecycleBinScreen.kt)
- **注意**：回收站快照 JSON 包含 `id/ledgerId/category/amount/type/date/note/toLedgerId/tags/accountName/receiptUris`，恢复时一并还原账单行与 `expense_images` 票据记录。

### 6. 多设备云端同步（WebDAV / S3）
- [CloudSyncManager.kt](app/src/main/java/com/example/recordexpenses/sync/CloudSyncManager.kt) + [CloudStorageClient.kt](app/src/main/java/com/example/recordexpenses/sync/CloudStorageClient.kt) + [CloudSyncWorker.kt](app/src/main/java/com/example/recordexpenses/sync/CloudSyncWorker.kt)
- [SyncBook.kt](app/src/main/java/com/example/recordexpenses/sync/SyncBook.kt) + [SyncArchive.kt](app/src/main/java/com/example/recordexpenses/sync/SyncArchive.kt) + [SyncMerge.kt](app/src/main/java/com/example/recordexpenses/sync/SyncMerge.kt) + [CloudSyncPolicy.kt](app/src/main/java/com/example/recordexpenses/domain/CloudSyncPolicy.kt)
- **注意**：网络传输不持有 Room 事务；本地提交前通过 `SyncBook.prepare()` 快照比对防并发写入覆盖；冲突时抛出 `SyncConflict` 交由 UI 确认 `ConflictDecision`。

### 7. 桌面小组件、提醒与通知监听
- [QuickRecordWidgetProvider.kt](app/src/main/java/com/example/recordexpenses/widget/QuickRecordWidgetProvider.kt)（4×1 今日支出 / 本月支出与预算进度微件，记账/编辑/撤销/同步后刷新）
- [DailyReminderWorker.kt](app/src/main/java/com/example/recordexpenses/notify/DailyReminderWorker.kt) + [CycleReminderWorker.kt](app/src/main/java/com/example/recordexpenses/notify/CycleReminderWorker.kt) + [PaymentNotificationListenerService.kt](app/src/main/java/com/example/recordexpenses/notify/PaymentNotificationListenerService.kt)

## CI 与测试

- **JVM 单测 + Debug APK CI**：[.github/workflows/android-ci.yml](.github/workflows/android-ci.yml)（`push` `main` / `ai-team/**` 与 `pull_request` `main` 触发，运行 `:app:testDebugUnitTest :app:assembleDebug`）。
- **迁移与仪器化测试 CI**：[.github/workflows/android-migration-test.yml](.github/workflows/android-migration-test.yml)（运行单元测试、Lint、Release 构建及模拟器 `connectedDebugAndroidTest`）。
- **发布与模拟器验收**：[.github/workflows/release.yml](.github/workflows/release.yml) 默认产出 `draft` 预发布；[.github/workflows/release-acceptance.yml](.github/workflows/release-acceptance.yml) 调用 [scripts/run_emulator_acceptance.py](scripts/run_emulator_acceptance.py) 执行基线覆盖升级与 UI 冒烟验收。

### CI 与模拟器验收防坑要点

- `reactivecircus/android-emulator-runner@v2` 会通过 `/usr/bin/sh -c` **逐行**执行 `script:`，多行循环或 heredoc 会报语法错，务必抽为独立脚本并单行调用（如 `python3 scripts/run_emulator_acceptance.py ...`）。
- 开启 `set -o pipefail` 时，直接运行 `aapt2 dump badging ... | head -n 5` 会因 `head` 提前关管道触发 SIGPIPE（141），应先将完整输出写入文件或变量再 `head`。
- 验收工作流下载 `draft` 预发布资产时，`permissions:` 需声明 `contents: write`（仅 `contents: read` 会返回 release not found）。
- 本地校验 Python 脚本时使用 `python3 -B -m py_compile`，避免在工作树遗留 `scripts/__pycache__/` 阻碍清理。

## 后续演进方向

1. **架构与定点数接口收口**：逐步将 [ExpenseRepository.java](app/src/main/java/com/example/recordexpenses/ExpenseRepository.java) 按领域拆分为更细粒度的 Kotlin Repository，并将剩余界面、CSV 与统计接口中的 `Double` 金额统一收敛为 `Long` 分（`amountCents`）。
2. **云同步与冲突体验**：完善逐笔冲突合并选择、删除标记（tombstone）定期回收策略，以及真实 WebDAV / S3 服务端强 ETag 与条件写（`If-Match` / `If-None-Match`）兼容实测。
3. **发布前验收与真机回归**：完成实拍复杂中文票据 OCR 回归、接近 512 MiB 大图库 `.rebk` 备份恢复、以及 Android 7–16 多版本真机覆盖升级与 Release R8 回归（详见 [doc/release-readiness.md](doc/release-readiness.md)）。
