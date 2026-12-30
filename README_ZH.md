<div align="center">

![RecordExpenses](docs/assets/social-preview.png)

# RecordExpenses (`v1.3.0-rc13`)

**注重隐私的 Android 个人记账与轻手帐应用 —— Jetpack Compose Material 3、Room v10 整数分账本、本机 ML Kit 中文票据识别、Tink 流式加密备份与 BYOC WebDAV / S3 多端同步**

[![Android CI](https://github.com/z1010223zero-pixel/RecodeExpenses/actions/workflows/android-ci.yml/badge.svg)](https://github.com/z1010223zero-pixel/RecodeExpenses/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/z1010223zero-pixel/RecodeExpenses?include_prereleases&color=blueviolet)](https://github.com/z1010223zero-pixel/RecodeExpenses/releases)
[![Stars](https://img.shields.io/github/stars/z1010223zero-pixel/RecodeExpenses?style=flat&color=gold)](https://github.com/z1010223zero-pixel/RecodeExpenses/stargazers)
[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?logo=android&logoColor=white)](app/build.gradle)
[![Kotlin 2.2 · Compose M3](https://img.shields.io/badge/Kotlin-2.2%20%C2%B7%20Compose%20M3-7F52FF?logo=kotlin&logoColor=white)](app/build.gradle)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

[English](README.md) · **简体中文** · [打包与签名](RELEASE.md) · [更新日志](CHANGELOG.md) · [商用验收记录](doc/release-readiness.md) · [开发者指南](AGENT_GUIDE.md)

</div>

---

> **5–8 秒完成一笔日常收支记录，睡前随手记下心情与照片手帐 —— 无需强制注册云账号，数据完全由你掌控。**
> 当前版本 **`1.3.0-rc13`**（`versionCode = 15`，Room Schema **v10**）为公开测试候选版（Pre-release），仅供内部与早期试用，详情与上线前检查清单见 [商用验收记录](doc/release-readiness.md)。

**RC6 数据完整性检查**：在设置中扫描账单和手帐，按日期、分类和编号定位失效引用。可以从对应云端记录恢复同名缺图，或重新选图、确认移除单个引用。替换和移除会在下次同步中传播。备份提示部分成功时请保留原数据，修复后重新备份。

**更换云端配置**：同一 S3 地址、桶和路径轮换密钥会保留现有基线。升级前已换密钥时，仅填写旧 Access Key ID（不是 Secret）。搬迁同步文件前，先在检查页记住原配置基线，保持设置页打开，切换并保存新配置，再检查并确认继承。只有两边数据完全独立时才选独立关联，否则会重复入账。

## 为什么做 RecordExpenses？

市面上的记账软件要么强制绑定自有云账号、内嵌广告与订阅墙，要么功能臃肿导致随手记一笔的成本极高。`RecordExpenses` 用单个原生 Android 工程解决「高频轻记账 + 手帐沉淀 + 自主备份同步」三个痛点：

- **本地优先、数据主权归你**：账本与手帐默认存储在本地 Room SQLite（`amountCents` 整数分持久化），支持 7 列无损 CSV 交换、Tink `REBK0002` 本地流式加密归档，以及接入**你自己的**坚果云 / WebDAV / S3 兼容存储实现跨设备双向同步（`.sync-v1`）。
- **高频闭环体验**：自定义圆角金额键盘、最近分类前置、保存即时撤销、账本间转账、7 天回收站、按账本独立月度预算，以及集心情、照片与日历网格于一体的发现页轻手帐。

---

## 功能展示

<div align="center">

![RecordExpenses v1.3.0-rc13 功能展示 —— 明细与月度预算、快速记账与中文票据 OCR、图表分析/心情日历与加密云同步](docs/assets/feature-showcase.png)

*Jetpack Compose Material 3 核心界面展示：月度收支结余与三级预算预警、多模态快速录入（自定义键盘 / 本机中文票据识别 / 语音 / AI）、图表趋势与轻手帐日历及多端加密同步。*

</div>

---

## 系统架构

<div align="center">

![RecordExpenses v1.3.0-rc13 系统架构图 —— Jetpack Compose M3 界面层、ViewModel 与纯领域策略、Room v10 与 Keystore 安全存储、本机 OCR / Tink / BYOC 同步](docs/assets/architecture-overview.png)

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

## 快速开始

### 方案 A — 直接安装预构建发布包

1. 在 [GitHub Releases](https://github.com/z1010223zero-pixel/RecodeExpenses/releases) 查看已发布的版本，下载同一版本的签名 APK 和校验文件。下方以 RC6 文件名为例；若尚未发布，请按方案 B 构建。
2. 建议先校验哈希与签名再安装：
   ```bash
   sha256sum -c SHA256SUMS.txt --ignore-missing
   apksigner verify --verbose --print-certs RecordExpenses-v1.3.0-rc13-release.apk
   ```
3. 支持 Android 7.0+（API 24–36）。调试包（`.debug` 后缀）可与正式包共存且数据隔离。

### 方案 B — 从源码构建与测试

环境要求：**JDK 17+**、**Android SDK Platform `36.1`**（配置 `ANDROID_HOME` 或在 `local.properties` 填写 `sdk.dir=...`）。

```bash
git clone https://github.com/z1010223zero-pixel/RecodeExpenses.git
cd RecodeExpenses

# 执行 Lint 检查与全量 52 套 JVM 单元测试（297 项用例）
./gradlew --no-daemon :app:lintDebug :app:testDebugUnitTest

# 构建 Debug APK、Release APK 与 Release AAB
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:bundleRelease

# 运行 Android 仪器化测试（需连接真机或模拟器）
./gradlew --no-daemon :app:connectedDebugAndroidTest
```

### 方案 C — 配置 Release 签名

在项目根目录放置已加入 `.gitignore` 的 `keystore.properties` 与 `.jks` 证书，或通过环境变量 `ANDROID_KEYSTORE_PATH` / `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD` 传入。详细流程与 GitHub Secrets 自动化发布配置见 **[`RELEASE.md`](RELEASE.md)**。

---

## 从旧版升级

1. **先在旧版各设备分别导出 ZIP 并妥善保管**。升级后会执行 Room `MIGRATION_8_9`，将旧浮点金额按十进制 `HALF_UP` 四舍五入转换为整数分（`amountCents`），并保留账单 ID 与票据关联。**切勿直接降级安装**。
2. **选定一台主设备**：核对账单后设置至少 12 位的备份口令（离线妥善保管，勿与备份文件同处存放），先导出一份加密 `.rebk` 备份，再开启并执行首次双向云同步（自动同步默认关闭）。
3. **其余设备从空账本开始**：配置相同口令、服务地址与路径，先执行「仅拉取」。曾独立导入过历史的设备不共享记录 UUID，直接合并可能产生重复记录，切勿为此清空唯一副本。
4. 修改口令不会重加密历史云端文件；更换口令请保留旧口令并启用新路径。明文 CSV 仅用于数据交换，不作为安全备份。

---

## 隐私说明、数据边界与已知限制

- **候选版本定位（`1.3.0-rc13`）**：当前定位为内部与早期试用版，尚不建议面向商业付费用户大规模发行，详细实测与待验证清单见 [商用验收记录](doc/release-readiness.md)。
- **ML Kit 与可选联网服务披露**：票据识别随包内置中文模型，图片与识别结果均在本机处理，但根据 [ML Kit 服务条款](https://developers.google.com/ml-kit/terms)，SDK 可能向 Google 发送使用与性能指标，因此**不能将本应用宣传为“全程绝对不联网”**。AI 解析、系统语音识别及 WebDAV/S3 同步仅在用户显式配置并触发时联网。设置页已提供存储位置说明、联网披露与系统「清除数据」入口。
- **备份范围、网络与换机边界**：本地 `.rebk`（`REBK0002`）支持最大 512 MiB 解压载荷（单文本上限 8 MiB、最多 4,096 个条目），包含账本账户期初余额（`assets-v1.json`）；云端 `.sync-v1` 支持最大 32 MiB 压缩 / 64 MiB 解压并同步期初余额与逐条冲突解决。仅在用户主动启用「Google Drive 每日加密备份」时，应用才会通过 Google Play Services Auth 申请 `drive.file` 权限并与 Google Drive API 通信；未启用时不发起任何 Google 网络请求。Android 12+ 系统直连换机（D2D）会迁移本地账本数据库与附件，但按 `data_extraction_rules.xml` 排除 `secure_prefs.xml`，新机需重新设置 PIN 与云同步凭据。备份**不包含**预算、提醒、回收站、空账本、自定义分类配置与偏好设置；本地 Room 数据库本身未做 SQLCipher 整库加密。
- **GA 前仍待补齐项**：Android 7/13/15/16 多版本真机与 `rc11 → rc13` 覆盖升级回归、复杂倾斜/反光实拍票据 OCR、低存储设备上近 512 MiB 图库恢复演练、真实 WebDAV/S3 强 ETag 条件写入（`If-Match` / `If-None-Match`）实测与 tombstone 回收策略（部分界面/CSV/统计接口仍保留 `Double` 过渡层）。

---

## 自动化测试与质量门禁

- **纯 JVM 单元测试（`:app:testDebugUnitTest` — 52 套 / 310 项全绿）**：覆盖 `domain/*Policy` 纯函数策略、`Pbkdf2Sha256` RFC 8018 兼容派生、`MoneyMath` 定点运算、`AmountExpression`、`AccountChoices`、`RepeatEntry`、`AssetOverview`（含目标余额校准）、`SpendingReport`、`LedgerMonth`、`EntrySelection`、`StatsRepository` 分桶笔数/多期对比与下钻排序、`BudgetPolicy`、`AppUpdatePolicy`、`PaymentNotificationPolicy` 去重缓存、`CsvExpenseParser` / `CsvRetryEngine` / `DataTransferManager` 导入导出与重试、`Migration5To6Test`–`Migration9To10Test` Schema 一致性与迁移回填、`ArchiveIO` / `BackupCipher` / `StreamingBackupTest` / `BackupSyncResilienceTest` 与 Google Drive 持久化状态机及账本重命名同步测试，以及 `LedgerAndDayRangeTest`。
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
        ├── test/                              # 52 套 JVM 单元测试（297 项用例）
        └── androidTest/                       # 4 套 Android 仪器化测试
```

</details>

---

## 路线图

- [x] **v1.0.0 – v1.1.0**：PRD V1/V1.5/V2 功能闭环、`ViewModel + launchIo` 异步收口、全量 Jetpack Compose M3 迁移、加盐 PBKDF2 PIN 锁与 `FLAG_SECURE`
- [x] **v1.2.0**：按账本独立月预算、全账本汇总视图、图表历史周期切换与环形饼图、7 列心情日历、7 列范围筛选 CSV 导出、4×1 桌面小组件、R8 加固 + Android 15/16 Edge-to-Edge 与基础 WebDAV/S3 同步
- [x] **v1.3.0-rc1 – rc13**：Android Keystore AES-GCM `CredentialStore`、Room v10 `amountCents` + `asset_openings` + `sync_checkpoint`、首页账单日历与消费月报、跨月搜索、照此记一笔、年/月账单与图表趋势笔数/多期对比/下钻排序、极窄屏头部与算式/对比轴标签精细化、资产余额一键校准与单行期初副标题及账户流水、可搜索新增账户、加减计算器键盘与草稿保持、支付通知去重/CSV 三轮账本解析/云同步账本重命名、draft-first 发布与同数据前后对比模拟器验收、fail-closed 应用内 GitHub Releases 在线更新、本机 ML Kit 中文票据识别、Tink `REBK0002` 流式加密（512 MiB）、Android 7 PBKDF2 降级与并发锁、CI 与开源仓库规范化
- [ ] **v1.3.0 GA**：Android 7–16 多版本真机覆盖升级回归、复杂实拍票据 OCR 与低存储 512 MiB 恢复演练、真实 WebDAV/S3 强 ETag 条件写实测、逐笔冲突选择与 tombstone 回收、以及正式隐私政策发布

## 支持项目

如果 **RecordExpenses** 帮到了你的日常记账管理，或为你的 Jetpack Compose + Room + Tink 工程实践提供了参考，欢迎点击右上角 **Star ⭐** 支持一下！

欢迎通过 [Issues](https://github.com/z1010223zero-pixel/RecodeExpenses/issues)、[Discussions](https://github.com/z1010223zero-pixel/RecodeExpenses/discussions) 或 [Pull Request](CONTRIBUTING.md) 交流改进建议。

## License

MIT — 详见 [LICENSE](LICENSE)。
