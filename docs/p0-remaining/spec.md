# P0 剩余项规格：Room 索引 v6 + 四大主流程 ViewModel/协程改造

## 1. 背景

- 仓库：`/home/zero/code/RecodeExpenses`，分支 `refactor/p0-record-pipeline`（有未提交改动）。
- 技术栈：Java + XML Views，Room 2.6.1，AGP 8.13.2，Kotlin 2.2.21，JDK 17 target。
- P0-1（记录写入链路）已完成并过沙箱编译 + 5 个 JVM 单测：`RecordExpensesApp.kt`、`AppContainer.kt`、`domain/TransactionDraft.kt`、`domain/TransactionStore.kt`、`domain/RecordTransactionUseCase.kt`、`data/RoomTransactionStore.kt`。
- 数据库当前 `version = 5`（[AppDatabase.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/database/AppDatabase.java)），迁移定义在 [DatabaseProvider.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java)。
- 本机 16G 内存不足，**禁止在本机跑 Gradle / 模拟器**；验证统一走 InstaBox builder 沙箱（无 KVM，跑不了 instrumented 测试）。
- 未经用户确认不 commit / push。

## 2. 范围

### 本次要做

1. `schema v6`：为高频查询补索引，新增 `5 → 6` 迁移，补 JVM 迁移一致性测试。
2. ViewModel / 协程改造，严格限定 4 个主流程界面：
   - `RecordActivity`
   - `DetailsScreenController`
   - `ChartsScreenController`
   - `DiscoverFragment`

### 本次不做

- 其余仍使用裸线程的 9 处文件（`SettingsActivity`、`BillActivity`、`MyFragment`、`LedgerManagementActivity`、`CategoryManagementActivity`、`DatabaseProvider.seedDefaultsIfNeeded`）留 P1，回复中说明。
- 不新增 instrumented 测试执行（沙箱无模拟器）；不跑真机。
- 不改 UI 布局、不改业务规则、不改 `RecordTransactionUseCase` 语义。

## 3. 依赖变更

文件：[app/build.gradle](file:///home/zero/code/RecodeExpenses/app/build.gradle)

在 `dependencies` 中新增：

```groovy
implementation 'androidx.lifecycle:lifecycle-viewmodel-ktx:2.6.2'
implementation 'androidx.lifecycle:lifecycle-runtime-ktx:2.6.2'
implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3'
```

说明：`lifecycle-viewmodel-ktx` 提供 `viewModelScope` 与 `ViewModelProvider.Factory` 配套；与 appcompat 1.6.1 自带的 lifecycle 2.5.1 向后兼容，显式升到 2.6.2 与 Room 2.6.1 同代。

## 4. Schema v6

### 4.1 实体索引声明

| 文件 | 实体 | 新增 `@Index` | 依据查询 |
|---|---|---|---|
| [Expense.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/model/Expense.java) | `expenses` | `(ledgerId, date)`、`(ledgerId, type, date)` | `ExpenseDao.getExpensesByLedgerAndDateRange`、`getTotalAmountByLedgerAndType`、`getExpensesByLedgerTypeAndDateRange`、`getCategoryStatsByLedgerAndType` |
| [Journal.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/model/Journal.java) | `journals` | `(journalDate, kind)`、`(kind, updatedAt)` | `JournalDao.getByDateAndKind`、`listByDateRangeAndKind`、`listByKind` |
| [JournalImage.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/model/JournalImage.java) | `journal_images` | `(journalId)` | `JournalImageDao.getByJournalId`、`countByJournalId`、`getMaxSortOrder` |

写法定稿示例：

```java
@Entity(tableName = "expenses", indices = {
        @Index(value = {"ledgerId", "date"}),
        @Index(value = {"ledgerId", "type", "date"})
})
```

```java
@Entity(tableName = "journals", indices = {
        @Index(value = {"journalDate", "kind"}),
        @Index(value = {"kind", "updatedAt"})
})
```

```java
@Entity(tableName = "journal_images", indices = {
        @Index(value = {"journalId"})
})
```

索引名必须与 Room 默认命名一致（迁移 SQL 与实体声明才能对齐）：

- `index_expenses_ledgerId_date`
- `index_expenses_ledgerId_type_date`
- `index_journals_journalDate_kind`
- `index_journals_kind_updatedAt`
- `index_journal_images_journalId`

### 4.2 版本与迁移

- [AppDatabase.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/database/AppDatabase.java)：`version = 5` → `version = 6`，`exportSchema` 改为 `true`；`app/build.gradle` 的 `defaultConfig` 配置 `room.schemaLocation = $projectDir/schemas`，导出 `6.json` 供一致性测试读取。
- [DatabaseProvider.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/database/DatabaseProvider.java)：
  - 新增 `private static final Migration MIGRATION_5_6`，执行 5 条 `CREATE INDEX IF NOT EXISTS`。
  - SQL 抽成 `static final String[] MIGRATION_5_6_STATEMENTS`，迁移体循环执行；暴露 `public static Migration migration5To6()` 与 `public static String[] migration5To6Statements()`（后者供 JVM 一致性测试读取）。
  - `getDatabase()` 的 `addMigrations(...)` 追加 `MIGRATION_5_6`。

迁移 SQL（顺序固定）：

```sql
CREATE INDEX IF NOT EXISTS index_expenses_ledgerId_date ON expenses(ledgerId, date)
CREATE INDEX IF NOT EXISTS index_expenses_ledgerId_type_date ON expenses(ledgerId, type, date)
CREATE INDEX IF NOT EXISTS index_journals_journalDate_kind ON journals(journalDate, kind)
CREATE INDEX IF NOT EXISTS index_journals_kind_updatedAt ON journals(kind, updatedAt)
CREATE INDEX IF NOT EXISTS index_journal_images_journalId ON journal_images(journalId)
```

说明：3→4 的 `rebuildExpensesTable` 会重建 `expenses` 表，索引在 5→6 统一补建，历史升级链（1→6）仍完整；`IF NOT EXISTS` 保证重复执行安全。

### 4.3 迁移一致性测试（JVM，可在沙箱执行）

新增 `app/src/test/java/com/example/recordexpenses/database/Migration5To6Test.kt`：

1. `schemaIndicesMatchMigrationStatements()`：
   - 读取 Room 导出的 `app/schemas/com.example.recordexpenses.database.AppDatabase/6.json`（单测工作目录为模块目录；Room 2.6 的目录名即数据库全限定名）。
   - 用正则提取其中全部 `CREATE INDEX IF NOT EXISTS ...`，得到「索引名 → 列顺序」；schema 中表名是 `${TABLE_NAME}` 占位符，表名由索引命名规则反推。
   - 将迁移语句同样解析为「索引名 → 列顺序」，并校验迁移语句中的 `ON <table>` 与索引名 `index_<table>_<cols>` 自洽。
   - 断言：两份映射完全相等且共 5 条，从而保证新装库与升级库索引结构一致。
2. `migrationStatementsAreIdempotentAndNonDestructive()`：断言 5 条语句均以 `CREATE INDEX IF NOT EXISTS` 开头，且不含 `ALTER` / `DROP` / `INSERT` / `UPDATE` / `DELETE` / `REFERENCES` 关键字（整词匹配，避免 `updatedAt` 误判）。

说明：Room 的 `@Entity` 注解为 CLASS 保留级别，运行时反射取不到，因此以 Room 导出的 schema JSON 作为实体声明的事实来源；instrumented `MigrationTestHelper` 校验需设备，本次沙箱不执行。

## 5. ViewModel 层

新增包 `com.example.recordexpenses.ui`，全部 Kotlin，回调统一在主线程（`viewModelScope` 默认 Main，IO 用 `withContext(Dispatchers.IO)`）。

### 5.1 构造函数与 API

| 文件 | 类 | 依赖 | 公开 API |
|---|---|---|---|
| `ui/RecordViewModel.kt` | `RecordViewModel` | `ExpenseRepository`, `RecordTransactionUseCase` | `loadCategories(type: Int, onLoaded: (List<Category>) -> Unit)`；`save(type: Int, amount: Double, categoryName: String, note: String, onResult: (SaveResult) -> Unit, onError: (Throwable) -> Unit)` |
| `ui/DetailsViewModel.kt` | `DetailsViewModel` | `ExpenseRepository` | `loadMonth(year: Int, month: Int, onLoaded: (MonthOverview) -> Unit, onError: (Throwable) -> Unit)`；`loadCategories(type: Int, onLoaded: (List<Category>) -> Unit)`；`updateExpense(expense: Expense, onDone: () -> Unit)`；`deleteExpense(expense: Expense, onDone: () -> Unit)` |
| `ui/ChartsViewModel.kt` | `ChartsViewModel` | `ExpenseRepository` | `loadChart(type: Int, period: Int, onLoaded: (ChartData) -> Unit)` |
| `ui/DiscoverViewModel.kt` | `DiscoverViewModel` | `JournalRepository` | `loadMonth(year: Int, month: Int, withInspiration: Boolean, onLoaded: (DiscoverBundle) -> Unit)`；`loadInspiration(onLoaded: (DiscoverBundle) -> Unit)`；`saveDiary(content: String, imageUris: List<String>, onDone: () -> Unit)`；`saveInspiration(content: String, imageUris: List<String>, onDone: () -> Unit)`；`loadImages(journalId: Long, onLoaded: (List<JournalImage>) -> Unit)` |

为便于 Java 调用，回调参数统一使用 `java.util.function.Consumer<T>` / `Runnable`（而非 Kotlin 函数类型，避免 Java 端被迫写 `return Unit.INSTANCE`）。

`DiscoverBundle`（同文件）：

```kotlin
class DiscoverBundle(
    val diary: List<Journal>,
    val inspirations: List<Journal>,
    val images: Map<Long, List<JournalImage>>
)
```

`images` 在 IO 线程内由 `journalRepository.listImages(id)` 聚合，替代 Fragment 里的 `buildImageMap`。

`save` 内部保持 P0-1 语义：`repository.resolveActiveLedgerId()` → `TransactionDraft.manual(...)` → `recordTransaction.execute(...)`，UI 只消费 `SaveResult`。

### 5.2 工厂

`ui/AppViewModelFactory.kt`：

```kotlin
class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T
}
```

按 `isAssignableFrom` 分派 4 个 ViewModel；未知类型抛 `IllegalArgumentException`。

### 5.3 容器

[AppContainer.kt](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/AppContainer.kt) 新增：

```kotlin
val journalRepository: JournalRepository by lazy { JournalRepository(appContext) }
val viewModelFactory: ViewModelProvider.Factory by lazy { AppViewModelFactory(this) }
```

## 6. 四个界面的替换点

### 6.1 [RecordActivity.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/RecordActivity.java)

- `onCreate`：`new ViewModelProvider(this, container.getViewModelFactory()).get(RecordViewModel.class)`，删除 `ExpenseRepository` 字段。
- `loadCategories()`（当前 107–115 行）：`viewModel.loadCategories(currentType, loaded -> {...})`。
- `saveExpense()`（当前 271–295 行）：`viewModel.save(currentType, amount, category.getName(), noteText, result -> {...}, error -> {...})`；成功分支保留 `Toast` + `setResult` + `finish()`。

### 6.2 [DetailsScreenController.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/DetailsScreenController.java)

- 构造器：`new ViewModelProvider(activity, factory).get(DetailsViewModel.class)`（factory 来自 `(RecordExpensesApp) activity.getApplication()`），删除 `ExpenseRepository` 字段。
- `refresh()`（197–227）：`viewModel.loadMonth(selectedYear, selectedMonth, overview -> {...原 UI 逻辑...}, error -> isSwitchingMonth = false)`；日志移入回调用 UI 线程打印或保留在 VM 内（定稿：日志留在 VM 的 IO 段）。
- `showEditExpenseDialog()`（261–265）：`viewModel.loadCategories(expense.getType(), categories -> showEditDialogOnUi(...))`。
- `saveEditedExpense()`（328–338）：`viewModel.updateExpense(updatedExpense, () -> {...})`。
- `deleteExpense()`（379–386）：`viewModel.deleteExpense(expense, () -> {...})`。

### 6.3 [ChartsScreenController.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/ChartsScreenController.java)

- 构造器：`new ViewModelProvider(activity, factory).get(ChartsViewModel.class)`，删除 `ExpenseRepository` 字段（静态常量 `TYPE_*` / `PERIOD_*` 仍用 `ExpenseRepository` 引用）。
- `refresh()`（63–66）：`viewModel.loadChart(currentType, currentPeriod, data -> render(data))`。

### 6.4 [DiscoverFragment.java](file:///home/zero/code/RecodeExpenses/app/src/main/java/com/example/recordexpenses/DiscoverFragment.java)

- `onCreateView`：`new ViewModelProvider(this, factory).get(DiscoverViewModel.class)`，删除 `JournalRepository` 字段。
- `loadDiaryAndInspiration()`（178–201）→ `viewModel.loadMonth(year, monthZero, true, bundle -> {...})`。
- `loadDiaryJournals()`（210–230）→ `viewModel.loadMonth(year, monthZero, false, bundle -> {...})`，`inspirations` 忽略。
- `loadInspirationMessages()`（234–248）→ `viewModel.loadInspiration(bundle -> {...})`。
- `saveDiary()`（368–373）→ `viewModel.saveDiary(content, selectedImageUris, () -> finishSendAndReload(false))`。
- `saveInspiration()`（384–387）→ `viewModel.saveInspiration(content, selectedImageUris, () -> finishSendAndReload(true))`。
- `showDetail()`（436–456）→ `viewModel.loadImages(journal.getId(), images -> {...})`，保留 `isAdded()` 双重判断。
- `buildImageMap` 删除（逻辑并入 VM）。`buildDayStripItems` 保留在 Fragment（纯内存计算）。

回调内统一保留原有 UI 逻辑；`Discover` 的 bundle 回调首行加 `if (!isAdded()) return;`，避免 ViewModel 跨配置变更回调到已销毁视图。

## 7. 验证（沙箱）

`/home/zero/code/RecodeExpenses` 源码打包上传到 `/data/workspace/RecodeExpenses` 后执行：

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain \
  -Dorg.gradle.jvmargs=-Xmx3g --max-workers=2
```

验收标准：

1. `BUILD SUCCESSFUL`，`assembleDebug` 产出 APK。
2. `testDebugUnitTest` 全部通过（原 5 个 + 新增 `Migration5To6Test` 2 个）。
3. 4 个目标文件中 `new Thread` / `runOnUiThread` 数量为 0。
4. `AppDatabase` 版本为 6，5 条索引 SQL 与实体 `@Index` 名称一一对应。
5. 不 commit、不 push，输出改动清单与沙箱结果等待用户确认。

## 8. 已确认决策

- 索引只加 5 条，覆盖现有 DAO 的 `ledgerId/type/date`、`journalDate/kind/updatedAt`、`journalId`；`deleted_transactions`、`categories`、`ledgers` 数据量小且无高频过滤，不加。
- ViewModel 采用回调式 API（而非 LiveData/StateFlow），因为现有 4 个界面是 Java + 命令式 UI，回调改动最小且不引入新的生命周期观察代码。
- 迁移一致性用「Room 导出 schema JSON ↔ 迁移 SQL」的 JVM 测试覆盖；instrumented `MigrationTestHelper` 校验需设备，本次不执行。
- 其余 9 处裸线程不在本次范围。
