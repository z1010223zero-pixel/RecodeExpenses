# Agent Guide

这份文档面向进入该仓库继续开发的 agent。目标不是重复 PRD，而是说明当前代码已经落到哪一步、核心入口在哪、继续改动时应优先看什么。

## 一句话概览

这是一个单模块 Android 原生记账应用（Java 为主、新增 Kotlin 分层），当前按“先架构、后界面”的路线推进 V1。数据库已完成 v6 扩展，多账本、发现页手帐、CSV 导入导出与迁移测试已经落地，记账链路也已收口到 `ViewModel + UseCase`，但仓库拆分仍未完成，许多统计逻辑仍集中在 [ExpenseRepository.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ExpenseRepository.java)。

## 文档基线

进入开发前，优先查看这两份文档：

- 产品目标与范围：[doc/prd.md](D:/test/agent/record-expenses/RecordExpenses/doc/prd.md)
- 当前开发进展：[doc/progress.md](D:/test/agent/record-expenses/RecordExpenses/doc/progress.md)

如果代码与文档冲突，以代码现状为准，并把差异补回文档。

## 当前阶段判断

- 当前阶段：Sprint 4 收尾
- 已完成：数据库 v6、多账本主链路、发现页手帐、CSV 导入导出与失败行重试、迁移测试、GitHub Actions 迁移工作流、记账链路 ViewModel/UseCase 改造
- 正在做：账单编辑弹窗收尾（金额/类目/时间/备注）、导入预览与账本反馈、迁移样本补强、周视图跨月联动

不要再把项目描述成“Excel 导入导出 + 发现页占位”。这两点都已经过时。

## 目录导航

- 应用代码：[app/src/main/java/com/example/recordexpenses](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses)
- 资源目录：[app/src/main/res](D:/test/agent/record-expenses/RecordExpenses/app/src/main/res)
- Android 测试：[app/src/androidTest](D:/test/agent/record-expenses/RecordExpenses/app/src/androidTest)
- 产品与进展文档：[doc](D:/test/agent/record-expenses/RecordExpenses/doc)
- CI 工作流：[.github/workflows](D:/test/agent/record-expenses/RecordExpenses/.github/workflows)

## 关键业务入口

### 导航与主框架

- [NavigationActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/NavigationActivity.java)
- 底部四个 tab：明细、图表、发现、我的
- 中间悬浮按钮：直接打开 [RecordActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/RecordActivity.java)

### 明细与统计

- [DetailsFragment.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DetailsFragment.java)
- [DetailsScreenController.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DetailsScreenController.java)
- [BillActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/BillActivity.java)
- [ChartsFragment.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ChartsFragment.java)
- [ChartsScreenController.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ChartsScreenController.java)

注意：

- 账本口径已经接入统计链路
- 涉及月总览、年账单、图表时，先确认是否按当前活动账本过滤

### 记账主链路

- [RecordActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/RecordActivity.java)
- [CategoryAdapter.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/adapter/CategoryAdapter.java)
- [CategoryCatalog.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/CategoryCatalog.java)

注意：

- 保存交易时已经写入当前活动账本 ID
- 现有金额输入逻辑仍偏手工，改动时要小心边界值和输入态

### 分类与账本管理

- [CategoryManagementActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/CategoryManagementActivity.java)
- [CategoryRepository.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/CategoryRepository.java)
- [LedgerManagementActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/LedgerManagementActivity.java)
- [LedgerRepository.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/LedgerRepository.java)
- [ProfileStore.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ProfileStore.java)

注意：

- `ProfileStore` 已持久化活动账本 ID
- 默认账本兜底逻辑在 `LedgerRepository`

### 发现页手帐

- [DiscoverFragment.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DiscoverFragment.java)
- [JournalRepository.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/JournalRepository.java)
- [FullscreenImageActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/FullscreenImageActivity.java)

注意：

- 当前已不是占位页，已经支持文字、图片、日期过滤、缩略图与全屏浏览
- 后续改动集中在失败占位、重试、周视图等增强能力

### 导入导出

- [SettingsActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/SettingsActivity.java)
- [DataTransferManager.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DataTransferManager.java)
- [CsvExpenseParser.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/CsvExpenseParser.java)
- [CsvRetryEngine.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/CsvRetryEngine.java)

注意：

- 对外能力已经切到 CSV，不要再按 `.xls` 设计新功能
- 解析与失败行重试已从 `DataTransferManager` 抽到 `CsvExpenseParser` / `CsvRetryEngine`，改导入逻辑优先动这两个类

## 数据模型与数据库

数据库入口：

- [AppDatabase.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/database/AppDatabase.java)
- [DatabaseProvider.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java)

核心实体：

- [Expense.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Expense.java)
- [Category.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Category.java)
- [Ledger.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Ledger.java)
- [Journal.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Journal.java)
- [JournalImage.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/JournalImage.java)
- [Reminder.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Reminder.java)
- [DeletedTransaction.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/DeletedTransaction.java)

DAO：

- [ExpenseDao.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/dao/ExpenseDao.java)
- [CategoryDao.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/dao/CategoryDao.java)
- [LedgerDao.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/dao/LedgerDao.java)
- [JournalDao.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/dao/JournalDao.java)
- [JournalImageDao.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/dao/JournalImageDao.java)
- [ReminderDao.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/dao/ReminderDao.java)
- [DeletedTransactionDao.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/dao/DeletedTransactionDao.java)

当前事实：

- 数据库已经是 v6，不要按旧 schema 写迁移或测试
- `Expense` 已承载兼容字段，修改构造方法或字段时要回看旧调用
- `TransactionRepository`、`CategoryRepository`、`LedgerRepository`、`JournalRepository` 已存在，但统计类业务仍未完全从 `ExpenseRepository` 分离
- 新分层：`AppContainer` 提供依赖，`ui/*ViewModel` 承担异步与状态，`domain/RecordTransactionUseCase` 收口记账写入；新增界面代码优先走这条链路

## 测试与构建

关键文件：

- [DatabaseMigrationTest.java](D:/test/agent/record-expenses/RecordExpenses/app/src/androidTest/java/com/example/recordexpenses/database/DatabaseMigrationTest.java)
- [FullscreenImageTest.java](D:/test/agent/record-expenses/RecordExpenses/app/src/androidTest/java/com/example/recordexpenses/FullscreenImageTest.java)
- [CsvExpenseParserTest.java](D:/test/agent/record-expenses/RecordExpenses/app/src/test/java/com/example/recordexpenses/CsvExpenseParserTest.java)
- [CsvRetryEngineTest.java](D:/test/agent/record-expenses/RecordExpenses/app/src/test/java/com/example/recordexpenses/CsvRetryEngineTest.java)
- [Migration5To6Test.kt](D:/test/agent/record-expenses/RecordExpenses/app/src/test/java/com/example/recordexpenses/database/Migration5To6Test.kt)
- [RecordTransactionUseCaseTest.kt](D:/test/agent/record-expenses/RecordExpenses/app/src/test/java/com/example/recordexpenses/domain/RecordTransactionUseCaseTest.kt)
- [android-migration-test.yml](D:/test/agent/record-expenses/RecordExpenses/.github/workflows/android-migration-test.yml)
- [build.gradle](D:/test/agent/record-expenses/RecordExpenses/build.gradle)
- [app/build.gradle](D:/test/agent/record-expenses/RecordExpenses/app/build.gradle)
- [gradle-wrapper.properties](D:/test/agent/record-expenses/RecordExpenses/gradle/wrapper/gradle-wrapper.properties)

当前构建基线：

- AGP：8.13.2
- Gradle Wrapper：8.13
- JDK：17
- Kotlin：2.2.21（`org.jetbrains.kotlin.android`）

已知限制：

- 本地缺少 `ANDROID_HOME` 或 `local.properties` 时，构建会直接阻塞
- 迁移测试不再使用 `MigrationTestHelper`（仓库没有 v1~v5 的导出 schema），改为手工构造旧库后由 Room 打开触发迁移
- `Migration5To6Test` 依赖构建时生成的 `app/schemas/6.json`，需先跑一次编译再跑单测

## 优先查看路径

如果你要改不同功能，优先看这里：

- 记账流程：[RecordActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/RecordActivity.java)
- 首页统计：[DetailsScreenController.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DetailsScreenController.java)
- 年/月账单：[BillActivity.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/BillActivity.java)
- 图表口径：[ChartsScreenController.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ChartsScreenController.java)
- 账本相关：[LedgerRepository.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/LedgerRepository.java) 和 [ProfileStore.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ProfileStore.java)
- 手帐功能：[DiscoverFragment.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DiscoverFragment.java) 和 [JournalRepository.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/JournalRepository.java)
- CSV 导入导出：[DataTransferManager.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DataTransferManager.java)
- 数据迁移：[DatabaseProvider.java](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java) 和 [DatabaseMigrationTest.java](D:/test/agent/record-expenses/RecordExpenses/app/src/androidTest/java/com/example/recordexpenses/database/DatabaseMigrationTest.java)

## 当前风险

- `ExpenseRepository` 过大，继续堆逻辑会放大维护成本
- 页面状态仍多靠裸线程和直接回调驱动，异步边界比较散
- 迁移测试对真实旧库样本覆盖不足
- 导入失败重试闭环未完成
- 提醒能力已有表结构，但产品闭环和入口仍不完整

## 工作约束

- 涉及账本、分类、手帐、提醒时，先确认 `doc/prd.md` 的目标范围，不要随手引入 V1.5/V2 需求
- 涉及统计时，先确认转账是否应排除在收入/支出统计外
- 涉及删除交易时，注意项目已经为回收站表预留结构，不要直接设计成永久删除
- 涉及文档更新时，优先同步 [README.md](D:/test/agent/record-expenses/RecordExpenses/README.md)、[AGENT_GUIDE.md](D:/test/agent/record-expenses/RecordExpenses/AGENT_GUIDE.md)、[doc/progress.md](D:/test/agent/record-expenses/RecordExpenses/doc/progress.md)
