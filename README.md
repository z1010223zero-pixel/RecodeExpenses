# RecordExpenses

`RecordExpenses` 是一个基于原生 Android 的个人记账应用。当前项目按照 [doc/prd.md](D:/test/agent/record-expenses/RecordExpenses/doc/prd.md) 的 V1 方向推进，目标是实现“上班族快速记账 + 轻手帐”的本地优先方案，并为后续图片、语音、AI 记账预留数据结构与服务契约。

## 当前状态

- 产品阶段：V1 开发中，已完成数据层与部分业务闭环
- 当前重点：快速记账、多账本、发现页手帐、CSV 导入导出
- 开发路线：先稳定数据模型、迁移与仓库层，再逐步补齐 UI 和交互
- 当前分支进展依据：[doc/progress.md](D:/test/agent/record-expenses/RecordExpenses/doc/progress.md)

## V1 目标范围

- 快速记账：收入、支出、转账，历史可编辑
- 分类体系：预设分类 + 自定义分类
- 多账本：默认个人账本，支持新增与切换
- 图表分析：分类占比、趋势、环比、高消费日
- 发现页手帐：文本、图片、心情、日历浏览
- CSV 导入导出：预览、错误提示、错误报告
- 提醒能力：记账提醒与周期提醒

当前明确不做：

- 共享账本
- 微信公众号自动记账
- 语音记账
- AI 自动入账
- 社区功能

## 已完成进展

基于 [doc/progress.md](D:/test/agent/record-expenses/RecordExpenses/doc/progress.md) ，当前已落地的能力包括：

- Room 数据库已升级到 v6，新增 `ledgers`、`journals`、`journal_images`、`reminders`、`deleted_transactions`，并在 v6 为账本/手帐查询补建索引
- `expenses` 已扩展账本、来源、状态、创建/更新时间等字段，并保留旧调用兼容能力
- 账本链路已打通：活动账本持久化、记账写入账本 ID、明细与统计按账本口径计算
- 发现页手帐已支持文本 + 图片记录、日期筛选、缩略图与全屏查看（含加载失败占位与重试）
- 分类管理页与账本管理页已接入
- 导入导出已从 Excel 路线迁移到 CSV，支持错误报告导出与失败行修复后重试
- 记账链路已收口到 `ViewModel + UseCase`，并通过 `AppContainer` 统一提供依赖

当前仍在推进：

- 账单编辑弹窗收尾（金额/类目/时间/备注）
- 导入预览与导入后账本/时间范围反馈
- 迁移测试覆盖更多真实旧库样本
- 周视图与跨月日期筛选联动

## 技术栈

- 语言：Java 17 + Kotlin
- UI：Android Views + XML
- 架构：`Activity/Fragment + Controller/ViewModel + UseCase + Repository + Room`
- 数据库：Room / SQLite
- 图表：MPAndroidChart
- 导入导出：CSV 为主，当前代码中仍保留 `jxl` 依赖待后续清理
- 构建：Gradle 8.13 + Android Gradle Plugin 8.13.2
- 最低系统版本：Android 7.0（`minSdk 24`）
- 目标版本：Android 14（`targetSdk 34`）

## 项目结构

- 根工程：Gradle 配置、工作流、文档
- [app](D:/test/agent/record-expenses/RecordExpenses/app)：主应用模块
- [doc](D:/test/agent/record-expenses/RecordExpenses/doc)：产品与进展文档
- [.github/workflows](D:/test/agent/record-expenses/RecordExpenses/.github/workflows)：CI 工作流

主要代码目录：

- [app/src/main/java/com/example/recordexpenses](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses)
- [app/src/main/res](D:/test/agent/record-expenses/RecordExpenses/app/src/main/res)
- [app/src/androidTest](D:/test/agent/record-expenses/RecordExpenses/app/src/androidTest)

## 关键模块

- 首页与导航：[NavigationActivity](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/NavigationActivity.java)
- 明细页：[DetailsFragment](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DetailsFragment.java)、[DetailsScreenController](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DetailsScreenController.java)
- 记账页：[RecordActivity](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/RecordActivity.java)
- 图表页：[ChartsFragment](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ChartsFragment.java)、[ChartsScreenController](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ChartsScreenController.java)
- 发现页手帐：[DiscoverFragment](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DiscoverFragment.java)、[JournalRepository](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/JournalRepository.java)、[FullscreenImageActivity](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/FullscreenImageActivity.java)
- 账本管理：[LedgerManagementActivity](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/LedgerManagementActivity.java)、[LedgerRepository](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/LedgerRepository.java)
- 分类管理：[CategoryManagementActivity](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/CategoryManagementActivity.java)、[CategoryRepository](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/CategoryRepository.java)
- 导入导出：[SettingsActivity](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/SettingsActivity.java)、[DataTransferManager](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/DataTransferManager.java)

## 数据层概览

数据库入口：

- [AppDatabase](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/database/AppDatabase.java)
- [DatabaseProvider](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java)

当前核心实体：

- [Expense](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Expense.java)
- [Category](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Category.java)
- [Ledger](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Ledger.java)
- [Journal](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Journal.java)
- [JournalImage](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/JournalImage.java)
- [Reminder](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/Reminder.java)
- [DeletedTransaction](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/model/DeletedTransaction.java)

当前仓库层：

- [ExpenseRepository](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/ExpenseRepository.java)
- [TransactionRepository](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/TransactionRepository.java)
- [CategoryRepository](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/CategoryRepository.java)
- [LedgerRepository](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/LedgerRepository.java)
- [JournalRepository](D:/test/agent/record-expenses/RecordExpenses/app/src/main/java/com/example/recordexpenses/JournalRepository.java)

说明：

- `ExpenseRepository` 仍承载大量现有业务统计逻辑
- 新仓库拆分已开始，但尚未完全从 `ExpenseRepository` 迁移

## 测试与 CI

- 数据库迁移测试骨架：[DatabaseMigrationTest](D:/test/agent/record-expenses/RecordExpenses/app/src/androidTest/java/com/example/recordexpenses/database/DatabaseMigrationTest.java)
- CI 工作流：[android-migration-test.yml](D:/test/agent/record-expenses/RecordExpenses/.github/workflows/android-migration-test.yml)

当前限制：

- 本地如果缺少 Android SDK 路径配置，无法完整构建或运行 `androidTest`
- 完整迁移验证当前更适合在 CI 或具备 SDK 的机器执行

## 运行与构建

环境要求：

- JDK 17+
- 已安装 Android SDK
- `local.properties` 中 `sdk.dir` 指向有效 SDK 路径，或正确设置 `ANDROID_HOME`

常用命令：

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat build
.\gradlew.bat connectedDebugAndroidTest
```

关键构建文件：

- [build.gradle](D:/test/agent/record-expenses/RecordExpenses/build.gradle)
- [app/build.gradle](D:/test/agent/record-expenses/RecordExpenses/app/build.gradle)
- [gradle/wrapper/gradle-wrapper.properties](D:/test/agent/record-expenses/RecordExpenses/gradle/wrapper/gradle-wrapper.properties)
- [settings.gradle](D:/test/agent/record-expenses/RecordExpenses/settings.gradle)

## 当前风险

- `ExpenseRepository` 仍偏大，拆分未彻底完成
- UI 层仍以 Activity/Controller 直接驱动，状态管理较分散
- 迁移测试覆盖面还不够，真实旧库样本不足
- CSV 错误行重试尚未完成
- 提醒能力的产品闭环仍待完善

## 参考文档

- 产品方案：[doc/prd.md](D:/test/agent/record-expenses/RecordExpenses/doc/prd.md)
- 开发进展：[doc/progress.md](D:/test/agent/record-expenses/RecordExpenses/doc/progress.md)
- Agent 工作指引：[AGENT_GUIDE.md](D:/test/agent/record-expenses/RecordExpenses/AGENT_GUIDE.md)
