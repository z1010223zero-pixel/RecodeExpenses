# Agent Guide

这份文档面向后续进入该仓库的 agent，目标是帮助快速建立上下文，减少重复探查。

## 一句话概览

这是一个单模块的 Android 原生记账应用，主数据源是 Room 本地数据库，页面组织采用 `Activity/Fragment + Controller + Repository`，最近新增了“我的”页、账号设置、设置页，以及 Excel 导入导出。

## 目录导航

### 代码主目录

- `app/src/main/java/com/example/recordexpenses`
- `app/src/main/res`

### 打包与签名相关文件

- [`app/build.gradle`](D:\test\agent\record-expenses\RecordExpenses\app\build.gradle)
- [`keystore.properties`](D:\test\agent\record-expenses\RecordExpenses\keystore.properties)
- [`\.gitignore`](D:\test\agent\record-expenses\RecordExpenses\.gitignore)

### 数据层

- `database/`
- `dao/`
- `model/`
- `ExpenseRepository.java`

### UI 层

- Activity：顶层入口与独立页面
- Fragment：底部导航容器中的页面
- Controller：详情页和图表页的 UI 逻辑封装
- adapter/：列表与网格适配器

## 模块清单

### 1. 底部导航容器

文件：

- [`NavigationActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\NavigationActivity.java)
- [`activity_main_with_nav.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\activity_main_with_nav.xml)

职责：

- 承载底部四个 tab 与中间的记账按钮
- 默认进入 `DetailsFragment`
- 在 `明细 / 图表 / 发现 / 我的` 之间切换
- 点击中间 `记账` 按钮直接打开 `RecordActivity`

### 2. 明细模块

文件：

- [`DetailsFragment`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DetailsFragment.java)
- [`DetailsScreenController`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DetailsScreenController.java)
- [`activity_main.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\activity_main.xml)
- [`ExpenseAdapter`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\adapter\ExpenseAdapter.java)

功能：

- 展示选中月份收入、支出汇总
- 展示该月份账单列表
- 支持点击左上角年月选择月份
- 支持跳转账单页、图表页、记账页

关键依赖：

- `ExpenseRepository.getMonthOverview`
- `DatePickerDialogs.showMonthPicker`

### 3. 记账模块

文件：

- [`RecordActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\RecordActivity.java)
- [`activity_record.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\activity_record.xml)
- [`CategoryAdapter`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\adapter\CategoryAdapter.java)
- [`CategoryCatalog`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\CategoryCatalog.java)

功能：

- 支持收入 / 支出切换
- 先选类目，再输入金额
- 使用自定义底部数字键盘
- 支持备注
- 保存时写入 `expenses` 表

注意点：

- 金额输入逻辑是手工字符串拼接
- 面板显示时会给 `GridView` 增加底部 padding，避免被遮挡
- 保存逻辑直接开后台线程写 Room

### 4. 账单模块

文件：

- [`BillActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\BillActivity.java)
- [`activity_bill.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\activity_bill.xml)
- [`MonthDataAdapter`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\adapter\MonthDataAdapter.java)

功能：

- 支持 `月账单 / 年账单`
- 支持年份切换
- 当前年只展示到当前月份
- 展示收入、支出、结余汇总

关键依赖：

- `ExpenseRepository.getMonthBillRows`
- `ExpenseRepository.getYearBillRows`
- `ExpenseRepository.getYearSummary`

### 5. 图表模块

文件：

- [`ChartsFragment`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\ChartsFragment.java)
- [`ChartsScreenController`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\ChartsScreenController.java)
- [`activity_chart.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\activity_chart.xml)
- [`RankingAdapter`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\adapter\RankingAdapter.java)

功能：

- 收入 / 支出趋势查看
- 周 / 月 / 年周期切换
- 使用 MPAndroidChart 绘制折线图
- 分类排行展示

注意点：

- 趋势和排行榜数据都由 `ExpenseRepository.getChartData` 聚合

### 6. 我的模块

文件：

- [`MyFragment`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\MyFragment.java)
- [`fragment_my.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\fragment_my.xml)

功能：

- 展示用户昵称、账号 ID
- 展示统计数据：笔数、记账天数、累计金额
- 提供账号设置、数据管理、设置入口

注意点：

- 统计数据来自 `ExpenseRepository.getUserStats`
- 用户资料来自 `ProfileStore`

### 7. 账号设置模块

文件：

- [`AccountSettingsActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\AccountSettingsActivity.java)
- [`activity_account_settings.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\activity_account_settings.xml)
- [`ProfileStore`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\ProfileStore.java)

功能：

- 编辑昵称、性别、手机号、微信
- 展示账号 ID
- 资料保存在 `SharedPreferences`

### 8. 设置与导入导出模块

文件：

- [`SettingsActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\SettingsActivity.java)
- [`activity_settings.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\activity_settings.xml)
- [`DataTransferManager`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DataTransferManager.java)

功能：

- 导出本地账单为 Excel `.xls`
- 从 Excel `.xls` 导入账单
- 偏好开关占位：记账提醒、启动密码

注意点：

- 使用 `ActivityResultContracts.CreateDocument` / `OpenDocument`
- 导入是追加，不去重
- 依赖 `jxl`

### 9. 发现模块

文件：

- [`DiscoverFragment`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DiscoverFragment.java)
- [`fragment_discover.xml`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\res\layout\fragment_discover.xml)

状态：

- 当前仍是占位页面

## 数据模型

### Expense

文件：

- [`Expense`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\model\Expense.java)

字段：

- `id`
- `category`
- `amount`
- `type`
- `date`
- `note`

### Category

文件：

- [`Category`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\model\Category.java)

字段：

- `id`
- `name`
- `type`
- `iconResId`

## 数据访问链路

最常见的读写路径：

1. UI 事件触发
2. Controller / Activity 调用 `ExpenseRepository`
3. `ExpenseRepository` 调用 Room DAO
4. DAO 读写 SQLite
5. 结果回到 UI 线程刷新

特殊路径：

- 资料信息不走 Room，走 `ProfileStore`
- Excel 导入导出直接通过 `DataTransferManager` 操作 `ExpenseDao`

## 最近改动点

如果你要继续开发，优先关注以下文件，因为最近功能改动集中在这里：

- [`RecordActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\RecordActivity.java)
- [`DetailsScreenController`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DetailsScreenController.java)
- [`BillActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\BillActivity.java)
- [`MyFragment`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\MyFragment.java)
- [`AccountSettingsActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\AccountSettingsActivity.java)
- [`SettingsActivity`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\SettingsActivity.java)
- [`DataTransferManager`](D:\test\agent\record-expenses\RecordExpenses\app\src\main\java\com\example\recordexpenses\DataTransferManager.java)
- [`app/build.gradle`](D:\test\agent\record-expenses\RecordExpenses\app\build.gradle)
- [`keystore.properties`](D:\test\agent\record-expenses\RecordExpenses\keystore.properties)

## 打包信息

当前项目已经可以直接产出：

- 调试包：[`app-debug.apk`](D:\test\agent\record-expenses\RecordExpenses\app\build\outputs\apk\debug\app-debug.apk)
- 已签名发布包：[`app-release.apk`](D:\test\agent\record-expenses\RecordExpenses\app\build\outputs\apk\release\app-release.apk)

签名状态：

- `release` 构建已接入签名配置
- keystore 位于项目根目录 `recordexpenses-release.jks`
- `keystore.properties` 保存 `storeFile / storePassword / keyAlias / keyPassword`

维护注意：

- 不要把 keystore 和 `keystore.properties` 提交到远程仓库
- 如果用户要求正式分发，应建议替换当前临时 keystore
- 如果修改了签名路径，记得同步更新 `app/build.gradle`

## 常见维护点

### 如果要改记账流程

优先看：

- `RecordActivity`
- `activity_record.xml`
- `CategoryAdapter`

### 如果要改首页月份筛选

优先看：

- `DetailsScreenController`
- `DatePickerDialogs`
- `ExpenseRepository`

### 如果要改账单统计规则

优先看：

- `BillActivity`
- `ExpenseRepository`
- `MonthDataAdapter`

### 如果要改导入导出格式

优先看：

- `DataTransferManager`
- `SettingsActivity`

### 如果要改用户资料

优先看：

- `ProfileStore`
- `MyFragment`
- `AccountSettingsActivity`

## 当前风险和空白

- `DiscoverFragment` 没有真实业务
- 缺少测试
- 许多异步逻辑仍是裸线程
- 导入不做重复检测
- 分类目前主要由 `CategoryCatalog` 提供，数据库中的 `Category` 表使用较少

## 推荐工作方式

- 涉及业务统计时，优先在 `ExpenseRepository` 聚合，不要把 SQL 和 UI 拼在一起
- 涉及时间筛选时，先确认月份和年份边界，尤其不要展示未来月份
- 涉及导入导出时，先明确格式，再改 `DataTransferManager`
- 涉及资料和设置时，先确认是持久化到 Room 还是 `SharedPreferences`
