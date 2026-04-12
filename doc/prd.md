# RecodeExpenses 开发用版本 PRD（V1）

> 目标：在现有 Android 记账应用基础上，落地“上班族快速记账 + 轻手帐”的可开发方案，并为 V1.5/V2 的图片、语音、公众号与 AI 记账预留架构。

## 1. 文档信息
- 项目：RecodeExpenses
- 版本：开发用 PRD V1.0
- 日期：2026-04-08
- 平台：Android（首发）
- 目标用户：上班族
- 核心体验指标：单笔记账 5-8 秒完成

---

## 2. 产品目标与范围

### 2.1 V1 目标（本次开发范围）
1. 强化快速记账主链路（收入/支出/转账，历史可编辑）
2. 完成分类体系（预设 + 自定义）
3. 完成多账本能力（默认单账本）
4. 完成图表分析（分类占比、趋势、环比、高消费日）
5. 完成发现页手帐（文本 + 图片 + 心情 + 日历）
6. 完成 CSV 导入导出
7. 完成提醒能力（记账提醒 + 周期提醒）

### 2.2 V1 明确不做
1. 家庭/情侣共享账本（归入 Pro 与后续版本）
2. 微信公众号消息自动记账
3. 语音记账
4. AI 自动入账
5. 社区功能

### 2.3 后续版本预留（只做架构预留）
- V1.5：图片记账、自动分类学习
- V2：语音记账、公众号联动、大模型自动记账

---

## 3. 用户角色与关键场景

### 3.1 用户角色
- 白领上班族，日常消费高频，偏好低操作成本。

### 3.2 关键场景
1. 午餐后 10 秒内记一笔。
2. 通勤中快速补录昨日账单。
3. 晚间浏览本日消费与手帐记录。
4. 周末查看周/月支出趋势并发现异常。

---

## 4. 信息架构与页面

底部导航 4 Tab + 中间记账按钮：
1. 明细（首页）
2. 图表
3. 发现（手帐）
4. 我的
5. 中间悬浮按钮：记一笔

新增/调整页面：
1. 账本管理页（新增）
2. 手帐发布页（新增）
3. 日历详情页（新增）
4. 分类管理页（沿用并增强）
5. 导入导出页（沿用设置页入口）

---

## 5. 详细功能需求

## 5.1 快速记账

### 5.1.1 输入项
- 必填：金额、类型、分类
- 选填：账本、账户、时间、备注、标签

### 5.1.2 交互要求
1. 默认聚焦金额输入。
2. 最近使用分类前置。
3. 支持继续记下一笔（保存并继续）。
4. 保存成功后轻提示，不打断流。

### 5.1.3 编辑与撤销
1. 历史账单可随时编辑。
2. 保存后支持即时撤销入口（短暂显示）。
3. 删除进入回收站（7 天）并可恢复。
4. 首页明细支持长按操作菜单，至少包含：查看明细、修改、删除。

### 5.1.4 规则
- 转账不计入收入/支出统计。
- 金额必须 > 0。
- 时间默认当前，可修改为历史。

## 5.2 分类体系
1. 内置预设分类（餐饮、通勤、购物、住房、娱乐、医疗、教育、人情、工资、奖金等）。
2. 支持新增、重命名、停用自定义分类。
3. 分类分收入/支出两套。
4. 预留“自动分类学习”字段（V1.5 使用）。

## 5.3 多账本
1. 默认账本：个人账本。
2. 可创建多个账本（旅行、项目、家庭等）。
3. 统计支持单账本与全账本切换。

## 5.4 图表分析
必备图表：
1. 分类占比（饼图）
2. 周/月趋势（折线图）
3. 环比变化（本周 vs 上周，本月 vs 上月）
4. 高消费日分布

异常提醒：
- 某类当日消费超近 30 天日均阈值触发提醒（默认 1.8 倍）。

## 5.5 发现页手帐

### 5.5.1 信息结构
发现页拆分为 3 个视图：
1. 全部：聚合展示灵感消息与日记卡片，作为总览入口。
2. 灵感：以即时消息流展示碎片记录，交互形态接近聊天窗，可持续上翻查看历史消息。
3. 日记：以按日期组织的手帐流展示当天汇总内容，突出图片、日期与文本整理感。

### 5.5.2 发布
- 文本（<= 500 字）
- 图片（<= 9 张）
- 心情标签（开心/平静/疲惫/焦虑/兴奋）
- 底部输入区内联发送，不使用弹窗二次录入。

输入区规则：
1. 最左侧为图片选择入口。
2. 中间直接输入文本内容。
3. 最右侧发送按钮直接提交。
4. 已选图片在发送前显示缩略预览，并支持单张移除。

### 5.5.3 灵感消息流
1. 每次发送生成一条独立消息，不与同日内容自动合并。
2. 支持纯文字消息与图文消息。
3. 默认定位到最新消息，支持持续上翻查看历史。
4. 消息展示优先强调时间、气泡与连续阅读体验。

### 5.5.4 日记展示
1. 日记内容按日期聚合到当日记录中。
2. 发送的新内容默认并入当天日记。
3. 日记列表按日期展示卡片，突出图片、日期、心情与摘要。

### 5.5.5 日历展示
1. 月历格默认显示心情图标。
2. 有图片时显示图片角标。
3. 点击日期进入详情：手帐内容 + 当日收支摘要。

### 5.5.6 关系
- 手帐与记账独立，不强绑定。

## 5.6 导入导出（CSV）

### 5.6.1 导出
- 支持时间范围导出。
- 编码 UTF-8，逗号分隔。

### 5.6.2 导入
1. 模板化字段映射。
2. 导入预览与错误行提示。
3. 默认策略：新增，不覆盖。
4. 兼容第三方常见账单 CSV：支持 UTF-8/GBK 编码识别、日期格式兼容与多列映射。
5. 导入数据默认归属当前活动账本。

## 5.1.5 明细浏览
1. 首页明细默认按月展示。
2. 滑动到当月最后一笔时，首次继续上滑仅提示，二次上滑切换到上个月整月账单。
3. 在历史月份顶部首次继续下拉仅提示，二次下拉切换回下个月整月账单。

## 5.7 提醒
1. 每日记账提醒（可开关 + 时间设置）
2. 周期提醒（如房租、会员）

---

## 6. 数据模型（开发落地）

> 说明：现有项目已包含 `Expense`，V1 需新增/扩展以下表结构。SQLite/Room 命名可按 Java 实体规范调整。

### 6.1 交易表 transactions（扩展现有 expenses）
- id: Long PK
- ledger_id: Long
- type: TEXT（income/expense/transfer）
- category_id: Long
- amount: REAL
- occurred_at: TEXT（ISO8601）
- note: TEXT
- account_name: TEXT
- tags: TEXT（逗号或 JSON）
- source: TEXT（manual/import/image/voice/wechat）
- status: TEXT（confirmed/pending/deleted）
- created_at: TEXT
- updated_at: TEXT

### 6.2 分类表 categories
- id: Long PK
- type: TEXT（income/expense）
- name: TEXT
- icon: TEXT
- is_preset: INTEGER
- is_enabled: INTEGER
- sort_order: INTEGER
- created_at: TEXT
- updated_at: TEXT

### 6.3 账本表 ledgers
- id: Long PK
- name: TEXT
- is_default: INTEGER
- created_at: TEXT
- updated_at: TEXT

### 6.4 手帐表 journals
- id: Long PK
- journal_date: TEXT（yyyy-MM-dd）
- mood: TEXT
- content: TEXT
- created_at: TEXT
- updated_at: TEXT

### 6.5 手帐图片表 journal_images
- id: Long PK
- journal_id: Long
- uri: TEXT
- sort_order: INTEGER
- created_at: TEXT

### 6.6 提醒表 reminders
- id: Long PK
- type: TEXT（daily/cycle）
- time_of_day: TEXT
- cron_expr: TEXT
- enabled: INTEGER
- payload: TEXT

### 6.7 回收站表 deleted_transactions
- id: Long PK
- origin_transaction_id: Long
- snapshot_json: TEXT
- deleted_at: TEXT
- expire_at: TEXT

---

## 7. Repository / DAO 拆分建议

在现有 `ExpenseRepository` 基础上拆分，避免单仓库继续膨胀：
1. `TransactionRepository`
2. `CategoryRepository`
3. `LedgerRepository`
4. `JournalRepository`
5. `ReminderRepository`
6. `ImportExportRepository`

DAO 建议：
- `TransactionDao`
- `LedgerDao`
- `JournalDao`
- `JournalImageDao`
- `ReminderDao`

---

## 8. 核心流程状态机

## 8.1 手动记账
- draft -> validating -> saving -> success
- validating/saving 失败 -> error（支持重试）

## 8.2 删除与恢复
- confirmed -> deleted（回收站）
- deleted -> restored（7 天内）
- deleted -> purged（超过 7 天）

## 8.3 导入
- uploaded -> parsing -> preview -> importing -> completed/failed

## 8.4 AI 预留（V2）
- incoming -> parsed -> pending_confirm -> confirmed/rejected

---

## 9. API 契约（本地优先 + 后端预留）

> 当前项目以本地 Room 为主。以下接口先定义为 Service 层契约，后续可平滑迁移到 HTTP API。

## 9.1 TransactionService
1. `createTransaction(req)`
2. `updateTransaction(id, req)`
3. `deleteTransaction(id)`
4. `restoreTransaction(id)`
5. `listTransactions(filter)`
6. `getOverview(range, ledgerId)`

## 9.2 JournalService
1. `createJournal(req)`
2. `updateJournal(id, req)`
3. `getJournalByDate(date)`
4. `listJournalCalendar(month)`

## 9.3 ImportExportService
1. `exportCsv(range, ledgerId)`
2. `previewImportCsv(fileUri)`
3. `confirmImport(jobId, policy)`

错误码规范（预留）：
- `BIZ_001` 参数非法
- `BIZ_002` 金额非法
- `BIZ_003` 分类不存在
- `BIZ_004` 账本不存在
- `BIZ_005` 导入格式错误
- `SYS_500` 系统异常

---

## 10. 埋点与指标

关键埋点：
1. `record_open`
2. `record_save_success`
3. `record_save_fail`
4. `record_edit_success`
5. `journal_publish_success`
6. `chart_view`
7. `import_start/import_success/import_fail`

核心指标：
1. 平均记账时长
2. 记账成功率
3. 日历访问率
4. 手帐发布率
5. 导入成功率

---

## 11. 非功能需求

1. 首页加载 < 2.5s
2. 图表切换 < 1s
3. 记账保存响应 < 300ms（本地）
4. 导入 1000 条耗时 < 8s
5. 关键路径崩溃率 < 0.5%

---

## 12. 开发计划（8 周）

### 第 1-2 周：架构与数据层
- Room migration 设计与实现
- Repository 拆分
- 核心实体与 DAO 完整化

### 第 3-4 周：记账与账本
- 记账页优化（5-8 秒目标）
- 历史编辑/删除/恢复
- 账本管理页

### 第 5 周：图表与异常提醒
- 图表扩展
- 环比与高消费日
- 异常规则引擎（本地）

### 第 6 周：发现页手帐
- 手帐发布页
- 日历与详情页
- 图片存储与展示

### 第 7 周：导入导出与提醒
- CSV 导入导出
- 周期提醒
- 关键埋点接入

### 第 8 周：测试与发布
- 回归测试
- 数据一致性校验
- 打包发布

---

## 13. 测试清单（V1 验收）

1. 手动记账全流程（含边界金额）
2. 历史编辑与恢复逻辑
3. 转账统计口径正确性
4. 多账本隔离/汇总正确性
5. 手帐发布 + 日历渲染
6. CSV 导入错误行处理
7. 异常提醒触发与关闭
8. 数据库 migration 升级兼容

---

## 14. 风险与应对

1. `ExpenseRepository` 过大导致迭代风险
- 应对：分仓库 + 分 DAO，逐步迁移

2. 手帐图片管理导致性能问题
- 应对：缩略图策略 + 分页加载

3. 导入质量参差
- 应对：预览校验 + 错误行可导出

4. UI 后续大改
- 应对：先稳定领域模型与 Service 契约，UI 层可替换

---

## 15. V2 预留字段建议（本期不启用）

transactions 增补字段：
- ai_confidence REAL
- ai_scene TEXT
- external_source_id TEXT
- pending_reason TEXT

用户表（后续）增补：
- wechat_openid
- phone_verified
- pro_expire_at

---

## 16. 结论
本开发版 PRD 支持“先架构开发、后 UI 优化”的路线。只要稳定数据模型、状态机与接口契约，后续 UI 迭代成本可控，且不影响 V1 交付。
