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

## P2 功能收尾大纲（2026-10-28 起，逐步执行、每步提交推送）

> 依据 PRD V1 范围（doc/prd.md §2.1）与 progress.md Sprint4 计划盘点，目标：V1 功能全部落地。
> 语音记账 / AI 自动入账 PRD 明确不做（V2 预留），`DraftSource.VOICE/AI_TEXT` 保持架构预留。

### P2-1 每日记账提醒（PRD §5.7.1，当前仅存开关）
- [x] 通知基建：渠道 `reminders`、通知构建（点通知直达 RecordActivity）、API 33+ POST_NOTIFICATIONS 处理
- [x] WorkManager 每日调度（`androidx.work`，时间变更 REPLACE），时间计算抽纯函数 JVM 单测
- [x] 设置页：开关接调度 + 新增「提醒时间」行（TimePicker，存 ProfileStore）

### P2-2 周期提醒（PRD §5.7.2，reminders 表/DAO 已备未用）
- [x] ReminderDao 补全（listAll/update/delete/toggle）；ReminderRepository + AppContainer 注册
- [x] 周期提醒管理页（列表/新增/删除/启停：名称 + 每月几号或每 N 天 + 备注），每日 Worker 扫描到期项通知

### P2-3 异常消费提醒（PRD §5.4）
- [x] AnomalyPolicy 纯函数（当日类目消费 > 近 30 天日均 × 1.8）+ JVM 单测
- [x] 记账成功后异步检查，触发本地通知；同日同类目只提醒一次

### P2-4 CSV 导入预览与反馈（Sprint4 计划 3）
- [x] DataTransferManager dry-run 解析：总行数/可导入数/日期范围，导入前弹预览确认
- [x] 导入完成反馈补充目标账本与时间范围（预览含日期范围，完成提示含账本名）

### P2-5 发现页收尾（Sprint4 计划 4/6/7）
- [x] 周视图跨月联动 → 评估后不做：PRD §5.5.5 只定义月历，周视图属自加增强，跨月数据集重构无真机回归手段，记录为 V1.5 候选
- [x] 「全部」页聚合 → 核对 PRD §5.5.1 已满足（diary+inspiration 混排 + 时间倒序），无缺口
- [x] 聊天流时间分隔（连续消息按日期插入分隔条）；气泡级圆角分组不做（需按位置换布局，收益低）

### P2-6 占位功能补全
- [x] 关于应用 → 关于对话框（P2-1 一并完成，Settings 侧；MyFragment 的「关于」入口同占位文案一并接入对话框？见下——MyFragment 仍为占位，因入口在「我的」页底部非核心路径，已并入本步处理）
- [ ] 账号页「导出资料」→ 导出 JSON；「退出登录」→ 确认后重置本地资料

### P2-7 技术遗留收口（T9 部分）
- [x] DetailsScreenController.refresh 请求去重（代际标记，旧响应丢弃）
- [x] DiscoverViewModel.buildImageMap → JournalRepository.listImagesByJournalIds 单次 IN 查询
- StateFlow 生命周期迁移维持 PRD §8 已确认决策（回调式），列入 V1.5 候选，不做

### 验证约定
- 每步：instabox builder 沙箱 `assembleDebug` + `testDebugUnitTest` 全绿 → commit → push
- 通知/提醒运行时行为无法在沙箱模拟，靠纯逻辑单测 + 构建验证，真机行为待用户验证

## P3 功能推进大纲（2026-10-28 起，按功能节奏逐步执行、每步提交推送）

> 依据 PRD §5.1/§5.5/§5.6 与 UI 现状盘点，V1 文案承诺但未落地的交互缺口。

### P3-1 记账体验（PRD §5.1.2/§5.1.3）
- [x] 保存后即时撤销：Snackbar 撤销入口，撤销走回收站（复用 deleteExpense 快照链路）
- [x] 保存并继续：保存成功不再立即 finish，清空金额/备注，setResult 延迟到退出
- [x] 最近使用分类前置（§5.1.2.2）：MAX(date) 分组查询 + 稳定排序，其余保持原序

### P3-2 回收站（PRD §5.1.3.3，数据层已备未用）
- [x] DeletedTransactionDao 补全 + restore（快照重建保留原 id）/purge/purgeExpired；DatabaseProvider 首用时清理过期
- [x] 回收站 Activity：列表 + 点按恢复或彻底删除；设置页数据管理卡片新增入口

### P3-3 转账（PRD §2.1 目标「收入/支出/转账」，§5.1.4 不计入收支统计）
- [x] schema v7：expenses.toLedgerId 可空列 + 6→7 迁移（MIGRATION_6_7）+ Migration6To7Test 3 个用例，7.json 入库
- [x] 记账页转账模式：三态 tab、点选转入账本、金额键盘复用；TransactionType.TRANSFER
- [x] 统计排除：明细日桶与金额渲染对 type=2 特判（⇄ 中性色），汇总查询按 type 过滤天然排除；编辑弹窗对转账降级为快速金额编辑

### P3-4 发现页手帐搜索（现有 btn_search 占位）
- [x] JournalDao.searchByContent（LIKE，限 100 条）+ 搜索对话框：日记与灵感全量搜，点按结果进详情，保留上次结果入口

### P3-5 安全锁（switch_security 开关已存偏好，无实现）
- [x] PIN 设置（两遍输入）+ 关闭验证 + LockActivity 校验页；NavigationActivity 启动校验（后台返回校验列入 V1.5 候选）

### 验证约定
- 每步：instabox builder 沙箱 `assembleDebug` + `testDebugUnitTest` 全绿 → commit → push

## P4 收尾（2026-10-28）

- [x] 后台返回锁屏校验：RecordExpensesApp 注册 ActivityLifecycleCallbacks，
  任何「进入前台」瞬间（含冷启动）且启动密码开启时盖出 LockActivity；
  NavigationActivity 的自查跳转删除（统一闸门避免双重跳转），
  LockActivity 自身恢复不重复触发
- [x] CSV 转账行兼容：导出类型列「转账」+ 备注编码「转入:账本名 [原备注]」；
  CsvExpenseParser 识别「转」关键字（TYPE_TRANSFER=2）；导入按账本名反查
  toLedgerId 落库，标记缺失或账本不存在记为失败行；预览统计自动覆盖。
  修复了原导出逻辑把转账（type=2）误标为「支出」的 bug

## P5 功能推进大纲（2026-10-28 起，V1.5 方向 + PRD §5.4 缺口，每步提交推送）

### P5-1 图表环比变化（PRD §5.4.3，当前缺失）
- [x] ExpenseRepository.createPreviousRangeForPeriod + ChartData.previousTotalAmount；图表页环比行（涨红降绿，上期无数据隐藏）

### P5-2 高消费日分布（PRD §5.4.4，当前缺失）
- [x] 高消费日 Top5：buildTopSpendDays 按日聚合（固定支出口径），图表页动态行

### P5-3 自动分类推荐（PRD V1.5「自动分类学习」轻量落地）
- [x] CategoryLearningPolicy 纯逻辑：精确备注最常用分类优先，其次双向包含（最近优先，关键词≥2字）+ 6 个 JVM 单测
- [x] 记账页备注确认后自动选中推荐分类并在金额面板标记「推荐」（转账模式跳过，用户仍可手改）

### P5-4 图片记账（PRD V1.5）
- [x] schema v8：expense_images 表（expenseId/uri/sortOrder，带索引）+ expenses.tags 列，MIGRATION_7_8 + Migration7To8Test，8.json 入库；记账页选图（≤9 张）随保存关联、明细详情弹窗展示票据、删除账单级联清理图片

### P5-5 标签（PRD §5.1.1 选填输入项）
- [x] expenses.tags 列：金额面板标签录入（逗号分隔）→ TransactionDraft/UseCase 落库，明细副标题与详情弹窗展示；CSV 导入导出不含标签（格式保持稳定）

## P6 V2 功能大纲（2026-10-28 起，PRD §2.3 预留的 V2 方向，每步提交推送）

> 现实约束：个人单机应用、无后端。公众号联动落地为「通知监听」替代实现
> （NotificationListenerService 读含支付关键词的通知），属实验性能力。

### P6-1 语音记账（DraftSource.VOICE 架构预留启用）
- [x] VoiceEntryPolicy 纯逻辑（中文数字转换 + 金额提取 + 分类最长匹配）+ 7 个 JVM 单测
- [x] 记账页语音入口（金额面板）：ACTION_RECOGNIZE_SPEECH → 自动填金额/分类/备注，无识别服务容错提示

### P6-2 大模型自动记账（DraftSource.AI_TEXT 架构预留启用）
- [x] 设置页 AI 配置（endpoint/model/apiKey 存 ProfileStore，OpenAI 兼容）；AiChatClient（HttpURLConnection）+ AiEntryPolicy（prompt 构造/响应提取/草稿规整纯逻辑 9 个单测，testImplementation 引入真实 org.json）
- [x] 记账页 AI 解析入口：文本 → 草稿确认弹窗 → 填表单（自动切收支 tab）；未配置引导设置，失败容错

### P6-3 支付通知监听（公众号联动的替代实现，实验性）
- [x] `PaymentNotificationPolicy`：包名白名单（微信/支付宝/云闪付）+ 收支关键词 + 带单位金额提取（千分位归一）+ 60 秒去重，9 个 JVM 单测
- [x] `PaymentNotificationListenerService`（通知使用权）+ `PaymentNoticeNotifier` 本地提醒；点击提醒带入记账页金额/类型/备注并预填
- [x] 设置页「支付通知监听」入口：显示系统授权状态、跳转通知使用权设置、开启后申请通知权限

### 验证约定
- 每步：instabox builder 沙箱 `assembleDebug` + `testDebugUnitTest` 全绿 → commit → push
- 语音识别/通知监听运行时行为无法在沙箱验证，靠纯逻辑单测 + 构建验证
