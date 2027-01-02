# RecordExpenses Changelog

## v1.3.0-rc16 · 2027-01-02

> Note: Drafts `v1.3.0-rc14` (`versionCode = 16`) and `v1.3.0-rc15` (`versionCode = 17`) were intentionally held back and superseded before publication by the draft acceptance gate (`rc14`: orphan character wrap in `DateTimePickerSheet` header; `rc15`: duplicate quick-note suggestion row on `RecordScreen` and hardware Enter / Back leaving `noteFocused = true`).

### English

- **Note Focus & Suggestion Deduplication (`RecordScreen`)**:
  - Removed the accidentally duplicated `noteSuggestions` chip row rendered inside `if (!noteFocused)`, ensuring exactly one row of quick-note suggestion chips appears directly beneath the note input bar.
  - Added `BackHandler(enabled = noteFocused)` and `.onPreviewKeyEvent` handling `Key.Enter` / `Key.NumPadEnter` on the note `BasicTextField` so pressing hardware Enter or Back clears focus, triggers category recommendation, and restores the keypad & `完成` button instead of triggering the discard-draft dialog.
  - `scripts/run_emulator_acceptance.py`: Removed the redundant `hide_ime()` fallback after `KEYCODE_ENTER` and tightened the `04b-cand-note-suggestions` assertion to require `text="Coffee"` count == `1`.
- **Included Changes Since Published `v1.3.0-rc13`**:
  - All `DateTimePickerSheet` header polish, quick-note suggestions, unified Material 3 picker/sheet, dependency, and test additions detailed under `v1.3.0-rc15` and `v1.3.0-rc14` below.

### 中文

- **备注焦点回收与推荐胶囊去重（`RecordScreen`）**：
  - 移除 `if (!noteFocused)` 分支中误重复渲染的第二份 `noteSuggestions` 胶囊行，确保备注框下方始终只显示一行常用备注建议。
  - 在备注 `BasicTextField` 所在 `AmountPanel` 新增 `BackHandler(enabled = noteFocused)` 与 `.onPreviewKeyEvent`（处理 `Key.Enter` / `Key.NumPadEnter`），按实体回车或返回键时清除焦点、触发分类推荐并恢复数字键盘与「完成」按钮，避免误弹「放弃未保存的草稿？」。
  - `scripts/run_emulator_acceptance.py`：移除 `KEYCODE_ENTER` 后多余的 `hide_ime()`，并收紧 `04b-cand-note-suggestions` 断言为 `text="Coffee"` 出现次数严格等于 `1`。
- **合并自已发布 `v1.3.0-rc13` 以来的全部变更**：
  - 包含下方 `v1.3.0-rc15` 与 `v1.3.0-rc14` 列出的全部 `DateTimePickerSheet` 排版修复、常用备注、统一 Material 3 选择器/底部 Sheet、依赖与单测升级。

---

## v1.3.0-rc15 (draft superseded) · 2027-01-02

> Note: Draft `v1.3.0-rc14` (`versionCode = 16`) was intentionally held back and superseded before publication after draft emulator screenshot review caught an orphan character wrap (`选择日期与时` / `间`) in the `DateTimePickerSheet` header.

### English

- **Visual Polish from RC14 Draft Review**:
  - `DateTimePickerSheet`: Stacked the live timestamp preview cleanly beneath the single-line `"选择日期与时间"` title and enabled horizontal scrolling on the quick-date chips (`现在 / 今天 / 昨天 / 前天`) to prevent wrapping on narrow screens or large font scales.
  - `scripts/run_emulator_acceptance.py`: Focused the `RecordScreen` note input via `android.widget.EditText` and dispatched `KEYCODE_ENTER` (`ImeAction.Done`) so `"Coffee"` quick-note suggestion chip acceptance runs end-to-end.
- **Included Changes Since Published `v1.3.0-rc13`**:
  - All quick-note suggestion, unified Material 3 picker/sheet, dependency, and test additions detailed under `v1.3.0-rc14` below.

### 中文

- **RC14 预发布截图审校修复**：
  - `DateTimePickerSheet`：将实时时间预览移至单行「选择日期与时间」标题下方作为副标题，并为快捷日期胶囊行（`现在 / 今天 / 昨天 / 前天`）增加横向滚动，彻底消除窄屏与大字号下的标题孤字折行。
  - `scripts/run_emulator_acceptance.py`：改用 `android.widget.EditText` 定位备注输入框并发送 `KEYCODE_ENTER`（触发 `ImeAction.Done` 收回输入法恢复键盘），完整闭环验收 `"Coffee"` 常用备注胶囊复用。
- **合并自已发布 `v1.3.0-rc13` 以来的全部变更**：
  - 包含下方 `v1.3.0-rc14` 列出的全部常用备注、统一 Material 3 选择器/底部 Sheet、依赖与单测升级。

---

## v1.3.0-rc14 (draft superseded) · 2027-01-02

### English

- **Quick-Note History Suggestions (`NoteFrequency`, `NoteSuggestionPolicy`, `RecordScreen`, `DetailsScreen`)**:
  - Zero Room schema change: aggregates existing history from `expenses` (`TRIM(note)`, count + latest timestamp) per ledger and transaction type.
  - Prioritizes the active category's Top 5 frequent notes and backfills with global frequent notes up to 5; filters blanks and long entries (`> 24` chars), supports live typing filtering (prefix matches first, exact match hidden), and lets users long-press to hide a suggestion (`ProfileStore`) without deleting real transactions.
  - Available both beneath the note input bar in `RecordScreen` and inside the `DetailsScreen` edit-note dialog.
- **Unified Material 3 Pickers & Bottom Sheets (Legacy View Pickers Eradicated)**:
  - Removed `DatePickerDialogs.java` and every remaining `android.app.DatePickerDialog`, `TimePickerDialog`, `NumberPicker`, and `androidx.appcompat.app.AlertDialog` across `app/src/main/`.
  - Added pure `DatePickerPolicy` (`DatePickerPolicyTest`) and shared Compose M3 sheets (`ui/common/DateTimePickerSheets.kt`): `MonthPickerSheet` (year arrows, `Return to current month`, 4×3 month grid), `YearPickerSheet` (3-column card grid + `This year`), and unified `DateTimePickerSheet` (`Now / Today / Yesterday / Day before`, Monday-start calendar grid, inline hour/minute steppers + `TimeInput` keyboard toggle).
  - Harmonized remaining selection dialogs to rounded `ModalBottomSheet`s: daily reminder time picker in `SettingsScreen` (`20:00 / 21:00 / 22:00` presets + `TimeInput / TimePicker` toggle), ledger switcher in `AssetCards`, ledger quick picker & long-press action menu in `DetailsScreen`, and transfer target picker in `RecordScreen`.
- **Dependencies & Verification**:
  - Merged Dependabot PR `#70` (`androidx.viewpager2 1.0.0 → 1.1.0`); closed PR `#71` (`AGP 9.5.3`) and added `.github/dependabot.yml` ignore rules for `com.android.application` / `com.android.library >= 9.0.0`.
  - **54 suites / 318 JVM unit tests passing** (0 failures/errors/skipped), `:app:lintDebug` **0 errors** (133 warnings, 14 hints), **0 Kotlin warnings**.
  - Upgraded `scripts/run_emulator_acceptance.py` (`RC13 -> RC14`) to verify `MonthPickerSheet`, `"Coffee"` quick-note suggestion chip reuse, and `DateTimePickerSheet`.

### 中文

- **历史常用备注留存与一键点选（`NoteFrequency`、`NoteSuggestionPolicy`、`RecordScreen`、`DetailsScreen`）**：
  - 零数据库迁移：直接按账本与收支类型聚合 Room `expenses` 已有历史备注（频次降序、最近时间优先）。
  - 当前分类优先取 Top 5（不足用同类型全局高频备注补齐至最多 5 条），自动过滤空串与超 24 字长文本，支持输入实时联想（前缀优先、隐藏完全匹配），长按胶囊可「隐藏此建议」（持久化至 `ProfileStore`，不影响真实账单）。
  - 同步接入记账页 `AmountPanel` 备注框下方与首页编辑备注弹窗。
- **全应用统一 Material 3 选择器与底部 Sheet（彻底清零系统老控件）**：
  - 删除 `DatePickerDialogs.java`，全仓清零 `android.app.DatePickerDialog`、`TimePickerDialog`、`NumberPicker` 与 `androidx.appcompat.app.AlertDialog`。
  - 新增纯函数 `DatePickerPolicy`（配 `DatePickerPolicyTest`）及统一组件 [DateTimePickerSheets.kt](app/src/main/java/com/example/recordexpenses/ui/common/DateTimePickerSheets.kt)：`MonthPickerSheet`（年份切换、「回本月」、4×3 月份网格）、`YearPickerSheet`（3 列卡片网格 + 「今年」快捷按钮）、一体化 `DateTimePickerSheet`（`现在 / 今天 / 昨天 / 前天`、周一起始月历、同屏时/分步进与 `TimeInput` 键盘输入切换）。
  - 顺手统一其余 4 处选择交互为圆角 `ModalBottomSheet`：设置页每日提醒时间（`20:00 / 21:00 / 22:00` 预设 + `TimeInput / TimePicker` 切换）、我的页资产账本切换、首页切换账本/长按操作菜单及记账页转账目标选择。
- **依赖与测试**：
  - 合并 Dependabot PR `#70`（`androidx.viewpager2 1.0.0 → 1.1.0`）；关闭 PR `#71`（AGP 9.5.3）并在 `.github/dependabot.yml` 忽略 `com.android.application` / `com.android.library >= 9.0.0`。
  - **54 套 / 318 项 JVM 单测全绿**（0 失败/错误/跳过），`:app:lintDebug` **0 错误**（133 警告 / 14 提示），Kotlin **0 警告**。
  - `scripts/run_emulator_acceptance.py`（`RC13 -> RC14`）新增 `MonthPickerSheet`、`"Coffee"` 常用备注胶囊与 `DateTimePickerSheet` 截图及断言。

---

## v1.3.0-rc13 · 2026-12-31

> Note: Draft `v1.3.0-rc12` (`versionCode = 14`) was intentionally held back and superseded before publication after draft emulator screenshot review caught clipped X-axis month labels in `PeriodComparisonCard` and a two-line wrap on `期初 ¥1,035.05` in `AssetCards`.

### English

- **Visual Polish from RC12 Draft Review**:
  - `ChartsScreen` (`PeriodComparisonCard`): Removed the fixed `104.dp` bar-row height and set explicit line heights so X-axis month/week/year labels render cleanly without clipping at any font scale.
  - `AssetCards`: Tightened account-row spacing, sized the edit icon button to `36.dp`, and set the opening-balance subtitle to `11.sp` single-line ellipsis so `期初 ¥1,035.05` fits cleanly next to `¥1,000.00`.
  - `scripts/run_emulator_acceptance.py`: Added explicit X-axis month-label assertion on the scrolled Charts comparison card.
- **Included Changes Since Published `v1.3.0-rc11`**:
  - All features, fixes, dependency upgrades, and tests detailed under `v1.3.0-rc12` below.

### 中文

- **RC12 预发布截图审校修复**：
  - `ChartsScreen`（`PeriodComparisonCard`）：移除柱图容器固定 `104.dp` 高度并显式设置 `lineHeight`，彻底修复底部 X 轴月份/周/年标签被裁切问题。
  - `AssetCards`：收紧账户行水平间距、编辑按钮宽度调为 `36.dp`、期初副标题设为 `11.sp` 单行显示，确保 `期初 ¥1,035.05` 与右侧金额同排不折行。
  - `scripts/run_emulator_acceptance.py`：在图表滚动截图中新增 X 轴月份标签渲染断言。
- **合并自已发布 `v1.3.0-rc11` 以来的全部变更**：
  - 包含下方 `v1.3.0-rc12` 列出的全部新功能、P2 修复、依赖升级与单测。

---

## v1.3.0-rc12 (draft superseded) · 2026-12-31

### English

- **Asset Balance Calibration (`AssetOverview`, `AssetCards`)**:
  - Added `requiredOpeningForTarget` and `withTargetBalance` using exact `Math.subtractExact` integer-cent overflow protection.
  - Upgraded `OpeningEditor` with a two-mode toggle (`Calibrate by current balance` vs. `Set opening balance`): enter today's actual wallet balance to derive the required opening balance from historical movement with live preview (`cumulative movement`, `derived opening`, `calibrated balance`, `net assets`), zero synthetic transactions, and the existing concurrent-change guard.
- **Charts Multi-Period Comparison (`ExpenseRepository`, `StatsRepository`, `ChartsScreen`)**:
  - Added `periodComparisons` to `ExpenseRepository.ChartData` (backward-compatible 7- and 8-arg constructors) computing the last 6 weeks / 6 months / 5 years ending at the selected period using integer-cent queries strictly excluding transfers (`type = 2`).
  - Added a pure Compose M3 `PeriodComparisonCard` with rounded vertical bars, active-period highlight, and tap-to-inspect exact amount and percentage delta vs. current period.
- **Quick-Record Expression Ergonomics (`RecordScreen`)**:
  - Moved the active calculation expression (`25.8 − 3 + 0.25`) onto its own compact right-aligned horizontally scrollable line above `Clear` + `¥23.05` so leading digits are no longer clipped on narrow (~320dp) screens.
- **Reliability & Dependency Fixes (already merged on `main` since `rc11`)**:
  - `#56`: `PaymentNotificationPolicy` strips non-cash marketing phrases, prioritizes refunds, rejects conflicting keywords/amounts, and enforces bounded thread-safe SHA-256 `DedupeCache`.
  - `#57`: `DataTransferManager.importFromCsvBytes` uses 3-pass fixed-point ledger resolution so forward new-ledger transfer references succeed regardless of row order while rejecting undeclared cycles cleanly.
  - `#58`: `SyncBook` (`__opening_ledgers__`) & `CloudSyncManager` detect local and remote ledger renames in-place while preserving unsynced entries and failing closed on collisions.
  - PR `#33`: Upgraded `kotlinx-coroutines-android` to `1.11.0`; added `.github/dependabot.yml` ignores for AGP 9 / `compileSdk 37`-only upgrades.
- **Verification & Acceptance Harness**:
  - Upgraded `scripts/run_emulator_acceptance.py` and `.github/workflows/release-acceptance.yml` (`RC11 -> RC12`) to assert full unclipped `25.8` calculator expression, `近6个月对比` comparison card, and end-to-end WeChat balance calibration (`-¥35.05` → enter `1000` → preview `¥1,035.05` opening → save `¥1,000.00`).
  - **52 suites / 310 JVM unit tests passing** (0 failures/errors/skipped), `:app:lintDebug` **0 errors** (131 warnings, 14 hints).

### 中文

- **资产余额一键校准（`AssetOverview`、`AssetCards`）**：
  - 新增 `requiredOpeningForTarget` 与 `withTargetBalance`（基于 `Math.subtractExact` 整数分溢出保护）。
  - `OpeningEditor` 升级为 `按当前余额校准 / 按期初余额设置` 双模式：输入钱包此刻实际余额即可按历史流水自动反推期初余额并实时预览（累计流水变化、反推期初余额、校准后余额、账本净资产），不新增虚假收支记录，完整保留并发冲突校验。
- **图表多期对比柱状卡片（`ExpenseRepository`、`StatsRepository`、`ChartsScreen`）**：
  - `ChartData` 新增 `periodComparisons`（保留 7/8 参兼容构造），按整数分查询当前期往前近 6 周 / 近 6 个月 / 近 5 年汇总（严格排除转账 `type = 2`）。
  - 新增纯 Compose M3 `PeriodComparisonCard`：圆角柱图、当前期高亮，轻点任意柱体查看精确金额与相对本期的涨跌百分比。
- **记账算式窄屏排版优化（`RecordScreen`）**：
  - 输入加减算式时（如 `25.8 − 3 + 0.25`）将算式单独置顶右对齐展示（支持横向滚动），消除 ~320dp 窄屏下与 `¥23.05` 挤占导致开头数字被截断的问题。
- **稳定性与依赖修复（`rc11` 后已合入 `main`）**：
  - `#56`：支付通知解析剔除非现金营销语、退款优先、拒绝冲突关键词/多金额，接入有界线程安全 SHA-256 `DedupeCache`。
  - `#57`：CSV 导入升级为 3 轮不动点账本解析，支持跨行顺序前向引用新建账本转账并安全拒绝循环引用。
  - `#58`：云同步新增 `__opening_ledgers__` 账本重命名识别，拉取/同步原地重命名保留未同步流水并在同名冲突时 fail-closed。
  - PR `#33`：升级 `kotlinx-coroutines-android` 至 `1.11.0`；`.github/dependabot.yml` 忽略需 `compileSdk 37` / AGP 9 的升级。
- **测试与验收脚本升级**：
  - `scripts/run_emulator_acceptance.py` 与 `.github/workflows/release-acceptance.yml`（`RC11 -> RC12`）新增算式首部 `25.8` 未截断、`近6个月对比` 卡片及微信余额校准闭环（`-¥35.05` → 输入 `1000` → 预览反推期初 `¥1,035.05` → 保存 `¥1,000.00`）断言。
  - **52 套 / 310 项 JVM 单测全绿**（0 失败/错误/跳过），`:app:lintDebug` **0 错误**（131 警告 / 14 提示）。

---

## v1.3.0-rc11 · 2026-12-30

### English

- **Charts Analytics & Category Drill-Down (`9dd6188`)**:
  - Added per-bucket transaction `count` to `ChartPoint` (backward-compatible 2-arg constructor) and updated `ChartsScreen` trend point selection to display `period · N entries · ¥amount` with tap-to-clear highlighting.
  - Added a compact single-row `SummaryCard` metric strip (`total count`, `average per entry`, `top category share`).
  - Upgraded `CategorySheet` drill-down with `By Time / By Amount` sorting (`StatsRepository.sortRecords`), adaptive `AccountBadge`, and per-entry share percentage relative to the category total.
  - Tightened vertical rhythm (`SegmentedRow` 38dp, trend chart 144dp) and enforced explicit `Locale.CHINA` formatting across remaining chart labels.
- **Narrow-Screen Layout Fixes**:
  - `BillScreen`: Kept the `账单` title single-line (`PageHeader`) and moved year selector + `Monthly / Annual` toggle into a compact row below to eliminate vertical wrapping on ~320dp screens.
  - `DetailsScreen`: Tightened top-bar padding and icon button size (`36.dp`) so `个人账本` fits without truncating to `个...`.
  - `RecordScreen`: Enabled horizontal scrolling on the auxiliary tool chip row (`Date / Receipt / Tag / Voice / AI`) so labels no longer truncate.
- **Acceptance Harness**:
  - Upgraded `scripts/run_emulator_acceptance.py` and `.github/workflows/release-acceptance.yml` to capture same-data before/after (`RC10 -> RC11`) screenshots across Home, Bill, Charts, and `CategorySheet` sort toggling.

### 中文

- **图表趋势笔数、概览指标与分类下钻增强（`9dd6188`）**：
  - `ChartPoint` 新增分桶交易笔数 `count`（保留双参兼容构造），点击折线图点位显示 `日期 · N笔 · ¥金额`，点击状态胶囊可清除高亮选点。
  - `SummaryCard` 新增单行紧凑指标条（`共 N 笔` / `笔均 ¥X` / `首位分类占比`）。
  - `CategorySheet` 分类明细下钻新增 `按时间 / 按金额` 排序切换（`StatsRepository.sortRecords`）、`AccountBadge` 账户徽章与单笔占该分类百分比。
  - 收紧 `SegmentedRow`（38dp）与折线图高度（144dp）以提升首屏利用率，并统一剩余 `String.format` 的 `Locale.CHINA` 参数。
- **极窄屏（~320dp）布局修复**：
  - `BillScreen`：标题「账单」固定单行，年份选择与「月账单/年账单」切换条下移至独立控制行，消除竖向折行。
  - `DetailsScreen`：收紧顶部账本/月份间距与图标按钮宽度（`36.dp`），避免「个人账本」截断。
  - `RecordScreen`：辅助工具胶囊行（日期/票据/标签/语音/AI）支持横向滚动，避免「今天」「语音」截断。
- **验收脚本升级**：
  - `scripts/run_emulator_acceptance.py` 与 `.github/workflows/release-acceptance.yml` 新增同数据前后对比截图（`RC10 -> RC11` 主页/账单/图表）及 `CategorySheet` 下钻排序断言。

---

## v1.3.0-rc10 · 2026-12-30

### English

- **Ledger Dashboard, Calendar, Cross-Month Search & Monthly Spending Report (`9290b09`, `9afe3ff`)**:
  - Refreshed the home dashboard header with quick links to Bills, Calendar, Budget, Charts, and Monthly Report, plus an `All / Expense / Income` filter bar that recomputes day totals and net cashflow strictly excluding transfers (`type = 2`).
  - Added cross-month global search across categories, notes, accounts, tags, and amounts with retryable error handling, `LedgerCalendar` (Monday-start grid, per-day entry dots, future-date guard, "Record on this day"), `MonthlyReport` (integer-cent totals, daily bar sparkline, peak day, top-5 category breakdown), and long-press "Record again" (`RepeatEntry`).
- **Annual/Monthly Bills, Charts Drill-Down & Asset Account History**:
  - Upgraded `BillScreen` to a horizontally scrollable tabular layout with live privacy-mask refresh, annual-to-monthly navigation, and month-to-home jump.
  - Upgraded `ChartsScreen` with interactive line-chart point selection, clickable category ranking drill-down (`CategorySheet`), return-to-current-period button, and strict `Locale.CHINA` formatting.
  - Added `AssetOverview` / `AssetOverviewStore`, `AccountBadge` (dark-mode adaptive contrast), opening balance editor with concurrent-change guard, and `AccountHistory` (last 100 entries per account including incoming transfers on fallback).
- **Quick-Entry Calculator Keypad & Custom Account Picker**:
  - Replaced numeric keypad with `CalculationKeypad` supporting live `+/-` expressions (exact `BigDecimal` cents, dirty draft preservation across type switches and process restarts).
  - Added searchable `AccountPicker` allowing ad-hoc new accounts without shifting existing draft indices; aligned OCR and payment-notification account matching with loaded custom accounts.
- **Release Gate Hardening**:
  - Added tag-vs-`versionName` check, authoritative Shanghai signing cert enforcement, `aapt2` badging check, and draft-first release publishing to `.github/workflows/release.yml`; added `.github/workflows/release-acceptance.yml` for isolated KVM emulator upgrade & smoke verification and `scripts/verify_release_candidate.sh`.

### 中文

- **首页收支汇总、账单日历、跨月搜索与消费月报（`9290b09`、`9afe3ff`）**：
  - 升级首页头部指标区与快捷入口（账单、日历、预算、图表、月报），新增「全部 / 支出 / 收入」筛选栏，实时重算单日小计与净额（严格排除转账 `type = 2`）。
  - 补齐可重试的跨月全局搜索、`LedgerCalendar`（周一起始月历、收支点阵、未来日期防护、「记到这天」）、`MonthlyReport`（分精度汇总、每日柱图、峰值日与 Top 5 分类占比），以及长按明细「照此记一笔」（`RepeatEntry`）。
- **年/月账单、图表下钻与账户期初流水**：
  - `BillScreen` 升级为可横滚表格式收支结余视图（支持隐私隐藏实时刷新、年账单钻取月账单、月账单返回主页对应月份，优化 360dp 窄屏头部排版）。
  - `ChartsScreen` 支持折线图点选查看金额、点击分类排行打开明细下钻（`CategorySheet`）、「回本期」快捷跳转与显式 `Locale.CHINA` 格式化。
  - 新增 `AssetOverview` / `AssetOverviewStore`、深浅色自适应 `AccountBadge`、带并发冲突校验的期初余额编辑弹窗及账户流水抽屉（`AccountHistory`，最近 100 笔含默认兜底账户转入）。
- **加减计算器键盘与可搜索新增账户**：
  - 记账键盘升级为 `CalculationKeypad`，支持实时 `+`/`−` 算式与精确分求值，切换收支/转账类型及重建后完整保留未完成算式草稿。
  - 新增可搜索/新建账户选择器 `AccountPicker`（保持已有草稿索引稳定），并将 OCR 与支付通知预填的账户匹配切换为动态账户列表。
- **发布门禁加固**：
  - `.github/workflows/release.yml` 增加 tag 与 `versionName` 一致性校验、权威上海签名指纹强校验、`aapt2` badging 核对及 `SHA256SUMS.txt` 自检，并改为默认创建 `draft` 预发布；新增 `.github/workflows/release-acceptance.yml`（隔离模拟器覆盖升级与关键流程冒烟验收）和 `scripts/verify_release_candidate.sh`。

---

## v1.3.0-rc9 · 2026-12-30

### English

- **Google Drive Daily Backup State Durability & Concurrency (`#41`, PRs `#45`, `#49`, `#50`, `#52`, `#54`, `#55`)**:
  - Isolated authoritative enable/cleanup state into a dedicated durable state file independent from `SharedPreferences` metadata, decoupling `stateLock` from disk commits and tracking confirmed vs. effective UI states asynchronously.
  - Persisted `cleanupPending` across process restarts, coordinated active `DailyWorker` lifecycle on disable, handled commit failures safely, and verified remote cleanup completion before any new upload.
- **Record Entry Draft Safety, Rotation & Receipt Retry Hardening (`#34`, `#35`, `#36`, `#37`, PRs `#43`, `#44`, `#46`, `#47`, `#48`)**:
  - Isolated per-type drafts (amount, category, note, account, date, transfer target) with dirty-exit protection and request-generation guards across mid-load screen rotation and category type ownership checks.
  - Retained original `expenseId` and persisted pending receipt retry state across configuration changes and duplicate-save guards; improved WCAG AA contrast and explicit payment account picker UX.
- **In-App Update Security, Sync, WebDAV, CSV & Budget Precision (`#38`, `#39`, `#40`, `#42`, PRs `#44`, `#45`, `#51`, `#53`)**:
  - Enforced fail-closed SHA-256 checksum & APK archive structure verification in `AppUpdatePolicy` / `AppUpdater` (`#39`).
  - Added 3-way merge baseline for account opening balances (`#38`), unified per-segment WebDAV URI encoding across `MKCOL`/`GET`/`PUT` (`#40`), deferred CSV import ledger creation into atomic transaction (`#42`), hardened `BudgetPolicy` with exact cents math & non-finite input sanitization (`#53`), and eliminated all Kotlin compiler warnings (`#51`).

### 中文

- **Google Drive 每日加密备份状态机与持久清理加固（`#41`，PR `#45`、`#49`、`#50`、`#52`、`#54`、`#55`）**：
  - 将启用/清理权威状态隔离至独立持久化状态文件（与 `SharedPreferences` 元数据解耦），`stateLock` 与落盘提交解耦并在 UI 层异步区分确认态与生效态。
  - 跨进程重启持久化 `cleanupPending`，停用时协调活跃 `DailyWorker` 生命周期，妥善处理状态提交失败，并在再次上传前核验旧清理已完成。
- **记账草稿隔离、旋转状态恢复与票据重试防重（`#34`、`#35`、`#36`、`#37`，PR `#43`、`#44`、`#46`、`#47`、`#48`）**：
  - 按收支/转账类型隔离全部草稿字段（含账户与日期），离开与切换时校验未保存草稿；为分类加载与转账目标恢复引入请求代际与类型归属守卫，旋转屏幕不丢待选状态。
  - 在票据写入/重试与页面重建期间保留原始 `expenseId` 并防重复保存；提升 WCAG AA 视觉对比度并优化支付账户显式选择体验。
- **应用内更新安全、同步、WebDAV、CSV 与预算精度加固（`#38`、`#39`、`#40`、`#42`，PR `#44`、`#45`、`#51`、`#53`）**：
  - 应用内更新强制 fail-closed SHA-256 与 APK 压缩结构校验（`#39`）。
  - 补齐账户期初余额三路合并基线（`#38`）、统一 WebDAV `MKCOL`/`GET`/`PUT` 逐段 URI 编码（`#40`）、将 CSV 导入建账本推迟至原子事务内（`#42`）、用精确整数分算法加固 `BudgetPolicy` 并过滤非有限输入（`#53`），同时清零全工程 Kotlin 编译警告（`#51`）。

---

## v1.3.0-rc8 · 2026-12-27

### English

- **In-App GitHub Releases Updater**: Silent startup check & Settings "Check for Updates" entry with download progress, SHA-256 verification, and in-place upgrade via `FileProvider`.
- **Fast Entry & Home UX**: Primary/secondary category search & grouping, 12 corrected category icons, inline note input coordinated with soft/numeric keyboards, always-visible cross-month home search, and compact layout density.
- **Stability & Privacy**: Fixed null `toLedgerId` NPE on deleting normal expenses to Recycle Bin (verified on Android 14 physical device), widget amount masking & PIN lock redaction, monotonic PIN backoff, interactive opening-balance conflict resolution, and CSV formula injection guard.

### 中文

- **应用内在线更新**：启动静默检查 GitHub Releases 与「设置」顶部手动检查更新入口，支持下载进度、SHA-256 校验与同签名覆盖升级。
- **记账与首页体验升级**：新增一级/二级分类分组与搜索、修正 12 个分类图标、备注改为行内直接输入、首页常驻跨月搜索与紧凑布局。
- **稳定性与安全加固**：修复删除普通账单进回收站时的 `toLedgerId` 空指针崩溃；桌面小组件接入隐私金额隐藏与 PIN 锁脱敏；补齐单调时钟 PIN 退避、期初余额交互式冲突解决与 CSV 公式注入防护。

---

## v1.3.0-rc7 · 2026-12-25

### English

- **Room Schema v10 (`asset_openings`) & Google Drive Daily Encrypted Backup**: Persisted per-ledger account opening balances (`asset_openings`), included them in `.rebk` and `.sync-v1`, added optional daily encrypted Google Drive backup (`drive.file` scope), per-item sync conflict resolution dialog (`#11`), and resolved P2 issues `#14`, `#15`, `#16`, `#17` (EXIF orientation decoding, cent-based stats, chunked journal image queries, repository refactoring).

### 中文

- **Room Schema v10（`asset_openings`）与 Google Drive 每日加密备份**：持久化账本账户期初余额并纳入 `.rebk` 与 `.sync-v1`，新增可选 Google Drive 每日加密快照、逐条同步冲突解决弹窗（`#11`），并完成 P2 问题 `#14`、`#15`、`#16`、`#17`（EXIF 旋转校正、全链路分精度统计、手帐图片分片查询与仓库解耦）。

---

## v1.3.0-rc6 · 2026-12-19

### English

- Added per-image diagnostics, cloud recovery, replacement and confirmed removal in Settings. Backup results now survive configuration changes.
- Migrate only the exact legacy S3 checkpoint, atomically retiring it. Moving archives requires explicit confirmation and UUID checks. Expired recycle-bin entries no longer block ledger merges.

### 中文

- 设置新增数据完整性检查，支持定位附件、云端恢复、重新选图和确认移除单个失效引用。备份统计由 ViewModel 保存。
- 仅自动迁移精确匹配的旧 S3 基线，同事务清除旧行。跨配置继承需确认并校验云端 UUID。账本合并前先清理过期回收站记录。

## v1.3.0-rc5 · 2026-12-19

### English

- Recover missing attachments from the same verified remote row or stop sync. Warn about skipped image references in local backups.
- Preserve S3 sync identities through access key rotation and migrate RC4 checkpoints. WebDAV remains account-specific.
- Migrate recycled ledger references atomically. The merge confirmation now includes permanent removal of recycled transfers between the merged ledgers.

### 中文

- 同步仅从对应云端记录补回缺图，无法确认时停止；本地整包备份明确提示跳过的图片引用数量。
- S3 轮换密钥时保留同步身份，兼容 RC4 同步基线；WebDAV 继续按账号隔离。
- 合并账本时在同一事务迁移回收站，确认框明确提示永久清理两账本之间的互转记录（包括回收站）。

## v1.3.0-rc4 · 2026-12-18

### English

- **Android 7 PIN Lock Compatibility & Concurrency Guard (`#8`, `6796241`)**:
  - Extracted shared RFC 8018 `Pbkdf2Sha256` helper (`SecretKeyFactory` with automatic `NoSuchAlgorithmException` fallback to pure-JCA `HmacSHA256` for Android 7.0/7.1 API 24–25) reused by both `PinLockPolicy` and `BackupCipher`.
  - Added `verifying` UI state in `LockScreen` and single-flight `PinVerifyGuard` + `finishOnce` protection in `LockActivity` to eliminate double-tap failure counting and concurrent `finish()` races.
- **Backup & Cloud Sync Resilience (`#9`, `7e40e9e`)**:
  - Added deterministic `resolveExpenseTimestamp` fallback (`exp.date` → positive `createdAt` → `0L`) across `BackupArchiveManager` and `SyncBook`.
  - Gracefully degraded missing/invalid transfer target ledgers (`type == 2`) without aborting whole-DB backup/sync while preserving valid transfers.
  - Safely skipped legacy `content://` and missing/unreadable local images during export while keeping strict validation on restore.
- **Ledger Name Uniqueness, Rename & Safe Delete/Migrate UI (`#10`, `10287cf`)**:
  - Enforced trimmed case-insensitive ledger name uniqueness (`LOWER(TRIM(name))`) in `LedgerDao` and `ExpenseRepository.createLedger` / `renameLedger`.
  - Added `deleteLedger(id, targetLedgerId)` protecting default/last ledgers and migrating expenses/transfers in a single transaction, plus Rename & Delete/Migrate dialogs in `LedgerManageScreen`.
- **S3 Virtual-Hosted-Style & SigV4 Support (`#11` Part 1, `7e40e9e`)**:
  - Added opt-in `useVirtualHostedStyle` (`<bucket>.<host>`) URL resolution and AWS SigV4 canonical host/URI signing across `CloudSyncPolicy`, `CloudStorageClient`, `ProfileStore`, and `SettingsScreen` (retaining Path-Style as the default).
- **Day-Range `BETWEEN` Boundary Fix (`#13`, `10287cf`)**:
  - Unified `ExpenseRepository.createDayRange(Date)` returning `[00:00:00.000, 23:59:59.999]` across `DiscoverViewModel`, `QuickRecordWidgetProvider`, and `RecordViewModel` (including 30-day anomaly window upper bound).
- **CI, Release Workflow & Dependency Hygiene (`#12`, `e8f879e`, PRs `#18`–`#22`, `#24`)**:
  - Added `adb wait-for-device` + `sys.boot_completed` + `pm path android` readiness polling to `android-migration-test.yml`, split Release/Debug steps in `release.yml`, grouped/bounded `dependabot.yml`, and expanded JVM tests to **27 suites / 181 tests**.

### 中文

- **Android 7 PIN 锁兼容降级与并发防抖（`#8`，`6796241`）**：
  - 抽离共享 RFC 8018 `Pbkdf2Sha256` 派生工具（优先 `SecretKeyFactory`，在 Android 7.0/7.1 API 24–25 缺算法时自动降级纯 JCA `HmacSHA256`），由 `PinLockPolicy` 与 `BackupCipher` 共同复用。
  - 在 `LockScreen` 与 `LockActivity` 补齐 `verifying` 禁用态、`PinVerifyGuard` 单飞闸门与 `finishOnce`，彻底消除快速双击导致的误计次与重复回调竞态。
- **本地加密备份与云同步异常数据容错（`#9`，`7e40e9e`）**：
  - `BackupArchiveManager` 与 `SyncBook` 新增 `resolveExpenseTimestamp` 确定性兜底（`exp.date` → 正向 `createdAt` → `0L`），并安全降级缺失转账目标账本与失效 `content://` / 丢失图片引用，不再阻塞整库备份与同步。
- **账本重名校验、重命名与安全迁移删除（`#10`，`10287cf`）**：
  - 在 `LedgerDao` 与 `ExpenseRepository` 强制去首尾空白且大小写不敏感的账本唯一性校验；在 `LedgerManageScreen` 补齐「重命名」与「安全删除并迁移账单/转账」弹窗（保护默认与唯一账本）。
- **S3 Virtual-Hosted-Style 与 SigV4 支持（`#11` 第一阶段，`7e40e9e`）**：
  - 在 `CloudSyncPolicy`、`CloudStorageClient`、`ProfileStore` 与 `SettingsScreen` 新增可选 `<bucket>.<host>` Virtual-Hosted-Style URL 与 AWS SigV4 规范主机/路径签名（默认保留 Path-Style 兼容，并补齐黄金单测）。
- **单日 `BETWEEN` 边界修复（`#13`，`10287cf`）**：
  - 统一 `ExpenseRepository.createDayRange(Date)` 返回 `[00:00:00.000, 23:59:59.999]`，修复 `DiscoverViewModel`、`QuickRecordWidgetProvider` 与 `RecordViewModel` 跨次日零点多算 1 毫秒的问题。
- **CI、Release 流水线与依赖治理（`#12`，`e8f879e`，PR `#18`–`#22`、`#24`）**：
  - 为 `android-migration-test.yml` 补齐模拟器 `sys.boot_completed` 与 `package` 服务就绪等待，拆分 `release.yml` Release/Debug 打包步骤，优化 `dependabot.yml` 分组与版本上限，JVM 单元测试扩充至 **27 套 / 181 项**。

---

## v1.3.0-rc3 · 2026-12-18

### English

- **On-Device Chinese Receipt OCR (`d4ceb71`)**:
  - Integrated Google ML Kit Chinese Text Recognition (`text-recognition-chinese:16.0.1`) via `ReceiptRecognizer`, `ReceiptDialog`, and `ReceiptOcrPolicy`.
  - Applies EXIF orientation correction and 4MP downsampling; extracts merchant, payment account, recommended category, and actual paid amount for human review before filling the draft (never auto-saves silently).
- **Tink Streaming Authenticated Encryption Backup (`REBK0002`)**:
  - Upgraded local `.rebk` archives to PBKDF2-HMAC-SHA256 (600,000 iterations) + Google Tink `AesGcmHkdfStreaming` (`1.24.0`), supporting up to 512 MiB decompressed payload (8 MiB per text entry, 4,096 entries max) while preserving backward recovery for `REBK0001` and legacy ZIP archives.
- **Privacy Management & Open-Source Wrap-Up (`d4ceb71`, `10ed2b2`)**:
  - Added privacy disclosure in Settings (storage location, ML Kit / AI / Voice network usage, and system Clear Data entry).
  - Added `.github/workflows/android-ci.yml`, `Migration8To9Test`, and `DataTransferManagerTest`; standardized repository governance (`LICENSE`, `SECURITY.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, bilingual READMEs, Issue/PR templates, Dependabot, and `release.yml`).

### 中文

- **本机中文票据图片识别（`d4ceb71`）**：
  - 接入随包安装的 Google ML Kit 中文文字识别（`ReceiptRecognizer`、`ReceiptDialog`、`ReceiptOcrPolicy`），支持 EXIF 方向校正与 4MP 降采样。
  - 自动提取商户、支付方式、推荐分类与实付金额，经人工核对后填入记账草稿，不静默自动保存。
- **Tink 流式认证加密备份（`REBK0002`）**：
  - 本地 `.rebk` 备份升级为 PBKDF2-HMAC-SHA256（600,000 次迭代）+ Google Tink `AesGcmHkdfStreaming`，支持最高 512 MiB 解压载荷（单文本上限 8 MiB、最多 4,096 个条目），并兼容恢复 `REBK0001` 与旧 ZIP 归档。
- **隐私披露与开源规范收口（`d4ceb71`、`10ed2b2`）**：
  - 设置页新增数据位置说明、ML Kit / AI / 语音联网披露与系统清除本机数据入口。
  - 补齐 `android-ci.yml`、`Migration8To9Test` 与 `DataTransferManagerTest`；完善开源社区治理文档、中英双语 README、架构/功能展示图、Dependabot 与 Release 自动化发布流水线。

---

## v1.3.0-rc2 · 2026-12-12

### English

- **Room Schema v9 & Integer-Cents Migration (`68330e1`)**:
  - Migrated `expenses.amount` to `amountCents` (`INTEGER NOT NULL`) via `MIGRATION_8_9` using decimal `HALF_UP` rounding (`MoneyMath.toCents`), preserving transaction IDs, `toLedgerId`, `tags`, and receipt image associations.
  - Updated `ExpenseDao` aggregations to sum integer cents in SQL before converting to yuan; added `sync_checkpoint` table.
- **Conflict-Aware Multi-Device Cloud Sync (`.sync-v1`) & Encrypted `.rebk` (`REBK0001`)**:
  - Rebuilt cloud sync around persistent UUIDs, `SyncMerge` three-way merging, common-ancestor summaries, and tombstones (`.sync-v1`), stopping auto-merge on concurrent edits for explicit local/cloud resolution.
  - Introduced PBKDF2-HMAC-SHA256 (600,000 rounds) + AES-GCM encrypted local `.rebk` backups (`REBK0001`).

### 中文

- **Room Schema v9 与整数分精度迁移（`68330e1`）**：
  - 通过 `MIGRATION_8_9` 将 `expenses` 浮点金额按十进制 `HALF_UP` 四舍五入迁移为 `amountCents` 整数分，完整保留账单 ID、转账目标账本、标签与票据关联；SQL 聚合先按分求和再换算元，并新增 `sync_checkpoint` 基线表。
- **冲突感知多端云同步（`.sync-v1`）与本地加密备份（`REBK0001`）**：
  - 云端同步重构为基于持久 UUID、`SyncMerge` 三路合并、共同版本摘要与删除标记的冲突感知双向同步，双端并发修改时暂停自动合并并交由用户抉择；本地备份切换为 PBKDF2（600,000 轮）+ AES-GCM 加密 `.rebk`。

---

## v1.3.0-rc1 · 2026-12-12

### English

- **Credential Hardening & Data Reliability (`82c330f`)**:
  - Merged CSV single-row inline edit/retry UI and Discover full-screen image error placeholder with tap-to-retry (`ab6a46a`).
  - Added `CredentialStore` using Android Keystore AES-GCM bound with endpoint AAD to protect AI keys, backup passphrases, and WebDAV/S3 credentials.
  - Fixed same-second same-amount deduplication over-counting and ensured corrupted journal records cannot silently skip transaction rollback across expenses/ledgers.

### 中文

- **凭据硬件级加密与数据可靠性加固（`82c330f`）**：
  - 合并 CSV 失败单行编辑重试 UI 与手帐全屏图片失败点击重试（`ab6a46a`）。
  - 新增 `CredentialStore`（Android Keystore AES-GCM + 绑定 `endpoint` AAD）保护敏感凭据；修复同秒同额账单去重误判与坏手帐导致账单/账本事务一致性问题。

---

## v1.2.0 · 2026-11-07

### English

- **Multi-Device BYOC Sync & Android 15/16 Edge-to-Edge (`9c188ab`, `231035d`, `0ff69f3`)**:
  - Added zero-SDK WebDAV (Jianguoyun / custom WebDAV) & AWS SigV4 S3 sync (`CloudStorageClient`, `CloudSyncManager`, `CloudSyncWorker`).
  - Shipped per-ledger monthly budgets & 3-tier warnings (`BudgetPolicy`), `ALL_LEDGERS_ID` summary view, historical chart period navigator + MPAndroidChart donut chart, 7-column mood calendar grid, 7-column CSV scoped export + SHA-256 duplicate-import guard, payment accounts, 4×1 `QuickRecordWidgetProvider`, Release R8 + `shrinkResources`, and Android 15/16 Edge-to-Edge WindowInsets fixes.

### 中文

- **多设备 BYOC 云端同步、预算小组件与 Edge-to-Edge 适配（`9c188ab`、`231035d`、`0ff69f3`）**：
  - 零第三方 SDK 接入坚果云/WebDAV 与 S3 兼容协议（AWS SigV4）；落地按账本独立月度预算与三级预警、全账本汇总视图、图表历史周期切换与环形饼图、7 列心情日历网格、7 列范围筛选 CSV 导出与 SHA-256 防重导入、支付账户维度、4×1 桌面快捷小组件、Release R8 混淆加固以及 Android 15/16 Edge-to-Edge 适配。

---

## v1.1.0 · 2026-10-29

### English

- **100% Jetpack Compose Material 3 Migration & Security Review Fixes (`e665bc6`, `e4d4c4b`)**:
  - Migrated all screens from legacy XML/Controller classes to Jetpack Compose + Material 3 and removed residual View components.
  - Completed first security & correctness batch audit: salted PBKDF2 PIN lock + exponential lockout backoff + `ProcessLifecycleOwner`/`ACTION_SCREEN_ON` + `FLAG_SECURE`, `secure_prefs` backup exclusions, CSV transfer row fidelity, Room v8 migration & emulator regression fixes.

### 中文

- **全量 Jetpack Compose Material 3 迁移与首轮安全/正确性审查收口（`e665bc6`、`e4d4c4b`）**：
  - 全部页面迁移至 Jetpack Compose + Material 3 并清理遗留 XML/View 控件；完成加盐 PBKDF2 PIN 锁与退避锁定、`FLAG_SECURE`、`secure_prefs` 备份隔离、CSV 转账保真与模拟器回归修复。

---

## v1.0.0 · 2026-10-28

### English

- **PRD V1/V1.5/V2 Functional Baseline (`a0c3446` – `cad7f02`)**:
  - Completed `ViewModel + launchIo` async consolidation, daily/cycle/anomaly reminders, instant undo + 7-day recycle bin, inter-ledger transfers, journal search, category learning, receipt images & tags, voice entry, OpenAI-compatible AI text parsing, and experimental payment notification listener.

### 中文

- **PRD V1/V1.5/V2 功能基线落地（`a0c3446` – `cad7f02`）**：
  - 完成全工程 `ViewModel + launchIo` 异步收口、每日/周期/异常提醒、保存即时撤销与 7 天回收站、账本间转账、手帐搜索、自动分类推荐、票据图片与标签、语音记账、OpenAI 兼容 AI 解析及实验性支付通知监听。
