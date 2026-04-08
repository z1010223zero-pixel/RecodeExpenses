# RecodeExpenses 进展文档

更新时间：2026-04-08
当前分支：`work`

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

## 下一步计划（Sprint 4）
1. CSV 导入支持错误行修复后重试
2. 迁移测试补充多版本真实旧库样本与断言业务数据一致性
3. 手帐图片加载失败占位与重试
4. 月历周视图切换模式

## 变更记录
- 2026-04-08：完成 Sprint 1 数据层首轮改造与文档化。
