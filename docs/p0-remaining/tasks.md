# P0 剩余项任务清单

> 规格：[spec.md](file:///home/zero/code/RecodeExpenses/docs/p0-remaining/spec.md)
> 约束：本机禁止 Gradle / 模拟器；不 commit、不 push。

## T1 依赖与容器

- [x] `app/build.gradle` 新增 `lifecycle-viewmodel-ktx:2.6.2`、`lifecycle-runtime-ktx:2.6.2`、`kotlinx-coroutines-android:1.7.3`
- [x] `AppContainer.kt` 新增 `journalRepository`、`viewModelFactory`

## T2 ViewModel 层

- [x] 新增 `ui/RecordViewModel.kt`（`loadCategories`、`save`）
- [x] 新增 `ui/DetailsViewModel.kt`（`loadMonth`、`loadCategories`、`updateExpense`、`deleteExpense`）
- [x] 新增 `ui/ChartsViewModel.kt`（`loadChart`）
- [x] 新增 `ui/DiscoverViewModel.kt` + `DiscoverBundle`（`loadMonth`、`loadInspiration`、`saveDiary`、`saveInspiration`、`loadImages`）
- [x] 新增 `ui/AppViewModelFactory.kt`，按类型分派 4 个 ViewModel

## T3 界面替换（4 个主流程）

- [x] `RecordActivity.java`：`loadCategories`、`saveExpense` 改走 `RecordViewModel`，删除 repository 字段
- [x] `DetailsScreenController.java`：`refresh`、`showEditExpenseDialog`、`saveEditedExpense`、`deleteExpense` 改走 `DetailsViewModel`
- [x] `ChartsScreenController.java`：`refresh` 改走 `ChartsViewModel`
- [x] `DiscoverFragment.java`：2 处列表加载 + 灵感加载 + 2 处保存 + 明细图片加载改走 `DiscoverViewModel`，删除 `buildImageMap`

## T4 Schema v6

- [x] `Expense.java` 加 `@Index(ledgerId,date)`、`@Index(ledgerId,type,date)`
- [x] `Journal.java` 加 `@Index(journalDate,kind)`、`@Index(kind,updatedAt)`
- [x] `JournalImage.java` 加 `@Index(journalId)`
- [x] `AppDatabase.java` `version = 6`
- [x] `DatabaseProvider.java` 新增 `MIGRATION_5_6` / 语句常量 / `migration5To6()` / `migration5To6Statements()`，并挂入 `addMigrations`

## T5 迁移一致性测试

- [x] 新增 `app/src/test/.../database/Migration5To6Test.kt`：Room 导出 schema 与迁移语句名称/列一致；语句幂等且不改数据

## T6 沙箱验证

- [x] 源码打包（排除 `build` / `.gradle` / `.git` / `local.properties`）分块上传到 builder
- [x] 解压、写 `local.properties`（`sdk.dir=/data/workspace/android-test/sdk`）
- [x] 后台执行 `./gradlew :app:testDebugUnitTest :app:assembleDebug`
- [x] 检查 `build.log`、单测 XML、APK；确认 4 个目标文件裸线程清零
- [x] `instabox suspend builder`

## T7 汇报

- [x] 输出改动清单、单测/构建结果、未覆盖项（P1 裸线程清单、instrumented 迁移测试未执行）
- [x] 等待用户确认后再决定是否提交

## T8 代码审查修复（2026-10-28）

- [x] 新增 `ui/ViewModelIo.kt` `launchIo`：ViewModel IO 统一收口，异常转 onError、`CancellationException` 原样上抛
- [x] 4 个 ViewModel 全部方法走 `launchIo`，写操作与加载补齐 `onError` 回调（此前 `updateExpense`/`deleteExpense`/`loadCategories`/`loadChart`/`DiscoverViewModel` 全部方法无异常处理，IO 异常会崩溃）
- [x] 调用方接入：`RecordActivity`（分类加载失败 Toast、`SaveResult` 分支改 `instanceof`）、`DetailsScreenController`（编辑/删除/更新失败 Toast）、`ChartsScreenController`（图表加载失败）、`DiscoverFragment`（加载/保存/图片失败 Toast，保存失败恢复发送态）
- [x] `RecordTransactionUseCase` 去掉三处 `!!`（局部变量联合判空）；时间戳格式化改 `Locale.US`
- [x] `CsvExpenseParser` 日期格式改 `Locale.US`；空日期回退当前时间的行为补注释
- [x] 删除金额退格里的 `"-".equals` 死代码（`RecordActivity`/`DetailsScreenController` 两处）
- [x] 删除 `DetailsViewModel.loadMonth` IO 线程里的 debug 日志
- [x] `Expense` 全参构造补参数顺序 javadoc
- [x] `CsvExpenseParserTest.parseEmptyDateDefaultsToNow` 断言增强：锚定回退时刻与当前时间偏差 <60s

## T9 审查遗留（P1 候选）

- [ ] ViewModel 回调绑定发起时的界面实例：旋转/销毁后回调仍触发（现仅 `DiscoverFragment` 有 `isAdded()` 防护）。根治需迁 `StateFlow` + `repeatOnLifecycle`
- [ ] `DetailsScreenController.refresh` 无请求去重：快速连续切月可能旧响应覆盖新响应
- [ ] `DiscoverViewModel.buildImageMap` 为逐条 N+1 查询，消息量大时需要批量查询
- [ ] 明细页"单击账单直接弹快速金额编辑"为新增交互，需产品确认是否保留
- [x] `app/schemas/` 的 Room 导出 JSON 尚未入库 → 已随 22388b7 入库

## T10 P1：剩余裸线程迁移（2026-10-28）

> 范围：spec.md 第 8 节遗留的 9 处裸线程，实际清点为 6 文件 15 处。

- [x] 新增 `ui/SettingsViewModel.kt`（`exportToExcel`、`importFromExcel`→`ImportOutcome`、`retryFailedRows`、`retryFromCorrectedFile`、`saveErrorReport`）；`DataTransferManager` 上移 `AppContainer`（失败行状态跨旋转保留）
- [x] 新增 `ui/BillViewModel.kt`（`loadBill`→`BillBundle(rows, summary)`，endMonth 计算移入 VM）
- [x] 新增 `ui/MyViewModel.kt`（`loadStats`）
- [x] 新增 `ui/LedgerManagementViewModel.kt`（`loadLedgers`→`LedgerBundle(ledgers, activeLedgerId)`，「当前账本」后缀文案留界面拼装；`addLedger`、`switchLedger`）
- [x] 新增 `ui/CategoryManagementViewModel.kt`（`loadCategories`、`reorderCategories`、`saveCategory`（add/rename 分支收进 VM）、`mergeAndDeleteCategory`）
- [x] `AppContainer` 新增 `profileStore`、`dataTransferManager`，`appContext` 改公开供 Factory 使用；`AppViewModelFactory` 注册 5 个新 ViewModel
- [x] 界面替换：`SettingsActivity`（5 处）、`BillActivity`（1）、`MyFragment`（1，回调加 `isAdded()` 防护）、`LedgerManagementActivity`（3）、`CategoryManagementActivity`（4）
- [x] `DatabaseProvider.seedDefaultsIfNeeded` 改单线程 `ExecutorService`（裸线程清零，保持异步种子语义）
- [x] 验收：`grep "new Thread|runOnUiThread" app/src/main` 清零；沙箱 `assembleDebug` + `testDebugUnitTest` 全绿
