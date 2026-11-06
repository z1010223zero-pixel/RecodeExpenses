# RecordExpenses

`RecordExpenses` 是一个基于原生 Android（Java 17 + Kotlin + Jetpack Compose）的个人记账与轻手帐应用。当前项目按照 [doc/prd.md](doc/prd.md) 推进，已完成 V1 核心功能、V1.5 增强能力以及 V2 实验性能力（语音记账、AI 解析、支付通知监听），界面已全面迁移至 Material 3 Compose。

## 当前状态

- **产品阶段**：V1 / V1.5 / V2 核心链路均已落地并通过代码审查与修复
- **数据库版本**：Room Schema **v8**（支持多账本、手帐与灵感、周期提醒、回收站、转账、标签、账单票据图片，并建有复合索引）
- **UI 架构**：`Activity/Fragment 宿主 + Jetpack Compose (Material 3) + ViewModel (Coroutines) + UseCase + Repository + Room`
- **进度与审查记录**：详见 [doc/progress.md](doc/progress.md) 与 [REVIEW_FIXES.md](REVIEW_FIXES.md)

## 已落地功能范围

- **快速记账**：支出、收入、账本间转账；支持自定义金额键盘、最近使用分类前置、基于历史备注的分类自动推荐、标签（逗号分隔）、票据图片附件（最多 9 张，持久化至应用私有目录）
- **智能记账（V2 能力）**：
  - 🎤 **语音记账**：中文口语数字（含十/百/千/万/亿）与分类自动提取
  - 🤖 **AI 解析记账**：接入 OpenAI 兼容 `chat/completions` 接口，粘贴文本自动解析收支方向、金额、分类与备注草稿
  - 🔔 **支付通知监听（实验性）**：监听微信/支付宝/云闪付支付通知，60 秒去重后推送本地提醒，点击一键带入记账页预填
- **明细与账单**：
  - 按月明细列表、边缘二次滑动切月、金额隐藏开关
  - 单击账单快速修改金额、长按菜单（查看含票据详情 / 完整修改 / 删除）
  - 7 天回收站（JSON 快照保真恢复，含转账账本、标签与票据图片）
  - 月账单 / 年账单汇总（严格排除转账记录，保持收支统计口径一致）
- **图表分析**：分类占比（饼图 + 排行榜）、周/月/年趋势折线图、上期环比涨跌、高消费日 Top 5、单日分类超近 30 天日均 1.8 倍异常消费提醒
- **发现页手帐**：全部 / 灵感（聊天流 + 日期分隔） / 日记（按日聚合）三视图，支持图文混排内联发送、日历展开与月/周视图切换、全屏图片预览、关键字转义搜索与当日收支摘要
- **CSV 导入导出**：兼容 UTF-8 / GBK 编码与多行引号字段、导入前预览（行数与日期范围）、单事务批量入库、转账行编码往返、失败行重试、修复文件重导与错误报告导出
- **安全与提醒**：
  - PBKDF2-HMAC-SHA256 加盐 PIN 启动锁（兼容旧无盐哈希自动升级、错误次数指数退避锁定、后台/息屏亮屏闸门、外部选择器免锁、`FLAG_SECURE` 防截屏泄露）
  - 每日定时记账提醒 + 周期提醒（按月几号 / 每 N 天，支持错期补发）

## 技术栈

- **语言**：Java 17 + Kotlin 2.2.21
- **UI**：Jetpack Compose（BOM `2024.06.00`，Material 3）+ MPAndroidChart（`AndroidView` 互操作）
- **架构**：`Activity/Fragment + Compose Screen + ViewModel + UseCase + Repository + Room`
- **数据库**：Room 2.6.1（当前 `version = 8`，导出 Schema 位于 `app/schemas/`）
- **后台任务**：WorkManager 2.9.0 + Coroutines 1.7.3 + ProcessLifecycleOwner
- **构建**：Gradle 8.13 + Android Gradle Plugin 8.13.2
- **SDK 版本**：`minSdk 24`（Android 7.0）/ `targetSdk 34`（Android 14）

## 关键目录与入口

- **应用入口与安全锁闸门**：[RecordExpensesApp.kt](app/src/main/java/com/example/recordexpenses/RecordExpensesApp.kt)、[AppContainer.kt](app/src/main/java/com/example/recordexpenses/AppContainer.kt)
- **主导航**：[NavigationActivity.kt](app/src/main/java/com/example/recordexpenses/NavigationActivity.kt)、[MainNavScreen.kt](app/src/main/java/com/example/recordexpenses/ui/nav/MainNavScreen.kt)
- **四大主 Tab**：
  - 明细：[DetailsFragment.kt](app/src/main/java/com/example/recordexpenses/DetailsFragment.kt)、[DetailsScreen.kt](app/src/main/java/com/example/recordexpenses/ui/details/DetailsScreen.kt)、[DetailsViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/DetailsViewModel.kt)
  - 图表：[ChartsFragment.kt](app/src/main/java/com/example/recordexpenses/ChartsFragment.kt)、[ChartsScreen.kt](app/src/main/java/com/example/recordexpenses/ui/charts/ChartsScreen.kt)、[ChartsViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/ChartsViewModel.kt)
  - 发现（手帐）：[DiscoverFragment.kt](app/src/main/java/com/example/recordexpenses/DiscoverFragment.kt)、[DiscoverScreen.kt](app/src/main/java/com/example/recordexpenses/ui/discover/DiscoverScreen.kt)、[DiscoverViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/DiscoverViewModel.kt)
  - 我的：[MyFragment.kt](app/src/main/java/com/example/recordexpenses/MyFragment.kt)、[MyScreen.kt](app/src/main/java/com/example/recordexpenses/ui/mine/MyScreen.kt)、[MyViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/MyViewModel.kt)
- **记账与二级页面**：
  - 记一笔：[RecordActivity.kt](app/src/main/java/com/example/recordexpenses/RecordActivity.kt)、[RecordScreen.kt](app/src/main/java/com/example/recordexpenses/ui/record/RecordScreen.kt)、[RecordViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/RecordViewModel.kt)
  - 账单汇总：[BillActivity.kt](app/src/main/java/com/example/recordexpenses/BillActivity.kt)、[BillScreen.kt](app/src/main/java/com/example/recordexpenses/ui/bill/BillScreen.kt)
  - 分类/账本/回收站/周期提醒/设置/锁屏：[CategoryManagementActivity.kt](app/src/main/java/com/example/recordexpenses/CategoryManagementActivity.kt)、[LedgerManagementActivity.kt](app/src/main/java/com/example/recordexpenses/LedgerManagementActivity.kt)、[RecycleBinActivity.kt](app/src/main/java/com/example/recordexpenses/RecycleBinActivity.kt)、[CycleReminderActivity.kt](app/src/main/java/com/example/recordexpenses/CycleReminderActivity.kt)、[SettingsActivity.kt](app/src/main/java/com/example/recordexpenses/SettingsActivity.kt)、[LockActivity.kt](app/src/main/java/com/example/recordexpenses/LockActivity.kt)
- **领域策略（纯函数可单测）**：`app/src/main/java/com/example/recordexpenses/domain/`（`RecordTransactionUseCase`、`PinLockPolicy`、`VoiceEntryPolicy`、`AiEntryPolicy`、`PaymentNotificationPolicy`、`CategoryLearningPolicy`、`AnomalyPolicy`、`CycleReminderPolicy`、`ReminderTimePolicy`）
- **数据与持久化**：[AppDatabase.java](app/src/main/java/com/example/recordexpenses/database/AppDatabase.java)、[DatabaseProvider.java](app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java)、[ExpenseRepository.java](app/src/main/java/com/example/recordexpenses/ExpenseRepository.java)、[JournalRepository.java](app/src/main/java/com/example/recordexpenses/JournalRepository.java)、[ReminderRepository.java](app/src/main/java/com/example/recordexpenses/ReminderRepository.java)、[DataTransferManager.java](app/src/main/java/com/example/recordexpenses/DataTransferManager.java)

## 构建与测试

环境要求：JDK 17+、Android SDK（配置 `ANDROID_HOME` 或 `local.properties`）。

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
```

## 参考文档

- 产品方案：[doc/prd.md](doc/prd.md)
- 开发进展：[doc/progress.md](doc/progress.md)
- 代码审查与修复记录：[REVIEW_FIXES.md](REVIEW_FIXES.md)
- Agent 协作指引：[AGENT_GUIDE.md](AGENT_GUIDE.md)
- 打包与签名说明：[RELEASE.md](RELEASE.md)
