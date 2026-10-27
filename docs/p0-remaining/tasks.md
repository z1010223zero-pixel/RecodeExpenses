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
