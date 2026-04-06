# RecordExpenses

`RecordExpenses` 是一个基于原生 Android 的个人记账应用，当前聚焦于本地单机记账场景，支持收支记录、月度明细、账单统计、图表分析、个人信息管理，以及 Excel 导入导出。

## 项目目标

- 提供轻量、离线可用的个人账本体验
- 以本地 Room 数据库作为唯一数据源
- 通过多页面和底部导航覆盖常见记账路径
- 保持 Java + XML 的简单工程结构，降低维护门槛

## 技术栈

- 语言：Java 8
- UI：Android Views + XML
- 架构形态：轻量分层，`Activity/Fragment + Controller + Repository + Room`
- 数据库：Room / SQLite
- 图表：MPAndroidChart
- Excel 导入导出：JExcelAPI (`jxl`)
- 构建：Gradle 9.0.0 + Android Gradle Plugin 8.13.2
- 最低系统版本：Android 7.0 (`minSdk 24`)
- 目标版本：Android 14 (`targetSdk 34`)

## 模块结构

项目目前是单模块结构：

- 根工程：Gradle 与仓库配置
- `app`：主应用模块，包含界面、数据库、导入导出和个人设置逻辑

`app/src/main/java/com/example/recordexpenses` 主要按职责拆分：

- 页面入口：`NavigationActivity`、`BillActivity`、`ChartActivity`、`RecordActivity`、`AccountSettingsActivity`、`SettingsActivity`
- Fragment：`DetailsFragment`、`ChartsFragment`、`DiscoverFragment`、`MyFragment`
- 控制器：`DetailsScreenController`、`ChartsScreenController`
- 数据层：`ExpenseRepository`
- 本地存储：
  - Room：`database/`、`dao/`、`model/`
  - 偏好配置：`ProfileStore`
- 工具类：`DatePickerDialogs`、`DataTransferManager`、`CategoryCatalog`
- 适配器：`adapter/`

## 页面与功能

### 1. 明细页

- 展示当前选中月份的收入、支出汇总
- 展示该月份的记账列表
- 支持点击左上角年月切换查看月份
- 支持跳转到账单页、图表页和记账页

关键实现：

- [`DetailsFragment`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DetailsFragment.java)
- [`DetailsScreenController`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DetailsScreenController.java)

### 2. 记账页

- 支持支出 / 收入类型切换
- 进入后先选类目，再显示底部固定金额面板
- 金额面板使用自定义数字键盘，不依赖系统输入法
- 支持填写备注并保存到本地数据库

关键实现：

- [`RecordActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\RecordActivity.java)
- [`CategoryAdapter`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\adapter\CategoryAdapter.java)
- [`activity_record.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\activity_record.xml)

### 3. 账单页

- 支持月账单 / 年账单切换
- 左上角年份可切换
- 当选择当前年份时，月账单不会展示未来月份
- 汇总展示总收入、总支出、结余

关键实现：

- [`BillActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\BillActivity.java)

### 4. 图表页

- 支持收入 / 支出切换
- 支持周 / 月 / 年周期切换
- 展示趋势折线图和分类排行榜

关键实现：

- [`ChartsFragment`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\ChartsFragment.java)
- [`ChartsScreenController`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\ChartsScreenController.java)

### 5. 我的页

- 展示昵称、账号 ID、统计信息
- 提供账号设置、数据管理、设置入口
- 当前“发现”页仍是占位页面

关键实现：

- [`MyFragment`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\MyFragment.java)
- [`fragment_my.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\fragment_my.xml)

### 6. 账号设置页

- 支持维护昵称、性别、手机号、微信
- 使用 `SharedPreferences` 保存资料

关键实现：

- [`AccountSettingsActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\AccountSettingsActivity.java)
- [`ProfileStore`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\ProfileStore.java)

### 7. 设置页

- 支持 Excel 导出
- 支持 Excel 导入
- 支持记账提醒、启动密码开关占位

关键实现：

- [`SettingsActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\SettingsActivity.java)
- [`DataTransferManager`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DataTransferManager.java)

## 数据架构

### Room 数据库

数据库定义在 [`AppDatabase`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\database\AppDatabase.java)，当前包含两张表：

- `expenses`
- `categories`

实体定义：

- [`Expense`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\model\Expense.java)
- [`Category`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\model\Category.java)

DAO：

- [`ExpenseDao`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\dao\ExpenseDao.java)
- [`CategoryDao`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\dao\CategoryDao.java)

数据库入口：

- [`DatabaseProvider`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\database\DatabaseProvider.java)

时间字段转换：

- [`Converters`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\database\Converters.java)

### Repository

[`ExpenseRepository`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\ExpenseRepository.java) 是当前业务聚合层，主要负责：

- 按月统计首页数据
- 按年 / 按月统计账单页数据
- 为图表页生成趋势与排名数据
- 为“我的”页计算记账统计信息

当前项目没有引入 ViewModel、LiveData 或 Flow，数据读取主要通过后台线程直接访问 Repository。

### 偏好数据

用户资料和简单开关保存在 [`ProfileStore`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\ProfileStore.java) 中，底层是 `SharedPreferences`。

## 导入导出格式

当前 Excel 导入导出使用 `.xls` 格式。

表头固定为：

- `日期`
- `分类`
- `类型`
- `金额`
- `备注`

约定：

- `类型` 只能是 `支出` 或 `收入`
- 导入逻辑当前为追加导入，不做去重
- 导入失败时会抛出异常并在 UI 显示错误信息

## 运行与构建

### 环境要求

- JDK 17 及以上
- Android SDK 已安装且 `local.properties` 中 `sdk.dir` 指向有效路径

### 常用命令

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat build
.\gradlew.bat assembleRelease
```

### 重要配置

- AndroidX 已启用：[`gradle.properties`](D:\test\agent\record-expenses\RecordExpenses\gradle.properties)
- JitPack 仓库已在 [`settings.gradle`](D:\test\agent\record-expenses\RecordExpenses\settings.gradle) 中配置，用于 MPAndroidChart

### APK 产物

- 调试包：[`app-debug.apk`](D:\test\agent\record-expenses\RecordExpenses\app\build\outputs\apk\debug\app-debug.apk)
- 已签名发布包：[`app-release.apk`](D:\test\agent\record-expenses\RecordExpenses\app\build\outputs\apk\release\app-release.apk)

### Release 签名

项目已经接入本地 `release` 签名配置：

- Gradle 配置：[`app/build.gradle`](D:\test\agent\record-expenses\RecordExpenses\app\build.gradle)
- 签名参数：[`keystore.properties`](D:\test\agent\record-expenses\RecordExpenses\keystore.properties)
- Keystore 文件：项目根目录 `recordexpenses-release.jks`

当前签名用于本地打包测试，已通过 `.gitignore` 排除：

- [`\.gitignore`](D:\test\agent\record-expenses\RecordExpenses\.gitignore)

注意：

- 如果后续要长期分发或持续升级安装包，应尽快替换为正式 keystore
- 应用后续升级必须使用同一套签名证书

## 当前架构特点

优点：

- 工程简单，页面入口清晰
- 本地离线闭环完整
- 适合快速迭代 UI 和记账功能

限制：

- 页面逻辑较多集中在 Activity / Controller 中
- 缺少统一状态管理和异步抽象
- 缺少测试代码
- 导入导出当前只支持 `.xls`
- `DiscoverFragment` 仍是占位实现

## 后续建议

- 引入 ViewModel，收敛页面状态和生命周期问题
- 为导入逻辑补充去重策略
- 将 Excel 导出升级为 `.xlsx`
- 完善分类管理与自定义分类能力
- 为“发现”页补充真实业务内容
- 为数据库和导入导出增加测试
