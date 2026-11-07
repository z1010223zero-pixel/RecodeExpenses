# RecodeExpenses 进展文档

更新时间：2026-10-28
当前分支：`main`

## 2026-10-28 远端分支合并
- 合并 4 个功能分支到 `main`：
  - `feature/csv-retry`：解析与失败行重试抽成 `CsvExpenseParser` / `CsvRetryEngine`，`DataTransferManager` 瘦身并补 JVM 单测。
  - `feature/journal-image-placeholder`：全屏图片加载失败占位 + 点击重试，补 instrumented 测试。
  - `feature/migration-tests`：迁移测试补到 1→5 / 3→5 / 4→5 全路径；`DatabaseProvider` 旧库回退默认值改为 `'manual'` / `'confirmed'`。
  - `refactor/p0-record-pipeline`：引入 Kotlin 分层（`AppContainer`、`RecordTransactionUseCase`、`ui/*ViewModel`），记账链路改走 UseCase，Room 升到 v6 并补索引。
- 首页明细的账单编辑弹窗已适配重构后的 `DetailsViewModel`（取类目、更新、删除均走 ViewModel）。
- 迁移测试改为「手工构造旧库 + Room 打开触发迁移」，不再依赖仓库中不存在的 v1~v5 导出 schema。
- 文档中的构建基线更新为 AGP 8.13.2 / Gradle 8.13 / JDK 17 / Kotlin 2.2.21。

## 当前开发进展总结（2026-04-08）
- 数据库已完成 v3 迁移落地，账本/手帐/提醒/回收站等核心表结构已就位，并保留旧调用兼容能力。
- 账本维度统计链路已串通：活动账本可持久化、记账写入账本 ID、明细与统计按当前账本口径计算。
- 发现页手帐已支持文字+图片记录、日期筛选、缩略图与全屏查看，形成可用闭环。
- 数据导入导出已完成 CSV 替换，并支持错误报告导出；当前正在补齐“失败行重试导入”能力，降低手工修复成本。
- 迁移测试与 CI 工作流已接入，但本地仍受 Android SDK 环境缺失影响，完整构建验证需在 CI 或具备 SDK 的机器执行。

## 总览
- 阶段：Sprint 1（数据层与架构地基）
- 状态：✅ 已完成首轮落地（Schema/DAO/Repository 骨架）
- 说明：当前 UI 未改动，聚焦“先架构后界面”的路线。

## Sprint 1 目标与完成情况

### 目标 A：数据库模型扩展
- [x] Room DB 版本从 v2 升级到 v3
- [x] 新增表：`ledgers`、`journals`、`journal_images`、`reminders`、`deleted_transactions`
- [x] `expenses` 补充字段：`ledgerId/accountName/source/status/createdAt/updatedAt`
- [x] 增加 `MIGRATION_2_3`

### 目标 B：数据访问层拆分
- [x] 新增 DAO：`LedgerDao`、`JournalDao`、`JournalImageDao`、`ReminderDao`、`DeletedTransactionDao`
- [x] 新增仓库骨架：`TransactionRepository`、`CategoryRepository`

### 目标 C：默认数据与兼容
- [x] 保留 `Expense` 原有构造方法，兼容现有调用
- [x] 默认账本补种（个人账本）

## 本轮代码审查结论

### 通过项
1. 迁移逻辑完整，覆盖新增字段与新增表。
2. 旧功能兼容策略明确（`Expense` 旧构造保留）。
3. 新增 DAO 与实体命名与 PRD 对齐。

### 需关注项（已记录待 Sprint 2 处理）
1. 构建环境问题：当前环境无法解析 `org.gradle.toolchains.foojay-resolver-convention:1.0.0`，导致无法完成编译验证。
2. 迁移可靠性：需补充数据库迁移测试（含旧库升级路径）。
3. Repository 拆分尚处骨架阶段，业务逻辑仍主要在 `ExpenseRepository`。


### 构建环境修复进展
1. 已移除 `settings.gradle` 中无法解析的 `foojay-resolver-convention:1.0.0` 插件配置。
2. 已将 Android Gradle Plugin 调整为 `8.5.2`，并将 Gradle Wrapper 调整为 `8.7`，解决插件坐标不可解析问题。
3. 当前剩余阻塞为本地 Android SDK 路径缺失（`ANDROID_HOME` / `local.properties`）。


## Sprint 2 实施进展（已完成）
1. 已在 `ExpenseDao` 增加按 `ledgerId` 的查询/聚合接口。
2. 已在 `ExpenseRepository` 接入活动账本解析逻辑，并让月总览、年汇总、图表、用户统计按当前账本口径计算。
3. 已新增 `LedgerRepository`（账本创建/默认账本兜底）。
4. 已在 `ProfileStore` 增加 `active_ledger_id` 持久化字段。
5. 已在 `RecordActivity` 保存交易时写入当前活动账本 ID。
6. 已新增“账本管理”页面（新增/切换账本），并从设置页接入入口。
7. 发现页已落地手帐基础流（发布/列表/日期详情）。
8. 导入导出已从 Excel 迁移为 CSV 格式（兼容原方法签名）。


## Sprint 3 实施进展（已完成）
1. 手帐图片能力已接入：支持系统选择图片并落库到 `journal_images`。
2. 发现页月视图支持状态标记，并支持点击日期过滤/单日详情跳转。
3. CSV 导入支持错误详情弹窗与错误报告导出（txt）。
4. 新增数据库迁移测试骨架 `DatabaseMigrationTest`（1->2->3）。
5. 已新增 GitHub Actions 工作流，在 PR 中执行迁移 `androidTest`。


## Sprint 4 实施进展（进行中）
1. 手帐详情已支持图片缩略图网格展示，并支持点击进入全屏滑动浏览。
2. 月历格子新增选中态高亮，并支持跨月切换与周起始日切换。
3. CSV 错误报告已包含失败行原始内容摘要。
4. 发现页手帐列表已切换为聊天流样式，支持按过滤后的记录点击查看详情。
5. 发现页日历新增“展开/收起”与“月视图/周视图”切换能力。
6. 手帐缩略图增加加载失败占位与点击重试兜底。
7. CSV 失败行重试已补充结果明细（成功数 + 失败原因预览 + 错误报告导出）。
8. 失败行重试弹窗已支持“导入修复文件”路径，允许用户修正 CSV 后再次导入。
9. 数据库迁移测试新增 `2->3->4` 旧数据一致性断言样例。
10. 已修复真机保存账单时的主线程查库崩溃，`RecordActivity` 改为后台线程解析活动账本并写库。
11. CSV 导入已兼容第三方账单格式：支持 `GBK/ANSI` 编码兜底、`6` 列结构映射、`yyyy年M月d日` 日期格式。
12. CSV 导入已按当前活动账本写入，避免“导入成功但当前账本不可见”的问题。
13. 首页明细已支持长按操作菜单：查看明细、修改金额/类目、删除。
14. 删除账单已接入 `deleted_transactions` 回收站快照写入。
15. 首页明细已支持按月滑动切换：到底后二次上滑切上个月，到顶后二次下拉切下个月。
16. 已移除首页重复 `FAB`，修复底部空白区域与双加号问题。
17. 发现页顶部已改为真实头图 + 沉浸式横幅，不再是工具式标题栏。
18. 发现页底部“发手帐”已改为内联输入区：左侧选图、中间输入、右侧发送，不再使用弹窗。
19. 已补充发送前图片缩略预览，并支持单张移除。
20. 已将发现页数据语义拆分为 `inspiration` 与 `diary`：
    - `灵感` 为独立消息流，每次发送单独落库。
    - `日记` 为当日聚合手帐，继续按日期卡片展示。
21. 已完成 `journals.kind` 字段与 `4 -> 5` 数据库迁移，保证旧数据默认归为 `diary`。
22. 已在模拟器完成“发现页/灵感 tab/发送消息”真实验证，并生成页面预览截图。

## 下一步计划（Sprint 4）
1. 迁移测试补充更多多版本真实旧库样本与断言业务数据一致性
2. 记账历史编辑继续补齐时间、备注等字段编辑能力，并评估“点击编辑 / 长按菜单”最终交互收口
3. 导入流程补充导入预览、导入后所属账本/时间范围反馈，降低“导入成功但感知不到”的误判
4. 将周视图切换与日期筛选联动到跨月周范围（当前仍按单月数据集展示）
5. 校验并完善“修复文件重试”在大文件下的性能与异常恢复
6. 明确定义“全部”页聚合规则，决定其更偏总览流还是推荐流，并同步收口视觉排序策略
7. 继续打磨“灵感”聊天窗体验：补齐时间分隔、连续消息分组、气泡层级与更接近 Telegram 的阅读节奏

## 变更记录
- 2026-04-08：完成 Sprint 1 数据层首轮改造与文档化。
- 2026-04-09：完成发现页聊天流、日历展开/周视图切换、手帐图片失败重试兜底。
- 2026-04-10：完成真机保存崩溃修复、第三方 CSV 导入兼容、明细长按操作、按月滑动切换与首页 FAB 空白修复。
- 2026-04-12：完成发现页头图改造、内联发送、图片缩略预览、灵感/日记分流与 `journals.kind` 迁移。
- 2026-10-28：合并 4 个远端分支（CSV 重试抽离、全屏图片兜底、迁移测试补强、记账链路分层），数据库升至 v6，明细编辑弹窗适配 ViewModel。

- 2026-11-05：完成全量 Compose + Room v8 阶段代码复审与 6 项核心缺陷修复（票据图片主键回填、转账编辑与 `toLedgerId/tags` 保真、年账单排除转账、系统选择器返回免弹 PIN 锁、回收站票据快照恢复与转账渲染、AI 跨类型分类回填与页面旋转状态保持），同步刷新 `README.md` 与 `AGENT_GUIDE.md`。

- 2026-11-06：完成全账本汇总视图与首页一键切账本（PRD §5.3.3）、记账页历史日期选择与「再记一笔 + 即时撤销 Snackbar」（PRD §5.1.2/§5.1.3）、首页明细实时搜索与标签编辑、图表页环形分类占比饼图（PRD §5.4.1）、发现页日记心情选择胶囊（PRD §5.5.2），以及 CSV 7 列账本/标签无损往返与 SHA-256 文件指纹防重复导入提醒。
- 2026-11-06（阶段五）：完成按账本月度预算管理与三级超支预警（`BudgetPolicy` + 首页可视化预算进度条 + 日均剩余可用额度）、图表页历史周/月/年自由前后切换（`PeriodNavigatorBar` + `offset` 周期偏移与环比联动），以及发现页可展开 7 列月历/周历网格视图（`CalendarGridCard`，含心情 Emoji 与 `📷` 图片标记）。
- 2026-11-06（阶段六、七、八）：完成按时间/账本筛选导出 CSV（`ExportCsvScopeDialog`）、手帐与灵感编辑及删除闭环（`JournalEditDialog`）、支付账户维度（`微信/支付宝/银行卡/现金`）、金额分（Cents）级定点化运算（`MoneyMath`）、小票票据文本智能识别（`ReceiptOcrPolicy`）、桌面快捷记账小组件（`QuickRecordWidgetProvider`）、全量带图 ZIP 备份与恢复（`BackupArchiveManager`），以及 `targetSdk 35` 与 `proguard-rules.pro` 构建加固。
- 2026-11-06（阶段九）：完成多设备云端自动同步模块（原生支持坚果云 WebDAV、Nextcloud/群晖/Alist 自定义 WebDAV 与 AWS S3 / Cloudflare R2 / 阿里云 OSS / MinIO 等 S3 兼容协议），实现基于业务指纹的多端双向去重合并（`CloudSyncManager`）、记账后静默同步与定时后台同步（`CloudSyncWorker`）。
