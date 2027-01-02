# RecodeExpenses 进展文档

- 更新时间：2027-01-02
- 当前版本：`1.3.0-rc16`（`versionCode = 18`）· Room Schema `v10` · 分支策略：`main` 受保护（工作分支 `ai-team/*` / `feature/*`）

## RC15 draft → RC16 验收门禁修复（2027-01-02）

- `v1.3.0-rc15`（`versionCode = 17`）draft 模拟器验收拦截到两项真实问题，已保留不可变 tag 并废弃未发布 draft，升级为 `v1.3.0-rc16`（`versionCode = 18`）：
  - `RecordScreen`：移除 `if (!noteFocused)` 分支中误重复渲染的第二份 `noteSuggestions` 胶囊行（保证 `隐藏常用备注` 仅出现 1 处）；在 `AmountPanel` 新增 `BackHandler(enabled = noteFocused)` 与备注框 `.onPreviewKeyEvent`（处理 `Key.Enter` / `Key.NumPadEnter`），按实体回车或返回键即可清除焦点、触发分类推荐并恢复键盘与「完成」按钮。
  - `scripts/run_emulator_acceptance.py`：移除 `KEYCODE_ENTER` 后多余的 `hide_ime()`，并将 `04b-cand-note-suggestions` 断言收紧为 `text="Coffee"` 严格出现 `1` 次。

## RC14 draft → RC15 视觉审校修复（2027-01-02，随 RC16 一并发布）

- `v1.3.0-rc14`（`versionCode = 16`）draft 截图审校发现 `DateTimePickerSheet` 标题孤字折行（`选择日期与时` / `间`），已保留不可变 tag 并废弃未发布 draft，升级为 `v1.3.0-rc15`（`versionCode = 17`）：
  - `DateTimePickerSheet`：实时时间预览移至单行标题「选择日期与时间」下方作为副标题，快捷日期胶囊行增加横向滚动防折行。
  - `scripts/run_emulator_acceptance.py`：改用 `android.widget.EditText` 定位备注输入框并发送 `KEYCODE_ENTER`，完成 `"Coffee"` 常用备注胶囊闭环断言。

## RC13 → RC14 常用备注与统一 Material 3 选择器（2027-01-02，随 RC16 一并发布）

- **历史常用备注一键点选**（零数据库迁移）：新增 `NoteFrequency`、`ExpenseDao.frequentNotes`、`NoteSuggestionPolicy`（分类优先 Top 5、频次+最近时间排序、过滤空串/超 24 字、实时输入联想、长按隐藏并持久化至 `ProfileStore`）及 `NoteSuggestionPolicyTest`，接入记账页 `AmountPanel` 与首页编辑备注弹窗。
- **全应用统一 Material 3 选择器与底部 Sheet**（删除 `DatePickerDialogs.java`，全仓清零 `DatePickerDialog` / `TimePickerDialog` / `NumberPicker` / `appcompat.AlertDialog`）：新增 `DatePickerPolicy` + `DatePickerPolicyTest` 与 `ui/common/DateTimePickerSheets.kt`（`MonthPickerSheet`、`YearPickerSheet`、一体化 `DateTimePickerSheet`），并统一设置页提醒时间、我的页账本切换、首页切账本/长按菜单及记账转账目标为圆角 `ModalBottomSheet`。
- **依赖与验证**：合并 PR `#70`（`androidx.viewpager2 1.1.0`），关闭 PR `#71`（AGP 9.5.3）并添加 `.github/dependabot.yml` 忽略规则；本地通过 **54 套 / 318 项 JVM 单测（0 失败/错误/跳过）**、Lint **0 错误**（133 警告 / 14 提示）、Kotlin **0 警告**；验收脚本新增 `MonthPickerSheet`、`"Coffee"` 备注胶囊与 `DateTimePickerSheet` 校验。

## RC12 draft → RC13 视觉审校修复（2026-12-31）

- `v1.3.0-rc12`（`versionCode = 14`）draft 模拟器验收通过但人工截图审校发现 2 处布局裁切/折行，已保留 git tag 并废弃未发布 draft，升级为 `v1.3.0-rc13`（`versionCode = 15`）：
  - `ChartsScreen`（`PeriodComparisonCard`）：移除柱图容器固定 `104.dp` 高度并显式设置 `lineHeight`，修复底部 X 轴月份/周/年标签裁切；验收脚本新增 X 轴月份标签断言。
  - `AssetCards`：收紧账户行间距、编辑按钮宽度调为 `36.dp`、期初副标题设为 `11.sp` 单行省略，修复 `期初 ¥1,035.05` 折行。

## RC11 → RC12 更新摘要（2026-12-31，随 RC13 一并发布）

- **资产余额一键校准（`AssetOverview`、`AssetCards`）**：新增 `requiredOpeningForTarget` / `withTargetBalance`（`Math.subtractExact` 溢出保护）；`OpeningEditor` 升级为 `按当前余额校准 / 按期初余额设置` 双模式，输入实际余额即可反推期初并实时预览（累计流水变化、反推期初、校准后余额、净资产），不新增收支记录且保留并发校验。
- **图表多期对比柱状卡片（`ExpenseRepository`、`StatsRepository`、`ChartsScreen`）**：`ChartData` 新增 `periodComparisons`（保留 7/8 参兼容构造），基于整数分查询近 6 周 / 近 6 个月 / 近 5 年对比（严格排除转账 `type = 2`），纯 Compose M3 `PeriodComparisonCard` 支持高亮本期与点选查看精确金额/较本期涨跌。
- **记账算式窄屏排版优化（`RecordScreen`）**：计算算式（如 `25.8 − 3 + 0.25`）单独置顶右对齐可横滚展示，避免 ~320dp 窄屏与总金额挤占截断开头数字。
- **已并入 `main` 的 P2 修复与依赖升级**：包含 `#56`（支付通知过滤与 SHA-256 `DedupeCache`）、`#57`（CSV 3 轮不动点账本解析）、`#58`（云同步 `__opening_ledgers__` 账本重命名识别）及 PR `#33`（`kotlinx-coroutines-android 1.11.0`）。
- **测试与验收**：本地通过 **52 套 / 310 项 JVM 单测（0 失败/错误/跳过）**、Lint **0 错误**（131 警告 / 14 提示）；升级 `scripts/run_emulator_acceptance.py` 覆盖算式 `25.8` 未截断、`近6个月对比` 卡片与微信余额校准闭环（`RC11 -> RC12`）。

## RC10 → RC11 更新摘要（2026-12-30）

- **图表趋势笔数、概览指标条与分类下钻排序（`9dd6188`）**：`ChartPoint` 增加交易笔数 `count`（保留双参构造兼容），折线图点选显示 `日期 · N笔 · ¥金额` 且支持点击状态胶囊清除高亮；`SummaryCard` 增加单行紧凑指标条（笔数 / 笔均 / 首位分类占比）；`CategorySheet` 增加 `按时间 / 按金额` 排序切换、`AccountBadge` 与单笔占比；收紧 `SegmentedRow`（38dp）与折线图高度（144dp），统一显式 `Locale.CHINA`。
- **极窄屏（~320dp）头部精细化**：`BillScreen` 标题「账单」单行不折行（年份选择与月/年切换下移为独立控制行）；`DetailsScreen` 收紧顶部间距与图标按钮宽度（`36.dp`），避免「个人账本」截断；`RecordScreen` 工具胶囊行支持横向滚动，避免「今天」「语音」截断。
- **验收与测试**：新增 `StatsRepositoryTest` 分桶笔数与下钻排序单测（**52 套 / 297 项 JVM 单测全绿**、Lint **0 错误**）；`scripts/run_emulator_acceptance.py` 升级为 `RC10 -> RC11` 同数据前后对比截图与 `CategorySheet` 下钻排序断言。

## RC9 → RC10 更新摘要（2026-12-30）

- **首页总览、账单日历、消费月报与跨月搜索（`9290b09`、`9afe3ff`）**：重构首页头部指标区与快捷入口（账单、日历、预算、图表、月报），新增「全部 / 支出 / 收入」筛选栏实时重算单日小计与净额（严格排除转账）；新增可重试跨月全局搜索、`LedgerCalendar`（周一起始、未来日期防护、「记到这天」）、`MonthlyReport`（分精度汇总、每日柱图、峰值日与 Top 5 分类），以及长按明细「照此记一笔」（`RepeatEntry`）。
- **年/月账单、图表下钻、账户期初与计算器键盘**：`BillScreen` 升级为可横滚表格视图并支持隐私掩码实时刷新与年/月跳转；`ChartsScreen` 支持折线图点选与分类明细下钻（`CategorySheet`）；新增 `AssetOverview` / `AssetOverviewStore`、深浅色自适应 `AccountBadge`、并发安全的期初余额编辑弹窗与账户流水抽屉；记账键盘升级为 `CalculationKeypad`（实时 `+`/`−` 算式与分类型草稿保持）与可搜索/新建账户的 `AccountPicker`。
- **发布门禁与测试**：本地验证 **52 套 / 296 项 JVM 单测全绿（0 失败/0 跳过）**、Lint **0 错误**；`.github/workflows/release.yml` 增加 tag/versionName 一致性、上海权威证书、`aapt2` badging 强校验及 `draft` 候选预发布机制，并新增 `.github/workflows/release-acceptance.yml` 隔离模拟器升级与关键流程冒烟工作流。

## RC8 → RC9 更新摘要（2026-12-30）

- **Google Drive 每日加密备份状态机加固（`#41`，PR `#45`、`#49`、`#50`、`#52`、`#54`、`#55`）**：将启用/清理权威状态隔离至独立持久化状态文件，与 `SharedPreferences` 元数据解耦；`stateLock` 与磁盘提交解耦，跨进程保留 `cleanupPending`，停用时协调活跃 `DailyWorker` 并核验旧清理完成后才允许新上传。
- **记账草稿隔离与票据重试防重（`#34`、`#35`、`#36`、`#37`，PR `#43`、`#44`、`#46`、`#47`、`#48`）**：按收支/转账隔离全部草稿字段（含账户与日期），为分类与转账目标加载引入请求代际与类型归属守卫，在票据重试/重建期保留原始 `expenseId` 并防重复保存；提升 WCAG AA 对比度与显式支付账户选择体验。
- **更新安全、同步、WebDAV、CSV 与预算精度（`#38`、`#39`、`#40`、`#42`，PR `#44`、`#45`、`#51`、`#53`）**：应用内更新强制 fail-closed SHA-256 与 APK 结构校验；补齐期初余额三路合并基线、WebDAV 逐段 URI 编码、CSV 导入原子建账本、`BudgetPolicy` 精确分运算与非有限值过滤，以及全工程 Kotlin 编译警告清零。

## RC6 后的开发分支（已并入 RC7–RC8）

- #14：手帐图片 ID 按 900 分批，删除需二次确认；删除提交后检查账单、手帐和回收站引用，再回收无引用的候选文件。
- #15、#16：统计按整数分聚合，趋势键固定语言环境；图片预览与 OCR 共用方向校正和采样策略。
- #17：拆出统计与分类逻辑，设置页导入重试通过 StateFlow 和 SavedStateHandle 保存。超过 250 行或 24000 个序列化字符的报告只保留提示；中断写入不会自动重试。交易、账本和回收站仍需继续拆分。
- 家服验证：31 套 JVM 测试、200 项通过，Debug APK 构建及 Android 测试 Kotlin 编译通过。未连接设备，待验证实际屏幕旋转、进程重建、相册方向和文件回收。

## 当前基线总览（1.3.0-rc6）

RC5 修复附件同步与回收站迁移。RC6 新增设置中的数据完整性检查、单图修复和同步基线确认，禁止跨账号搜索基线。
- **构建与技术栈**：Java 17 + Kotlin 2.2.21，Jetpack Compose + Material 3（BOM `2024.12.01`），MPAndroidChart，Room `2.6.1`（`version = 10`），WorkManager `2.9.0`，Tink `1.24.0`，ML Kit 中文文字识别 `16.0.1`；AGP `8.13.2` + Gradle `8.13`，`minSdk 24` / `compileSdk 36.1` / `targetSdk 36`。
- **架构分层**：`Activity/Fragment 宿主 + Compose Screen + ViewModel (viewModelScope / launchIo) + domain/*Policy / UseCase + Repository + Room`。
- **数据模型（Room v9）**：`1→9` 迁移链完整。`expenses` 表以 `amountCents` 整数分持久化（`MIGRATION_8_9` 使用 `MoneyMath.toCents` 按 `HALF_UP` 十进制舍入回填旧数据，SQL 先按分聚合后再除以 `100.0`），新增 `sync_checkpoint` 表维护多端同步作用域基线与删除标记映射。
- **质量与验收门禁**：`.github/workflows/android-ci.yml` 在 `push` / `pull_request` 自动运行 `:app:testDebugUnitTest` 与 `:app:assembleDebug`；`.github/workflows/android-migration-test.yml` 负责 PR 迁移与仪器化测试。商用验收状态与上线前清单详见 [商用验收记录](release-readiness.md)。

---

## 阶段性演进里程碑（P1–P6 + Compose + RC1–RC4）

### 1. 远端合并与 P1 异步收口（2026-10）
- 合并 `feature/csv-retry`、`feature/journal-image-placeholder`、`feature/migration-tests`、`refactor/p0-record-pipeline`：
  - 解析与失败行重试抽离为 `CsvExpenseParser` / `CsvRetryEngine`，`DataTransferManager` 瘦身并补齐 JVM 单测。
  - 发现页全屏图片加载失败占位与点击重试（`FullscreenImageActivity`）。
  - 引入 Kotlin 分层（`AppContainer`、`RecordTransactionUseCase`、`RoomTransactionStore`、`ui/*ViewModel`），数据库升至 Room v6 并补齐 5 个复合索引。
- **P1 收口**：剩余裸线程全部收口至 `ViewModel + viewModelScope (launchIo)`，补齐首页明细编辑弹窗（金额/类目/时间/备注）与 IO 异常边界处理。

### 2. P2–P4：PRD V1 闭环与安全锁加固
- **P2（PRD V1 缺口收尾）**：
  - 每日记账提醒（`DailyReminderWorker`）与周期提醒及错期补发（`CycleReminderWorker` / `CycleReminderPolicy`）。
  - 异常消费提醒（`AnomalyPolicy`：单日分类超近 30 天日均 1.8 倍）。
  - CSV 导入前预览与目标账本反馈；发现页灵感聊天流时间分隔与手帐详情当日收支摘要；资料导出与关于入口。
- **P3（高频核心体验）**：
  - 记账保存后顶部即时撤销 Snackbar、`＋ 再记一笔`、最近使用分类前置。
  - 7 天回收站恢复与彻底删除（`DeletedTransaction` JSON 快照）。
  - 账本间转账（Room v7 `toLedgerId`），所有收支统计严格排除 `type = 2`。
  - 发现页手帐关键字转义搜索；PBKDF2-HMAC-SHA256 加盐 PIN 启动锁（`PinLockPolicy`）。
- **P4（锁屏闸门与转账兼容性）**：
  - `RecordExpensesApp` 接入 `ProcessLifecycleOwner` 与 `ACTION_SCREEN_ON` 锁屏闸门，增加 `suppressNextForegroundLock` 避免外部系统选择器返回误锁，并在后台切换时启用 `FLAG_SECURE`。
  - CSV 导入导出支持 `转入:账本名` 转账行编码与失败重试保真。

### 3. P5–P6：V1.5 与 V2 智能记账能力
- **P5（V1.5 能力）**：
  - 图表周期环比与高消费日 Top 5、基于历史备注的自动分类推荐（`CategoryLearningPolicy`）。
  - 账单票据图片附件（Room v8 新增 `expense_images` 表与 `index_expense_images_expenseId`）与逗号分隔标签（`tags`）。
- **P6（V2 能力）**：
  - 语音记账（`VoiceEntryPolicy`：中文口语数字与分类提取）。
  - 大模型文本自动解析记账（`AiEntryPolicy` + `AiChatClient` OpenAI 兼容接口）。
  - 实验性支付通知监听（`PaymentNotificationPolicy` + `PaymentNotificationListenerService`，60 秒去重并自动识别支付账户）。

### 4. Jetpack Compose Material 3 全量迁移与二轮代码审查（2026-11）
- 全量页面从旧 XML/Controller 迁移至 Jetpack Compose Material 3（回收站试点 → 锁屏/周期提醒 → 我的/设置/图表/发现 → 明细/记账/导航 → 账单/分类/账本/账户设置），移除遗留旧布局与残留 View 组件。
- 二轮代码审查与视觉升级（[REVIEW_FIXES.md](../REVIEW_FIXES.md) #49–#60）：修复票据主键回填、`copyExpense` 字段保真、年账单排除转账、系统选择器免锁、回收站票据快照恢复与 AI 跨类型回填竞态；统一云灰/纯白/琥珀金高对比度配色与双色矢量分类徽章。

### 5. 阶段五–九：高频闭环、精度治理与云端同步（2026-11，#61–#81）
- **多账本与预算**：全账本汇总视图（`ALL_LEDGERS_ID = -1L`）与首页一键切账本；按账本独立月度预算、日均可用额度与三级超支预警（`BudgetPolicy`）。
- **图表与手帐增强**：历史周/月/年自由切换（`PeriodNavigatorBar`）+ MPAndroidChart 环形饼图；发现页可展开 7 列月历/周历网格（含心情 Emoji 与 `📷` 标记）、5 种心情标签与日记/灵感编辑删除闭环。
- **CSV / 账户 / 小组件 / Edge-to-Edge**：按时间与账本范围筛选导出 7 列 CSV（`ExportCsvScopeDialog`）与 SHA-256 文件指纹防重复导入；支付账户维度（`微信/支付宝/银行卡/现金`）；`MoneyMath` 分级定点运算；`ReceiptOcrPolicy` 票据解析；4×1 桌面快捷记账与预算小组件（`QuickRecordWidgetProvider`）；Android 15/16 Edge-to-Edge 适配。
- **多设备云端同步**：零第三方 SDK 支持坚果云 / 自定义 WebDAV（`MKCOL`/`PUT`/`GET`）与 S3 兼容协议（AWS SigV4 签名），通过 `CloudSyncManager` 与 `CloudSyncWorker`（记账后静默同步 + 6 小时联网周期同步）实现跨端同步。

### 6. 商业化预发布加固（1.3.0-rc1 → rc2 → rc3 → rc4，2026-12）
- **`1.3.0-rc1`（`82c330f`）**：合并 CSV 单行修正重试 UI 与手帐全屏图片点击重试；新增 `CredentialStore`（Android Keystore AES-GCM 绑定 `endpoint` AAD 保护凭据）；修复同秒同额账单去重计数与坏手帐导致账单/账本事务回滚。
- **`1.3.0-rc2`（`68330e1`）**：数据库升级 **Room v9**（`amount` 迁移至 `amountCents` 整数分并按 `HALF_UP` 舍入，新增 `sync_checkpoint` 表）；本地备份切换为 `.rebk` 加密格式（PBKDF2 600,000 轮 + AES-GCM）；云同步重构为基于持久 UUID、`SyncMerge` 三路合并、共同版本摘要与删除标记的冲突感知双向同步（`.sync-v1`）。
- **`1.3.0-rc3`（`d4ceb71`）**：
  - 接入 ML Kit 本机中文票据图片识别（`ReceiptRecognizer` + `ReceiptDialog`，含 EXIF 校正、4MP 降采样与人工核对填入草稿）。
  - 升级本地流式加密备份 `REBK0002`（Tink `AesGcmHkdfStreaming`，解压上限 512 MiB，兼容恢复 `REBK0001` 与旧 ZIP）。
  - 设置页新增隐私说明、ML Kit/AI/语音联网披露与系统清除本机数据入口。
- **工程收尾与 CI 完善（当前分支）**：
  - 新增 `.github/workflows/android-ci.yml` 自动运行 JVM 单测与 Debug APK 构建并归档产物。
  - 新增 `Migration8To9Test.kt` 校验 `MIGRATION_8_9` 与 `9.json` Schema 一致性及 `amountCents` 舍入回填；新增 `DataTransferManager` 纯 JVM 单元测试覆盖转账行保真、失败重试与 CSV 往返。
  - 清理根目录遗留 `window_dump.xml`，同步 `README.md`、`AGENT_GUIDE.md`、`doc/progress.md` 与 `DatabaseMigrationTest` Javadoc 至 Room v9 / `1.3.0-rc3`。
- **`1.3.0-rc4`（`e8f879e` – `10287cf`）**：
  - 修复 Android 7.0/7.1 PIN 锁缺失 `PBKDF2WithHmacSHA256` 降级与并发双击竞态（抽离 `Pbkdf2Sha256`、`PinVerifyGuard` 与 `LockScreen` `verifying` 态，#8）。
  - 强化 `BackupArchiveManager` 与 `SyncBook` 对可空 `Expense.date`、缺失转账目标账本与失效/`content://` 图片引用的容错（#9）。
  - 补齐账本唯一性校验、重命名与安全迁移删除界面（#10）；新增 S3 Virtual-Hosted-Style 与 AWS SigV4 支持（#11 第一阶段）；统一 `createDayRange` 修复单日 `BETWEEN` 零点 +1ms 边界问题（#13）；加固 `android-migration-test.yml` 模拟器等待、`release.yml` 分步打包与 `dependabot.yml`（#12），JVM 单测扩充至 27 套 / 181 项。

---

## 待验证与后续演进（对齐商用验收清单）
1. **真机与多版本回归**：覆盖 Android 7、13、15、16 真机（含 `1.3.0-rc2` → `rc3` 覆盖升级、Release R8 混淆包实测、弱网与进程回收）。
2. **实拍 OCR 与大容量恢复**：补充倾斜、反光、复杂优惠实拍票据测试，以及接近 512 MiB 实拍图库在低存储设备上的流式备份恢复演练。
3. **云同步实测与冲突优化**：使用隔离账号实测坚果云 / WebDAV / S3 的强 ETag 与条件写入（`If-Match` / `If-None-Match`）；完善逐笔冲突选择 UI 与 tombstone 回收策略。
4. **架构与精度收口**：继续按领域拆分 `ExpenseRepository`，并将剩余界面、CSV 与统计接口中的 `Double` 金额逐步收敛至 `Long` 分（`amountCents`）。

---

## 早期阶段归档（Sprint 1–4，2026-04 历史记录）
<details>
<summary>展开查看 Sprint 1–4 原始实施明细（2026-04-08 至 2026-04-12）</summary>

### Sprint 1（2026-04-08）：数据层与架构地基
- Room DB 从 v2 升至 v3，新增 `ledgers`、`journals`、`journal_images`、`reminders`、`deleted_transactions`，`expenses` 补充 `ledgerId/accountName/source/status/createdAt/updatedAt`。
- 新增对应 DAO 与仓库骨架，保留 `Expense` 旧构造兼容并补种默认账本（个人账本）。

### Sprint 2：账本口径与基础流
- `ExpenseDao` 与 `ExpenseRepository` 接入活动账本口径，`ProfileStore` 增加 `active_ledger_id` 持久化，新增“账本管理”页面。
- 发现页落地手帐基础流，导入导出从 Excel 切换为 CSV（保留方法签名）。

### Sprint 3：图片、日历与迁移 CI
- 手帐接入 `journal_images` 图片落库；发现页月视图支持标记与单日跳转；CSV 导入支持错误弹窗与错误报告导出。
- 新增 `DatabaseMigrationTest` 骨架与 `.github/workflows/android-migration-test.yml`。

### Sprint 4（2026-04-09 至 2026-04-12）：交互打磨与灵感/日记分流
- 手帐详情缩略图网格 + 全屏滑动浏览、月历选中态与周起始日切换、发现页聊天流样式与头图内联输入区。
- 完成 `journals.kind` 与 `4→5` 迁移（拆分 `inspiration` 与 `diary`），兼容第三方 GBK/6 列/中文日期 CSV，新增明细长按菜单、回收站快照写入与按月边缘二次滑动切月。

</details>
