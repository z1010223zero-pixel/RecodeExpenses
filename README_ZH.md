<div align="center">

# RecordExpenses · 记账助手

**离线记账，用自己的云盘同步。**

[English](README.md) · **简体中文** · Android 7.0+ · [MIT](LICENSE) · [更新日志](CHANGELOG.md)

**[下载签名 APK · RC14 测试版](https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc14/RecordExpenses-v1.3.0-rc14-release.apk)** · [SHA-256](https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc14/SHA256SUMS.txt) · [全部版本](https://github.com/z1010223zero-pixel/RecodeExpenses/releases)

</div>

不用注册就能记账。午餐 25.80 元，减 3 元优惠，加 0.25 元打包费，直接在键盘输入 `25.8 − 3 + 0.25`，账本只记一笔 **23.05 元**。

<p align="center">
  <img src="docs/assets/app/03-cand-home-light.png" width="31%" alt="餐饮支出与月结余">
  <img src="docs/assets/app/04-cand-calc-expr.png" width="31%" alt="计算实付金额">
  <img src="docs/assets/app/09-cand-charts.png" width="31%" alt="月度支出趋势">
</p>

RC13 模拟器实拍，使用演示账本。

> **这是测试版。** 升级前先导出备份。遇到签名冲突请停止安装，不要卸载旧版。 [验收进度](doc/release-readiness.md)

> **公开预览（`v1.3.0-rc14`）** — 当前预发布版本 **`v1.3.0-rc14`**（`versionCode = 16`，54 套 / 318 项 JVM 单测全绿，`:app:lintDebug` 0 错误）新增历史常用备注一键点选，并将全应用遗留日期/时间/月份/年份弹窗统一升级为 Material 3 底部 Sheet。多版本真机覆盖升级与坚果云/WebDAV/S3 强 ETag 条件写实测仍待完成，仅供个人与早期用户试用，升级前请务必保留独立备份。详见[商用验收记录](doc/release-readiness.md)。

## 从一笔支出到账户余额

- **补记昨天的消费**：从日历选日期，或长按相似的明细，选择「照此记一笔」。中文票据识别在设备上运行。
- **复盘这个月**：在月报看支出高峰，点进图表查看分类明细。转账不计入收支。
- **对齐真实余额**：例如账本只记过两笔合计 35.05 元的支出，账户还剩 1,000 元。余额校准可反推期初 1,035.05 元，不必虚记一笔收入。

<p align="center">
  <img src="docs/assets/app/07-cand-calendar.png" width="31%" alt="按天查账与补记">
  <img src="docs/assets/app/06-cand-monthly-report.png" width="31%" alt="消费月报">
  <img src="docs/assets/app/10d-cand-asset-calibrated.png" width="31%" alt="校准账户余额">
</p>

[查看深色模式](docs/assets/app/11-cand-home-dark.png) · [反馈问题](https://github.com/z1010223zero-pixel/RecodeExpenses/issues/new/choose) · [参与讨论](https://github.com/z1010223zero-pixel/RecodeExpenses/discussions) · [参与开发](CONTRIBUTING.md)

## 数据放在哪里？

日常记账保存在本机。可导出 CSV，或用口令创建加密的 `.rebk` 完整备份。多设备同步可选自己的 WebDAV 或 S3 兼容存储；Google Drive 每日快照是独立的可选备份。同步不能替代备份。云服务和可选 AI 功能涉及联网，使用前请查看下方数据边界。

<details>
<summary><strong>安装、旧版升级、同步与隐私限制</strong></summary>

### 方案 A — 直接安装预构建发布包

1. 下载上方签名 APK 和同版本的 SHA256SUMS.txt。普通用户无需下载 Debug APK 或 AAB。
2. 建议先校验哈希与签名再安装：
   ```bash
   sha256sum -c SHA256SUMS.txt --ignore-missing
   apksigner verify --verbose --print-certs RecordExpenses-v1.3.0-rc14-release.apk
   ```
3. 支持 Android 7.0+（API 24–36）。调试包（`.debug` 后缀）可与正式包共存且数据隔离。

## 从旧版升级

1. **先在旧版各设备分别导出 ZIP 并妥善保管**。升级后会执行 Room `MIGRATION_8_9`，将旧浮点金额按十进制 `HALF_UP` 四舍五入转换为整数分（`amountCents`），并保留账单 ID 与票据关联。**切勿直接降级安装**。
2. **选定一台主设备**：核对账单后设置至少 12 位的备份口令（离线妥善保管，勿与备份文件同处存放），先导出一份加密 `.rebk` 备份，再开启并执行首次双向云同步（自动同步默认关闭）。
3. **其余设备从空账本开始**：配置相同口令、服务地址与路径，先执行「仅拉取」。曾独立导入过历史的设备不共享记录 UUID，直接合并可能产生重复记录，切勿为此清空唯一副本。
4. 修改口令不会重加密历史云端文件；更换口令请保留旧口令并启用新路径。明文 CSV 仅用于数据交换，不作为安全备份。

---

## 隐私说明、数据边界与已知限制

- **候选版本定位（`1.3.0-rc14`）**：当前定位为内部与早期试用版，尚不建议面向商业付费用户大规模发行，详细实测与待验证清单见 [商用验收记录](doc/release-readiness.md)。
- **ML Kit 与可选联网服务披露**：票据识别随包内置中文模型，图片与识别结果均在本机处理，但根据 [ML Kit 服务条款](https://developers.google.com/ml-kit/terms)，SDK 可能向 Google 发送使用与性能指标，因此**不能将本应用宣传为“全程绝对不联网”**。AI 解析、系统语音识别及 WebDAV/S3 同步仅在用户显式配置并触发时联网。设置页已提供存储位置说明、联网披露与系统「清除数据」入口。
- **备份范围、网络与换机边界**：本地 `.rebk`（`REBK0002`）支持最大 512 MiB 解压载荷（单文本上限 8 MiB、最多 4,096 个条目），包含账本账户期初余额（`assets-v1.json`）；云端 `.sync-v1` 支持最大 32 MiB 压缩 / 64 MiB 解压并同步期初余额与逐条冲突解决。仅在用户主动启用「Google Drive 每日加密备份」时，应用才会通过 Google Play Services Auth 申请 `drive.file` 权限并与 Google Drive API 通信；未启用时不发起任何 Google 网络请求。Android 12+ 系统直连换机（D2D）会迁移本地账本数据库与附件，但按 `data_extraction_rules.xml` 排除 `secure_prefs.xml`，新机需重新设置 PIN 与云同步凭据。备份**不包含**预算、提醒、回收站、空账本、自定义分类配置与偏好设置；本地 Room 数据库本身未做 SQLCipher 整库加密。
- **GA 前仍待补齐项**：Android 7/13/15/16 多版本真机与 `rc13 → rc14` 覆盖升级回归、复杂倾斜/反光实拍票据 OCR、低存储设备上近 512 MiB 图库恢复演练、真实 WebDAV/S3 强 ETag 条件写入（`If-Match` / `If-None-Match`）实测与 tombstone 回收策略（部分界面/CSV/统计接口仍保留 `Double` 过渡层）。

---

**数据完整性检查**：在设置中扫描账单和手帐，按日期、分类和编号定位失效引用。可以从对应云端记录恢复同名缺图，或重新选图、确认移除单个引用。替换和移除会在下次同步中传播。备份提示部分成功时请保留原数据，修复后重新备份。

**更换云端配置**：同一 S3 地址、桶和路径轮换密钥会保留现有基线。升级前已换密钥时，仅填写旧 Access Key ID（不是 Secret）。搬迁同步文件前，先在检查页记住原配置基线，保持设置页打开，切换并保存新配置，再检查并确认继承。只有两边数据完全独立时才选独立关联，否则会重复入账。

### 资产与升级

使用同包名、同签名的新版 APK 覆盖安装，保留应用数据。Room 9 → 10 新增 asset_openings 表，不重写历史账单。首次打开「我的」或导出完整备份时，应用从旧版私有文件 bee-data.json 中读取蜜蜂账本的期初余额。已有期初余额时跳过导入，原始文件保留。净资产按人民币分计算，未指定账户的收支及转入款归入默认账户。

换机或清除数据前，请先用新版导出加密完整备份并妥善保存口令。新版完整备份包含 assets-v1.json，恢复遇到同名账本期初余额冲突时会取消本次恢复。旧版备份和 CSV 不含期初余额；新版完整备份（`assets-v1.json`）及 WebDAV/S3 多设备云同步均已包含期初余额。Android 12+ 系统直连换机（D2D）会迁移本地账本数据库与附件，但会按 `data_extraction_rules.xml` 排除 `secure_prefs.xml`，新机上需重新设置 PIN 与云同步凭据。请勿降级或卸载后再安装。

### Google Drive 每日快照

在设置中先保存备份口令，再开启 Google Drive 每日加密备份。正式签名和包名必须与 Google Cloud 的 Android OAuth 客户端匹配，需 Google Play 服务与 Drive API。授权范围仅为 drive.file。应用会在「我的云端硬盘」创建「记账助手 · 每日加密备份」私有目录。仅在用户主动启用该功能时，应用才会通过 Google Play Services Auth 申请 `drive.file` 授权并与 Google Drive API 通信；未启用时不发起任何 Google 网络请求。

WorkManager 每 6 小时检查一次本地日期，首次运行即备份，每个自然日生成一份。系统休眠、后台限制可能推迟执行。手动「立即新增备份」另存新版本。导出后先解密校验，上传采用新建文件，逐份核对所有权、共享状态、目录和 SHA-256 后才移除本机队列副本。失败保留密文，后续任务补传。暂停不会清空队列或删除历史。请关注上次成功时间和云盘空间，不要共享或删除目标目录。

恢复前先保存现状。下载所需日期的 .rebk，使用当时的口令在空白环境验证。现有「合并恢复」会与本机数据合并，不能把已有账本直接回滚到某天。请分开保存历次口令。

</details>

<details>
<summary><strong>开发者文档：构建、架构、测试与路线图</strong></summary>

[打包与签名](RELEASE.md) · [工程指南](AGENT_GUIDE.md) · [安全反馈](SECURITY.md)

### 方案 B — 从源码构建与测试

环境要求：**JDK 17+**、**Android SDK Platform `36.1`**（配置 `ANDROID_HOME` 或在 `local.properties` 填写 `sdk.dir=...`）。

```bash
git clone https://github.com/z1010223zero-pixel/RecodeExpenses.git
cd RecodeExpenses

# 执行 Lint 检查与全量 54 套 JVM 单元测试（318 项用例）
./gradlew --no-daemon :app:lintDebug :app:testDebugUnitTest

# 构建 Debug APK、Release APK 与 Release AAB
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:bundleRelease

# 运行 Android 仪器化测试（需连接真机或模拟器）
./gradlew --no-daemon :app:connectedDebugAndroidTest
```

### 方案 C — 配置 Release 签名

在项目根目录放置已加入 `.gitignore` 的 `keystore.properties` 与 `.jks` 证书，或通过环境变量 `ANDROID_KEYSTORE_PATH` / `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD` 传入。详细流程与 GitHub Secrets 自动化发布配置见 **[`RELEASE.md`](RELEASE.md)**。

---

## 系统架构

<div align="center">

![RecordExpenses v1.3.0-rc14 系统架构图 —— Jetpack Compose M3 界面层、ViewModel 与纯领域策略、Room v10 与 Keystore 安全存储、本机 OCR / Tink / BYOC 同步](docs/assets/architecture-overview.png)

*单模块分层架构（`Java 17 + Kotlin 2.2.21`）：`Activity/Fragment` 生命周期宿主、Compose M3 界面、`ViewModel (launchIo)` + 纯函数可单测 `domain/*Policy`、Room v10 整数分数据库及 `CredentialStore` Keystore AES-GCM 凭据加密。*

</div>

```mermaid
flowchart LR
    UI["Jetpack Compose M3 界面\n(明细 · 图表 · 发现手帐 · 我的 · 记一笔 · 4×1 小组件)"] --> VM["ViewModel 与用例层\n(launchIo · RecordTransactionUseCase)"]
    VM --> DOM["纯函数领域策略\n(MoneyMath · BudgetPolicy · ReceiptOcrPolicy · PinLockPolicy · CloudSyncPolicy)"]
    VM --> REPO["仓库与备份同步引擎\n(Expense · Journal · Reminder · DataTransferManager · BackupArchiveManager)"]

    REPO --> DB[("Room v10 SQLite\namountCents · asset_openings · sync_checkpoint")]
    REPO --> KS["Android Keystore AES-GCM\n(CredentialStore · secure_prefs)"]

    REPO -.->|本机模型| OCR["ML Kit 中文票据识别\n(ReceiptRecognizer)"]
    REPO -.->|本地 .rebk| TINK["Tink AesGcmHkdfStreaming\n(REBK0002 · 512 MiB 上限)"]
    REPO -.->|可选 BYOC .sync-v1| CLOUD["WebDAV / S3 (SigV4)\n(CloudSyncManager · Worker)"]
```

---

## 核心特性

| 模块 | 能力说明 |
| :--- | :--- |
| **快速记账与定点数精度** | 支持支出、收入与账本间转账（`type = 2`，严格排除在收支汇总外）；自定义圆角数字键盘、历史日期时间自由补录、`＋ 再记一笔` 连续录入、保存后顶部 `撤销` Snackbar；支持**支付账户（`💳 微信 / 支付宝 / 银行卡 / 现金`）**、最近分类前置、基于历史备注自动推荐分类、`#标签`（逗号分隔）、最多 9 张票据附件；Room 以 `amountCents` 整数分保存并在 SQL 层累加，避免浮点尾差。 |
| **智能记账（OCR / 语音 / AI / 通知）** | **本机中文票据识别**：随包集成 ML Kit 中文文字识别（`ReceiptRecognizer` + `ReceiptDialog`），自动进行 EXIF 校正与 4MP 降采样，提取商户、支付账户、推荐分类与实付金额，经人工核对后填入草稿（不直接保存）。同时支持 **🎤 语音记账**（中文口语数字至亿）、**🤖 OpenAI 兼容 AI 文本解析** 与实验性 **🔔 支付通知监听**（60 秒去重）。 |
| **明细、月度预算与回收站** | 一键切换单账本或「全部账本汇总视图（`ALL_LEDGERS_ID = -1L`）」、账本重名校验与重命名/安全迁移删除、边缘二次滑动切月、金额隐藏开关；**按账本独立月度预算**（`BudgetPolicy` 计算剩余预算、剩余日均可用额度及 `<80%` / `≥80%` / `≥100%` 三级变色预警）；支持按分类/备注/支付账户/`#标签` 实时搜索；单击快改金额、长按详情/完整编辑/删除；**7 天 JSON 快照回收站**（保真恢复转账、标签、账户与票据）及月/年账单汇总。 |
| **图表分析与异常消费提醒** | 支持**历史周 / 月 / 年自由前后切换**（`◀ 上一期 · 当前周期 · 下一期 ▶`）、MPAndroidChart 环形饼图 + 可视化分类占比榜、渐变趋势折线图、上期环比涨跌、**高消费日 Top 5** 以及单日分类超近 30 天日均 **1.8 倍异常消费提醒**（`AnomalyPolicy`）。 |
| **发现页手帐与心情日历** | 全部 / 灵感（聊天流 + 日期分隔） / 日记（按日聚合）三视图；5 种心情标签（`😊 开心` / `😌 平静` / `🤩 兴奋` / `😴 疲惫` / `😟 焦虑`）、图文内联发送；**可展开 7 列月历/周历网格**（展示每日心情 Emoji 与 `📷` 标记）；点按卡片查看当日收支摘要、编辑内容/心情或删除，支持全屏图片重试与转义搜索。 |
| **加密备份与 CSV 筛选转移** | **按时间与账本范围筛选导出 7 列 CSV**（`ExportCsvScopeDialog`）；**智能 CSV 导入**兼容 5/6/7 列 UTF-8 与 GBK（含多行引号字段）、SHA-256 文件指纹防重提示、导入前预览、单事务入库、批量重试与**单行内联修正重试**。**本地 `.rebk` 加密备份（`REBK0002`）**采用 PBKDF2-HMAC-SHA256（600,000 次）+ Tink `AesGcmHkdfStreaming`（解压上限 512 MiB，兼容恢复 `REBK0001` 与旧 ZIP）。 |
| **BYOC 多设备云端同步** | 零第三方 SDK 支持 **坚果云 / 自定义 WebDAV**（`MKCOL`/`PUT`/`GET`）与 **S3 兼容存储**（AWS SigV4，支持 Path-Style 与可选 **Virtual-Hosted-Style**）。`.sync-v1` 协议基于持久 UUID、`SyncMerge` 三路合并与删除标记传播增删改；双端并发修改时停止自动合并并交由人工抉择。凭据经 Android Keystore AES-GCM 绑定 `endpoint` AAD 加密存储在 `secure_prefs`。 |
| **安全锁、提醒与桌面小组件** | PBKDF2-HMAC-SHA256 加盐 PIN 启动锁（内置 Android 7.0/7.1 `Pbkdf2Sha256` 兼容降级、旧格式自动升级、指数退避与单飞防双击竞态）、`ProcessLifecycleOwner` + `ACTION_SCREEN_ON` 锁屏闸门、外部系统选择器免锁、`FLAG_SECURE` 防截屏；每日记账提醒 + 周期提醒（按月/按天错期补发）；**4×1 桌面快捷小组件**（`QuickRecordWidgetProvider`）展示今日/本月支出与预算进度。 |

---

## 自动化测试与质量门禁

- **纯 JVM 单元测试（`:app:testDebugUnitTest` — 54 套 / 318 项全绿）**：覆盖 `domain/*Policy` 纯函数策略（含 `NoteSuggestionPolicy`、`DatePickerPolicy`）、`Pbkdf2Sha256` RFC 8018 兼容派生、`MoneyMath` 定点运算、`AmountExpression`、`AccountChoices`、`RepeatEntry`、`AssetOverview`（含目标余额校准）、`SpendingReport`、`LedgerMonth`、`EntrySelection`、`StatsRepository` 分桶笔数/多期对比与下钻排序、`BudgetPolicy`、`AppUpdatePolicy`、`PaymentNotificationPolicy` 去重缓存、`CsvExpenseParser` / `CsvRetryEngine` / `DataTransferManager` 导入导出与重试、`Migration5To6Test`–`Migration9To10Test` Schema 一致性与迁移回填、`ArchiveIO` / `BackupCipher` / `StreamingBackupTest` / `BackupSyncResilienceTest` 与 Google Drive 持久化状态机及账本重命名同步测试，以及 `LedgerAndDayRangeTest`。
- **Android 仪器化测试（`:app:connectedDebugAndroidTest` — 4 套）**：`DatabaseMigrationTest`（`1→10` 全链迁移）、`CommercialReadinessTest`、`ReceiptRecognitionTest` 与 `SyncIntegrationTest`。
- **GitHub Actions CI/CD**：
  - [`android-ci.yml`](.github/workflows/android-ci.yml)：在 `push`（`main`、`ai-team/**`）与 `pull_request` 自动执行 `:app:testDebugUnitTest :app:assembleDebug` 并归档报告与 APK。
  - [`android-migration-test.yml`](.github/workflows/android-migration-test.yml)：在 PR 上运行单测、`:app:lintDebug`、`:app:assembleRelease` 与模拟器仪器化迁移测试。
  - [`release.yml`](.github/workflows/release.yml)：支持 `v*` 标签触发与 GitHub Secrets 签名构建发布。

<details>
<summary><strong>目录结构总览</strong></summary>

```text
.
├── README.md                                  # 英文主页
├── README_ZH.md                               # 简体中文完整文档（本文件）
├── RELEASE.md                                 # APK / AAB 打包、签名与发布手册
├── CHANGELOG.md                               # 中英双语版本更新日志
├── SECURITY.md                                # 安全模型与漏洞反馈策略
├── CONTRIBUTING.md                            # 贡献与测试指南
├── CODE_OF_CONDUCT.md                         # 社区行为准则
├── AGENT_GUIDE.md                             # 开发者与 Agent 架构基线指引
├── REVIEW_FIXES.md                            # 代码审查修复与 UI 升级台账
├── doc/                                       # PRD、阶段进展与商用验收清单
├── docs/assets/                               # 社交预览图、功能展示图与系统架构图
├── .github/                                   # CI、迁移模拟器检查、Release 发布流、Dependabot 与模板
└── app/
    ├── build.gradle                           # AGP 8.13.2、Compose M3、Tink、ML Kit、R8 与签名配置
    ├── proguard-rules.pro                     # R8 混淆保护规则
    ├── schemas/                               # Room 导出 Schema JSON（v6–v10）
    └── src/
        ├── main/java/com/example/recordexpenses/
        │   ├── RecordExpensesApp.kt           # 应用入口与 ProcessLifecycleOwner 锁屏闸门
        │   ├── AppContainer.kt                # 依赖装配容器
        │   ├── domain/                        # 纯函数领域策略（MoneyMath/预算/OCR/同步/PIN/语音/AI）
        │   ├── data/                          # RoomTransactionStore
        │   ├── database/                      # AppDatabase (v10) 与 DatabaseProvider (1→10 迁移)
        │   ├── dao/ & model/                  # Room DAO 与实体模型
        │   ├── sync/                          # CloudStorageClient (WebDAV/S3)、CloudSyncManager、SyncMerge、Worker
        │   ├── notify/                        # 每日/周期提醒 Worker 与支付通知监听服务
        │   ├── widget/                        # 4×1 桌面快捷记账小组件
        │   └── ui/                            # 100% Jetpack Compose M3 界面与 ViewModel
        ├── test/                              # 54 套 JVM 单元测试（318 项用例）
        └── androidTest/                       # 4 套 Android 仪器化测试
```

</details>

---

## 路线图

- [x] **v1.0.0 – v1.1.0**：PRD V1/V1.5/V2 功能闭环、`ViewModel + launchIo` 异步收口、全量 Jetpack Compose M3 迁移、加盐 PBKDF2 PIN 锁与 `FLAG_SECURE`
- [x] **v1.2.0**：按账本独立月预算、全账本汇总视图、图表历史周期切换与环形饼图、7 列心情日历、7 列范围筛选 CSV 导出、4×1 桌面小组件、R8 加固 + Android 15/16 Edge-to-Edge 与基础 WebDAV/S3 同步
- [x] **v1.3.0-rc1 – rc14**：Android Keystore AES-GCM `CredentialStore`、Room v10 `amountCents` + `asset_openings` + `sync_checkpoint`、首页账单日历与消费月报、跨月搜索、照此记一笔、历史常用备注一键点选、统一 Material 3 `MonthPickerSheet` / `YearPickerSheet` / `DateTimePickerSheet`（清零遗留系统弹窗）、年/月账单与图表趋势笔数/多期对比/下钻排序、极窄屏头部与算式/对比轴标签精细化、资产余额一键校准与单行期初副标题及账户流水、可搜索新增账户、加减计算器键盘与草稿保持、支付通知去重/CSV 三轮账本解析/云同步账本重命名、draft-first 发布与同数据前后对比模拟器验收、fail-closed 应用内 GitHub Releases 在线更新、本机 ML Kit 中文票据识别、Tink `REBK0002` 流式加密（512 MiB）、Android 7 PBKDF2 降级与并发锁、CI 与开源仓库规范化
- [ ] **v1.3.0 GA**：Android 7–16 多版本真机覆盖升级回归、复杂实拍票据 OCR 与低存储 512 MiB 恢复演练、真实 WebDAV/S3 强 ETag 条件写实测、逐笔冲突选择与 tombstone 回收、以及正式隐私政策发布

</details>

## 支持项目

如果 **RecordExpenses** 帮到了你的日常记账管理，或为你的 Jetpack Compose + Room + Tink 工程实践提供了参考，欢迎点击右上角 **Star ⭐** 支持一下！

欢迎通过 [Issues](https://github.com/z1010223zero-pixel/RecodeExpenses/issues)、[Discussions](https://github.com/z1010223zero-pixel/RecodeExpenses/discussions) 或 [Pull Request](CONTRIBUTING.md) 交流改进建议。

## License

MIT — 详见 [LICENSE](LICENSE)。
