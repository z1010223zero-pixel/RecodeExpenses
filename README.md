# RecordExpenses

`RecordExpenses` 是一个基于原生 Android（Java 17 + Kotlin + Jetpack Compose）的个人记账与轻手帐应用。当前项目按照 [doc/prd.md](doc/prd.md) 推进，已完成 V1 核心功能、V1.5 增强能力、V2 智能记账能力、桌面微件以及**多设备自带云（坚果云 / 自定义 WebDAV / S3 兼容协议）自动双向同步**，界面已全面迁移至 Material 3 Compose。

## 当前状态

- **产品阶段**：V1 / V1.5 / V2 全量功能与多端云同步闭环（含阶段一至阶段九共 **81 项**代码修复、UI 焕新与功能升级）
- **数据库版本**：Room Schema **v8**（支持多账本、手帐与灵感、周期提醒、回收站、转账、标签、支付账户、账单票据图片，并建有复合索引）
- **UI 架构**：`Activity/Fragment 宿主 + Jetpack Compose (Material 3) + ViewModel (Coroutines) + UseCase + Repository + Room`
- **进度与审查记录**：详见 [doc/progress.md](doc/progress.md) 与 [REVIEW_FIXES.md](REVIEW_FIXES.md)

## 已落地功能范围

- **多设备云端自动同步（BYOC：坚果云 / 自定义 WebDAV / S3 兼容对象存储）**：
  - ☁️ **三合一协议支持（`CloudStorageClient` + `CloudSyncPolicy`）**：零重型 SDK 依赖，原生支持**坚果云 WebDAV**（内置默认服务器地址 `https://dav.jianguoyun.com/dav/`，`MKCOL` 自动建目录）、**自定义 WebDAV**（Nextcloud / 群晖 NAS / Alist）以及 **S3 兼容对象存储**（AWS S3 / Cloudflare R2 / 阿里云 OSS / 腾讯云 COS / MinIO，基于标准 AWS Signature V4 `HMAC-SHA256` 签名）
  - 🔄 **多端双向去重合并（`CloudSyncManager`）**：基于账单与手帐唯一业务指纹（日期 + 类型 + 分类 + 分值金额 + 备注 + 账本名），先从云端拉取并增量合并其他设备新增的账单、手帐与图片，再将合并后的全量包上传回云端，多台设备登录同一云账号不会产生重复账单或互相覆盖丢数据
  - ⚡ **自动后台同步（`CloudSyncWorker`）**：支持记账保存后静默后台同步与 `WorkManager` 周期联网同步；云端应用密码与 S3 SecretKey 独立存储于加密排除备份的 `secure_prefs`
- **快速记账与定点数精度**：
  - 支持支出、收入、账本间转账；内置自定义圆角金额键盘、历史日期与时间自由补录、`＋ 再记一笔` 连续录入、保存后顶部 `撤销` Snackbar
  - 支持**支付账户维度（`💳 微信 / 支付宝 / 银行卡 / 现金`）**、最近使用分类前置、基于历史备注的分类自动推荐、标签（逗号分隔）、票据图片附件（最多 9 张，持久化至应用私有目录）
  - **分（Cents）级定点化运算（`MoneyMath`）**：全链路金额支持按「分（`Long`）」精确换算与累加，彻底消除 IEEE 754 浮点数二进制尾数漂移
- **智能记账（V1.5 / V2 能力）**：
  - 🧾 **票据小票 OCR 智能识别（`ReceiptOcrPolicy`）**：从票据/小票文本自动提取实付金额、商户名称、支付方式与推荐分类并一键预填草稿
  - 🎤 **语音记账（`VoiceEntryPolicy`）**：中文口语数字（含十/百/千/万/亿）与分类自动提取
  - 🤖 **AI 解析记账（`AiEntryPolicy`）**：接入 OpenAI 兼容 `chat/completions` 接口，粘贴文本自动解析收支方向、金额、分类与备注草稿
  - 🔔 **支付通知监听（`PaymentNotificationPolicy`）**：监听微信/支付宝/云闪付支付通知，60 秒去重后推送本地提醒，点击一键带入记账页预填（自动识别对应支付账户）
- **桌面快捷记账小组件（AppWidget）**：
  - 4×1 桌面微件（`QuickRecordWidgetProvider`），实时展示**今日支出、当前账本本月支出与月度预算进度**，提供 **「＋ 记一笔」** 与 **「🎤 语音」** 一键直达入口
- **明细、月度预算与账单**：
  - 按月明细列表、边缘二次滑动切月、金额隐藏开关、首页顶栏一键切换单账本或「全部账本（汇总视图）」
  - **月度预算与超支预警（`BudgetPolicy`）**：支持按账本独立设置月度预算，首页顶卡内嵌预算进度条，实时计算已用占比、剩余预算与剩余日均可支配金额，支持正常 / 接近上限（`≥80%`） / 已超支（`≥100%`）三级动态变色提醒
  - 当月账单按分类、备注、支付账户或 `#标签` 实时搜索过滤
  - 单击账单快速修改金额、长按菜单（查看含票据详情 / 完整修改金额、分类、时间、支付账户、备注与标签 / 删除）
  - 7 天回收站（JSON 快照保真恢复，含转账账本、标签、支付账户与票据图片）
  - 月账单 / 年账单汇总（严格排除转账记录，保持收支统计口径一致）
- **图表分析**：
  - 支持**历史周 / 月 / 年自由前后切换**（`◀ 上一期 · 当前周期 · 下一期 ▶`），随时回溯任意历史周期与对应上期环比
  - 分类占比（MPAndroidChart 环形饼图 `PieChart` + 可视化进度条排行榜）、周/月/年趋势折线图、上期环比涨跌、高消费日 Top 5、单日分类超近 30 天日均 1.8 倍异常消费提醒
- **发现页手帐**：
  - 全部 / 灵感（聊天流 + 日期分隔） / 日记（按日聚合）三视图，支持 5 种心情标签选择（`😊 开心` / `😌 平静` / `🤩 兴奋` / `😴 疲惫` / `😟 焦虑`）、图文混排内联发送
  - **可展开 7 列月历/周历网格视图（含每日心情 Emoji 与 `📷` 图标标记）**
  - 支持点击任意日记卡片或灵感气泡**查看当日收支摘要、编辑内容/心情或删除记录**，支持全屏图片预览与关键字转义搜索
- **CSV 筛选导出与全量 ZIP 备份恢复**：
  - **按范围筛选导出 CSV（`ExportCsvScopeDialog`）**：支持按时间范围（本月 / 本年 / 全部时间）与账本范围（仅当前账本 / 全部账本）导出 7 列无损 CSV（`日期,分类,类型,金额,备注,账本,标签`）
  - **全量带图 ZIP 备份与恢复（`BackupArchiveManager`）**：一键打包全量账单 CSV、手帐与灵感 JSON 及 `filesDir/images` 下的全部原图至单个 `.zip` 文件，并支持跨设备完整恢复
  - **智能 CSV 导入**：兼容 5 列、7 列本机格式与 6 列第三方账单（UTF-8 / GBK 编码与多行引号字段）、SHA-256 文件指纹防重复导入警告、导入前预览、单事务批量入库、失败行重试与错误报告导出
- **安全与提醒**：
  - PBKDF2-HMAC-SHA256 加盐 PIN 启动锁（兼容旧无盐哈希自动升级、错误次数指数退避锁定、后台/息屏亮屏闸门、外部选择器免锁、`FLAG_SECURE` 防截屏泄露）
  - 每日定时记账提醒 + 周期提醒（按月几号 / 每 N 天，支持错期补发）

## 技术栈

- **语言**：Java 17 + Kotlin 2.2.21
- **UI**：Jetpack Compose（BOM `2024.06.00`，Material 3）+ MPAndroidChart（`AndroidView` 互操作）+ RemoteViews AppWidget
- **架构**：`Activity/Fragment + Compose Screen + ViewModel + UseCase + Repository + Room`
- **数据库**：Room 2.6.1（当前 `version = 8`，导出 Schema 位于 `app/schemas/`）
- **后台任务**：WorkManager 2.9.0 + Coroutines 1.7.3 + ProcessLifecycleOwner
- **构建**：Gradle 8.13 + Android Gradle Plugin 8.13.2（启用 Release R8 `minifyEnabled` + `shrinkResources` 与 `proguard-rules.pro`）
- **SDK 版本**：`minSdk 24`（Android 7.0）/ `compileSdk 35` / `targetSdk 35`（Android 15）

## 关键目录与入口

- **应用入口与安全锁闸门**：[RecordExpensesApp.kt](app/src/main/java/com/example/recordexpenses/RecordExpensesApp.kt)、[AppContainer.kt](app/src/main/java/com/example/recordexpenses/AppContainer.kt)
- **云端同步引擎**：[CloudStorageClient.kt](app/src/main/java/com/example/recordexpenses/sync/CloudStorageClient.kt)、[CloudSyncManager.kt](app/src/main/java/com/example/recordexpenses/sync/CloudSyncManager.kt)、[CloudSyncWorker.kt](app/src/main/java/com/example/recordexpenses/sync/CloudSyncWorker.kt)
- **桌面快捷小组件**：[QuickRecordWidgetProvider.kt](app/src/main/java/com/example/recordexpenses/widget/QuickRecordWidgetProvider.kt)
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
- **领域策略（纯函数可单测）**：`app/src/main/java/com/example/recordexpenses/domain/`（`RecordTransactionUseCase`、`CloudSyncPolicy`、`MoneyMath`、`BudgetPolicy`、`ReceiptOcrPolicy`、`PinLockPolicy`、`VoiceEntryPolicy`、`AiEntryPolicy`、`PaymentNotificationPolicy`、`CategoryLearningPolicy`、`AnomalyPolicy`、`CycleReminderPolicy`、`ReminderTimePolicy`）
- **数据与备份持久化**：[AppDatabase.java](app/src/main/java/com/example/recordexpenses/database/AppDatabase.java)、[DatabaseProvider.java](app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java)、[ExpenseRepository.java](app/src/main/java/com/example/recordexpenses/ExpenseRepository.java)、[JournalRepository.java](app/src/main/java/com/example/recordexpenses/JournalRepository.java)、[ReminderRepository.java](app/src/main/java/com/example/recordexpenses/ReminderRepository.java)、[DataTransferManager.java](app/src/main/java/com/example/recordexpenses/DataTransferManager.java)、[BackupArchiveManager.kt](app/src/main/java/com/example/recordexpenses/BackupArchiveManager.kt)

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
