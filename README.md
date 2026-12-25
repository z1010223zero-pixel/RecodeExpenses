# RecordExpenses

`RecordExpenses` 是基于 Java 17、Kotlin 和 Jetpack Compose 的 Android 个人记账与手帐应用。产品需求见 [doc/prd.md](doc/prd.md)。

## 当前状态

- **当前版本**：1.3.0-rc3（versionCode 5），仅供候选版本测试，详见[商用验收记录](doc/release-readiness.md)。
- **数据库版本**：Room Schema **v10**（支持多账本、手帐与灵感、周期提醒、回收站、转账、标签、支付账户、账单票据图片，并建有复合索引）
- **UI 架构**：`Activity/Fragment 宿主 + Jetpack Compose (Material 3) + ViewModel (Coroutines) + UseCase + Repository + Room`
- **进度与审查记录**：详见 [doc/progress.md](doc/progress.md) 与 [REVIEW_FIXES.md](REVIEW_FIXES.md)

## 从旧版升级

1. 先在旧版各设备分别导出 ZIP 并妥善保管。升级后 Room 将账单按十进制四舍五入转换为整数分，保留账单 ID 和票据关联。不要直接降级安装。
2. 选定一台主设备，核对账单后设置口令，先导出加密备份，再执行首次双向同步。
3. 其他设备从空账本开始，配置相同口令、服务与路径，先执行仅拉取。已有独立历史的设备不会自动推断记录身份，直接合并可能重复。不要为此清空唯一副本。
4. 验证后再开启自动同步。修改口令不会重加密旧文件；更换口令请保留旧口令并使用新路径。明文 CSV 仅用于交换，不作为安全备份。

## 已落地功能范围

- **多设备云端自动同步（BYOC：坚果云 / 自定义 WebDAV / S3 兼容对象存储）**：
  - 支持配置 HTTPS WebDAV 或 S3 兼容接口。跨设备使用前，请先验证服务器支持强 ETag 和条件写入；仅拉取无需 ETag。
  - **加密同步**：每个设备在本地维护上次同步基线，按记录 ID 传播新增、编辑与删除。两端同时修改时停止自动合并，手动双向同步可选择保留本机或云端版本。云端路径自动追加 `.sync-v1`，不读取或覆盖旧 ZIP。真实服务的条件写入兼容性仍待验证。
  - 自动同步默认关闭，升级后需重新开启。先在设置中创建至少 12 位的备份口令并另行保管。所有设备使用同一口令；本机凭据通过 Android Keystore AES-GCM 保护，遗失口令无法找回。
- **快速记账与定点数精度**：
  - 支持支出、收入、账本间转账；内置自定义圆角金额键盘、历史日期与时间自由补录、`＋ 再记一笔` 连续录入、保存后顶部 `撤销` Snackbar
  - 支持**支付账户维度（`💳 微信 / 支付宝 / 银行卡 / 现金`）**、最近使用分类前置、基于历史备注的分类自动推荐、标签（逗号分隔）、票据图片附件（最多 9 张，持久化至应用私有目录）
  - **分（Cents）级定点化运算（`MoneyMath`）**：Room 的账单金额以整数分保存，SQL 汇总先按分累加，显示时再转换成元。部分界面、输入和统计接口仍使用 Double。
- **智能记账（V1.5 / V2 能力）**：
  - **中文图片识别**：在记账页选择票据后点击“识别这张票据”，核对商户、支付方式和金额，再点击“填入草稿”。仅保存图片无需识别。多图时按张选择，不自动汇总；金额不明确时应手工填写。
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
- **CSV 筛选导出与加密备份恢复**：
  - **按范围筛选导出 CSV（`ExportCsvScopeDialog`）**：支持按时间范围（本月 / 本年 / 全部时间）与账本范围（仅当前账本 / 全部账本）导出 7 列 CSV（`日期,分类,类型,金额,备注,账本,标签`）
  - **本地加密备份**：新 `.rebk` 使用 PBKDF2-HMAC-SHA256（600,000 次）与 Tink 流式 AES-256-GCM-HKDF；可导入 RC2 旧加密备份和更早的 ZIP。账单 CSV、扩展字段、手帐和关联图片合计最多 512 MiB（解压后），每个文本条目 8 MiB，最多 4096 个条目。请预留临时文件空间。云端仍使用 RC2 协议，压缩上限 32 MiB。备份不包含预算、提醒、回收站、未使用的账本或设置。
  - **智能 CSV 导入**：兼容 5 列、7 列本机格式与 6 列第三方账单（UTF-8 / GBK 编码与多行引号字段）、SHA-256 文件指纹防重复导入警告、导入前预览、单事务批量入库、失败行批量重试、单行编辑重试与错误报告导出
- **安全与提醒**：
  - PBKDF2-HMAC-SHA256 加盐 PIN 启动锁（兼容旧无盐哈希自动升级、错误次数指数退避锁定、后台/息屏亮屏闸门、外部选择器免锁、`FLAG_SECURE` 防截屏泄露）
  - 每日定时记账提醒 + 周期提醒（按月几号 / 每 N 天，支持错期补发）

## 隐私与数据管理

设置中可查看数据位置、联网说明和清除本机数据的系统入口。清除前请另行保管口令和备份；此操作不会删除云端文件和导出副本。不要将口令和文件存放在一起。

票据识别使用随包安装的中文模型。根据 [ML Kit 隐私说明](https://developers.google.com/ml-kit/terms)，图像及识别结果在本机处理，SDK 可能向 Google 发送使用与性能指标；不能将此应用描述为全程不联网。AI 和语音是独立的可选服务。

## 技术栈

- **语言**：Java 17 + Kotlin 2.2.21
- **UI**：Jetpack Compose（BOM `2024.06.00`，Material 3）+ MPAndroidChart（`AndroidView` 互操作）+ RemoteViews AppWidget
- **架构**：`Activity/Fragment + Compose Screen + ViewModel + UseCase + Repository + Room`
- **数据库**：Room 2.6.1（当前 `version = 10`，导出 Schema 位于 `app/schemas/`）
- **后台任务**：WorkManager 2.9.0 + Coroutines 1.7.3 + ProcessLifecycleOwner
- **构建**：Gradle 8.13 + Android Gradle Plugin 8.13.2（启用 Release R8 `minifyEnabled` + `shrinkResources` 与 `proguard-rules.pro`）
- **SDK 版本**：`minSdk 24`（Android 7.0）/ `compileSdk 36.1` / `targetSdk 36`（Android 16）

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

调试包使用 `.debug` 后缀，数据与正式包隔离。

```bash
./gradlew :app:lintDebug :app:testDebugUnitTest
./gradlew :app:assembleDebug :app:assembleRelease :app:bundleRelease
./gradlew :app:connectedDebugAndroidTest
```

## 参考文档

- 产品方案：[doc/prd.md](doc/prd.md)
- 开发进展：[doc/progress.md](doc/progress.md)
- 代码审查与修复记录：[REVIEW_FIXES.md](REVIEW_FIXES.md)
- Agent 协作指引：[AGENT_GUIDE.md](AGENT_GUIDE.md)
- 打包与签名说明：[RELEASE.md](RELEASE.md)

### 资产与升级

使用同包名、同签名的新版 APK 覆盖安装，保留应用数据。Room 9 → 10 新增 asset_openings 表，不重写历史账单。首次打开「我的」或导出完整备份时，应用从旧版私有文件 bee-data.json 中读取蜜蜂账本的期初余额。已有期初余额时跳过导入，原始文件保留。净资产按人民币分计算，未指定账户的收支及转入款归入默认账户。

换机或清除数据前，请先用新版导出加密完整备份并妥善保存口令。新版完整备份包含 assets-v1.json，恢复遇到同名账本期初余额冲突时会取消本次恢复。旧版备份、CSV 和多设备云同步不含期初余额。请勿降级或卸载后再安装。

### Google Drive 每日快照

在设置中先保存备份口令，再开启 Google Drive 每日加密备份。正式签名和包名必须与 Google Cloud 的 Android OAuth 客户端匹配，需 Google Play 服务与 Drive API。授权范围仅为 drive.file。应用会在「我的云端硬盘」创建「记账助手 · 每日加密备份」私有目录。

WorkManager 每 6 小时检查一次本地日期，首次运行即备份，每个自然日生成一份。系统休眠、后台限制可能推迟执行。手动「立即新增备份」另存新版本。导出后先解密校验，上传采用新建文件，逐份核对所有权、共享状态、目录和 SHA-256 后才移除本机队列副本。失败保留密文，后续任务补传。暂停不会清空队列或删除历史。请关注上次成功时间和云盘空间，不要共享或删除目标目录。

恢复前先保存现状。下载所需日期的 .rebk，使用当时的口令在空白环境验证。现有「合并恢复」会与本机数据合并，不能把已有账本直接回滚到某天。请分开保存历次口令。
