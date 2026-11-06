# Agent Guide

这份文档面向进入该仓库继续开发或维护的开发者与 Agent，说明当前代码的真实架构、核心入口与演进约束。

## 一句话概览

这是一个单模块 Android 原生记账与轻手帐应用（Java 17 数据底座 + Kotlin 业务与 Jetpack Compose Material 3 界面）。数据库已演进至 **Room v8**，异步操作统一收口至 `ViewModel + viewModelScope (launchIo)`，核心业务规则抽离为 `domain/*Policy` 纯逻辑类并配有完整 JVM 单测。

## 文档基线

- 产品目标与范围：[doc/prd.md](doc/prd.md)
- 阶段开发进展：[doc/progress.md](doc/progress.md)
- 代码审查与缺陷修复台账：[REVIEW_FIXES.md](REVIEW_FIXES.md)

## 当前代码基线（重要事实）

1. **UI 已全面迁移至 Jetpack Compose（Material 3）**：
   - 旧文档中提到的 `DetailsScreenController.java`、`ChartsScreenController.java` 及大部分页面业务 XML 布局均已退役。
   - 所有 Activity/Fragment 仅作为生命周期与系统 Launcher（SAF/相册/语音/权限）宿主，实际渲染均在 `ui/<feature>/*Screen.kt` 中完成。
2. **数据库版本为 `version = 8`**：
   - 位于 [AppDatabase.java](app/src/main/java/com/example/recordexpenses/database/AppDatabase.java) 与 [DatabaseProvider.java](app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java)。
   - `1 → 8` 迁移链完整，`app/schemas/` 下存有 `6.json`、`7.json`、`8.json`，并由 `Migration5To6Test`、`Migration6To7Test`、`Migration7To8Test` 校验 Schema 与迁移语句一致性。
3. **无裸线程**：
   - 业务层异步全部通过 `ui/ViewModelIo.kt` 的 `launchIo` 在 `viewModelScope` 中执行，数据库种子与过期回收站清理通过 `DatabaseProvider` 单线程执行器完成。
4. **启动密码（PIN 锁）与外部选择器协同**：
   - `RecordExpensesApp` 通过 `ProcessLifecycleOwner` 和 `ACTION_SCREEN_ON` 管理锁屏闸门。
   - **关键约定**：在任何 Activity/Fragment 中主动拉起系统相册、SAF 文件选择器、语音识别或系统设置页之前，必须调用 `RecordExpensesApp.suppressNextForegroundLock(context)`，避免用户从系统选择器返回时误触发锁屏。

## 关键模块导航

### 1. 导航与首页明细
- [NavigationActivity.kt](app/src/main/java/com/example/recordexpenses/NavigationActivity.kt) + [MainNavScreen.kt](app/src/main/java/com/example/recordexpenses/ui/nav/MainNavScreen.kt)
- [DetailsFragment.kt](app/src/main/java/com/example/recordexpenses/DetailsFragment.kt) + [DetailsScreen.kt](app/src/main/java/com/example/recordexpenses/ui/details/DetailsScreen.kt) + [DetailsViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/DetailsViewModel.kt)
- **注意**：修改账单时必须通过 `DetailsFragment.copyExpense` 保留 `toLedgerId`（转账目标账本）与 `tags`（标签）；转账（`type = 2`）无分类语义，点击或编辑时走快速金额编辑（`fullEdit = false`）。

### 2. 记账主链路（含语音 / AI / 票据 / 转账）
- [RecordActivity.kt](app/src/main/java/com/example/recordexpenses/RecordActivity.kt) + [RecordScreen.kt](app/src/main/java/com/example/recordexpenses/ui/record/RecordScreen.kt) + [RecordViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/RecordViewModel.kt)
- [RecordTransactionUseCase.kt](app/src/main/java/com/example/recordexpenses/domain/RecordTransactionUseCase.kt) + [RoomTransactionStore.kt](app/src/main/java/com/example/recordexpenses/data/RoomTransactionStore.kt)
- **注意**：`ExpenseDao.insertExpense` 返回 `long` 生成主键，并由 `RoomTransactionStore` / `ExpenseRepository` 回写到 `expense.setId(id)`，后续保存票据图片 `saveReceipts(expenseId)` 依赖该非零 ID。

### 3. 统计、账单与图表
- [BillActivity.kt](app/src/main/java/com/example/recordexpenses/BillActivity.kt) + [BillScreen.kt](app/src/main/java/com/example/recordexpenses/ui/bill/BillScreen.kt) + [BillViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/BillViewModel.kt)
- [ChartsFragment.kt](app/src/main/java/com/example/recordexpenses/ChartsFragment.kt) + [ChartsScreen.kt](app/src/main/java/com/example/recordexpenses/ui/charts/ChartsScreen.kt) + [ChartsViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/ChartsViewModel.kt)
- **注意**：所有收入/支出汇总（月总览、月账单、年账单、图表、我的页累计金额）均严格排除 `type = 2`（转账）。

### 4. 发现页手帐（全部 / 灵感 / 日记）
- [DiscoverFragment.kt](app/src/main/java/com/example/recordexpenses/DiscoverFragment.kt) + [DiscoverScreen.kt](app/src/main/java/com/example/recordexpenses/ui/discover/DiscoverScreen.kt) + [DiscoverViewModel.kt](app/src/main/java/com/example/recordexpenses/ui/DiscoverViewModel.kt)
- [JournalRepository.java](app/src/main/java/com/example/recordexpenses/JournalRepository.java)
- **注意**：外部选图统一经 [LocalImageStore.kt](app/src/main/java/com/example/recordexpenses/LocalImageStore.kt) 拷贝至 `filesDir/images` 落库本地 `file://` URI，避免 `content://` 临时授权失效。

### 5. CSV 导入导出与回收站
- [SettingsActivity.kt](app/src/main/java/com/example/recordexpenses/SettingsActivity.kt) + [DataTransferManager.java](app/src/main/java/com/example/recordexpenses/DataTransferManager.java) + [CsvExpenseParser.java](app/src/main/java/com/example/recordexpenses/CsvExpenseParser.java) + [CsvRetryEngine.java](app/src/main/java/com/example/recordexpenses/CsvRetryEngine.java)
- [RecycleBinActivity.kt](app/src/main/java/com/example/recordexpenses/RecycleBinActivity.kt) + [RecycleBinScreen.kt](app/src/main/java/com/example/recordexpenses/ui/recyclebin/RecycleBinScreen.kt)
- **注意**：回收站快照 JSON 包含 `id/ledgerId/category/amount/type/date/note/toLedgerId/tags/accountName/receiptUris`，恢复时一并还原账单行与 `expense_images` 票据记录。

## 后续演进方向

1. **交互完善**：记账页「保存并继续」按钮与保存后即时撤销入口；明细编辑弹窗支持修改 `tags` 与转账目标账本。
2. **多账本汇总与 CSV 增强**：支持「全账本汇总」统计视图切换；CSV 导出补充账本/标签列并支持导入文件 Hash 防重。
3. **架构演进**：逐步将 [ExpenseRepository.java](app/src/main/java/com/example/recordexpenses/ExpenseRepository.java) 按领域拆分为更细粒度的 Kotlin Repository；评估金额字段由 `double` 迁移至 `long`（分，Schema v9）。
