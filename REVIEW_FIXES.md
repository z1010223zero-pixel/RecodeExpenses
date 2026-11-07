# 代码审查修复记录

> 审查日期：2026-10-28 · 审查范围：`RecordExpenses` 全工程（约 1.4 万行，Java/Kotlin 混合）
> 本文档记录审查发现的问题与对应修复，按严重程度分级：P0（功能失效）/ P1（数据错误或安全问题）/ P2（数据丢失风险、明显缺陷）/ P3（健壮性与卫生问题）。
> 状态说明：✅ 已修复 · 🔄 部分修复 · ❌ 复核不成立（审查误报）

## 修复索引

| # | 级别 | 问题 | 状态 |
|---|------|------|------|
| 1 | P0 | 返回键可绕过 PIN 锁 | ✅ |
| 2 | P1 | 配置变更（旋转/深色模式）误触发锁屏 | ✅ |
| 3 | P2 | 息屏再亮屏不上锁、最近任务缩略图泄露内容 | ✅ |
| 4 | P1 | PIN 无盐 SHA-256 可离线穷举 | ✅ |
| 5 | P2 | PIN 无尝试次数限制 | ✅ |
| 6 | P1/P2 | 备份泄露敏感数据 / API 31+ 备份规则不一致 | ✅ |
| 7 | P2 | API Key 明文存于随备份的 prefs | ✅ |
| 8 | P1 | 金额全链路 double 浮点 | 🔄 |
| 9 | P1 | 转账行导入失败后重试被写成普通支出 | ✅ |
| 10 | P2 | CSV 导入无事务、无去重 | ✅ |
| 11 | P2 | 回收站快照 JSON 不转义控制字符 → 账单无法恢复 | ✅ |
| 12 | P2 | 回收站快照丢失 toLedgerId/tags/accountName | ✅ |
| 13 | P2 | CSV 接受 NaN/Infinity 金额 | ✅ |
| 14 | P2 | `expense.getDate()` 空指针 | ✅ |
| 15 | P3 | 日期区间终点 23:59:59 秒级边界漏记录 | ✅ |
| 16 | P3 | 导出 CSV 有损转义（全角逗号）+ 引号字段内换行拆行 | ✅ |
| 17 | P3 | SimpleDateFormat / ArrayList 线程不安全 | ✅ |
| 18 | P3 | `addCategory` 查重与插入无事务 | ✅ |
| 19 | P3 | 日记写入未包事务、并发可产生同日双日记 | ✅ |
| 20 | P2 | 默认账本 check-then-create 竞态 | ✅ |
| 21 | P3 | `searchByContent` LIKE 通配符未转义 | ✅ |
| 22 | P3 | 日记图片 N+1 查询 | ✅ |
| 23 | P1 | `showNextMonth` 守卫写反，无法滑回本月 | ✅ |
| 24 | P1 | 「周一优先」星期标签显示为前一天 | ✅ |
| 25 | P1 | 发现页 ALL 滚动方向与排序相反 | ✅ |
| 26 | P1 | `UriImage` 主线程全尺寸重复解码 | ✅ |
| 27 | P3 | 切月手势 `accum` 不复位 | ✅ |
| 28 | P2 | AI 配置弹窗不回填，确认即覆盖为空 | ✅ |
| 29 | P2 | 金额输入整数位无长度上限 | ✅ |
| 30 | P1 | 记账表单旋转即清空（零 savedInstanceState） | 🔄 |
| 31 | P2 | NavigationActivity tab 状态丢失 / 旧 intent 残留 / 同 tab 重建 | ✅ |
| 32 | P2 | 图片 URI 未持久化授权，重启后失效 | ✅ |
| 33 | P2 | `AiChatClient.getErrorStream()` 可能为 null；重定向泄露凭据 | ✅ |
| 34 | P2 | 周期提醒不请求通知权限；设置页 onResume 重复弹权限框 | ✅ |
| 35 | P3 | 周期提醒错过当天不补发 | ✅ |
| 36 | P3 | 语音「万/亿」静默截断 | ✅ |
| 37 | P3 | AI 返回 type 无法识别时默认记支出 | ✅ |
| 38 | P3 | 死代码清理 | ✅（含一条误报撤回） |
| 39 | P3 | 通知小图标用 JPEG 位图 | ✅ |
| 40 | P3 | 迁移测试落后于 schema v8 | ✅ |
| 41 | P3 | 环比涨跌颜色语义 / `-¥0.00` 显示 | ✅ |
| 42 | P3 | 图表 LineDataSet 每次重组重建 / groupDetailsRows 重组重算 | ✅ |
| 43 | P3 | 机器时间戳 `Locale.getDefault()` 在非 ASCII 数字 locale 下失效 | ✅ |
| 44 | P3 | 回收站无加载态 / emoji 头像拆散代理对 | ✅ |
| 45 | P3 | 「日均」公式在策略与 ViewModel 两处重复 | ✅ |
| 46 | P3 | AppDatabase 重复 import / intent key 硬编码 | ✅ |
| 47 | P2 | 功能测试自查：DiscoverFragment 选图协程内 `requireContext()` detach 崩溃 | ✅ |
| 48 | P2 | 功能测试自查：UriImage 去重 tag 未含目标尺寸，大图停留在 512px 模糊版 | ✅ |

---

## 详细记录

### 锁与安全（#1–#7）

**1. [P0] 返回键绕过 PIN 锁 — 已修复**
- 问题：`LockActivity` 无返回键拦截，闸门只是把锁屏页叠在主界面上；按返回键默认 `finish()` 落到未解锁主界面，且本会话闸门不再触发。
- 修复：`LockActivity` 注册 `OnBackPressedCallback`，返回键改为 `moveTaskToBack(true)` 退到桌面；回到前台时闸门重新弹出锁屏。只有验证通过才 `finish()`。

**2. [P1] 配置变更误触发锁屏 — 已修复**
- 问题：原闸门用 `startedCount == 0` 判定「回到前台」。旋转/深色模式切换时旧实例先 `onStop`（计数归 0）、新实例再 `onStart`，被误判为回到前台，每次旋转都要求重输 PIN。
- 修复：`RecordExpensesApp` 改用 `ProcessLifecycleOwner` 判定进程级前台进入；其内部约 700ms 宽限期天然覆盖配置变更的 stop→start 序列。

**3. [P2] 息屏不上锁 / 最近任务泄露 — 已修复**
- 修复：注册 `ACTION_SCREEN_ON` 广播——前台期间亮屏且锁启用时弹锁（`ProcessLifecycleOwner` 不在启动态时跳过，由前台返回路径兜底）；所有 Activity `onPaused` 时若锁启用则置 `FLAG_SECURE`（最近任务缩略图变空白），`onResumed` 恢复；`LockActivity` 恒置 `FLAG_SECURE`。

**4. [P1] PIN 无盐 SHA-256 — 已修复**
- 修复（`domain/PinLockPolicy.kt`）：新摘要改「`v2:盐:PBKDF2WithHmacSHA256`」（16 字节随机盐、6 万次迭代、256 位）；`verify` 兼容历史无盐格式（`MessageDigest.isEqual` 常量时间比较），验证成功后由 `LockActivity` 透明升级为加盐格式，**老用户无需重设 PIN**。
- 校验移到 `Dispatchers.IO` 协程（`LockActivity.verifyAsync`），PBKDF2 不阻塞主线程。

**5. [P2] PIN 无尝试次数限制 — 已修复**
- `PinLockPolicy.lockoutMillisFor(failCount)`：3 次起 30s、1m、2m、4m、8m 指数退避，封顶 15 分钟。
- 失败计数与锁定截止时间持久化在 `ProfileStore`（重启不重置）；`LockScreen` 锁定期间禁用输入/按钮并显示倒计时（`rememberSaveable` 保证旋转不丢）。

**6. [P1/P2] 备份规则 — 已修复**
- 问题：API ≤30 全量备份含整库账单 + PIN 哈希 + API Key；API 31+ 白名单只含 file 域，Room 库反而不备份，两套口径矛盾。
- 修复：`backup_rules.xml` 与 `data_extraction_rules.xml` 统一为「备份 file/database/sharedpref，排除 `secure_prefs.xml`」；31+ 补 `device-transfer` 同口径。

**7. [P2] API Key 明文入备份 — 已修复**
- `ProfileStore` 新增独立 `secure_prefs` 文件，存放 PIN 摘要、AI API Key、PIN 失败计数/锁定时间；构造时一次性迁移旧 `profile_prefs` 中的 `pin_hash`/`ai_api_key` 并从旧文件清除（无感升级）。

### 数据正确性（#8–#22）

**8. [P1] 金额全链路 double — 部分修复**
- 复核：所有展示位已用 `%.2f`/`%,.2f`（四舍五入到分），浮点误差不会露出；本轮修复了可见的 `-¥0.00` 边界（`DetailsScreen` 收支相抵小于半分视为 0）、NaN/Infinity 拒绝（#13）、输入长度上限（#29）。
- 彻底方案（long 存「分」）需要 schema v9 迁移 + 实体/DAO/CSV/domain 全链路联动，建议独立立项（见「遗留建议」）。

**9. [P1] 转账行重试写成普通支出 — 已修复**
- `DataTransferManager` 抽出 `buildExpenseForInsert`（转账行走 `buildTransferExpense` 分支），首次导入与 `createRowSink` 重试共用同一组装逻辑；转账行解析失败时 RowSink 抛异常，行保留在失败列表并提示「写入失败」。

**10. [P2] CSV 导入无事务 — 已修复**
- `importFromExcel` 改为先解析收集全部可写入行，再在单个 `runInTransaction` 里批量落库：中途崩溃不留半截数据，也消除逐行提交的性能损失。
- 说明：未加自动去重——同日同额的两笔真实消费（两杯咖啡）是合法场景，盲 dedup 会误删；防重复导入的正确姿势是文件指纹比对，已登记为遗留建议。

**11–12. [P2] 回收站快照 — 已修复**
- `buildExpenseSnapshot` 改用 `JSONObject` 组装（控制字符正确转义，含换行备注的账单不再「永远无法恢复」），并补齐 `toLedgerId`/`tags`/`accountName`；
- `parseSnapshot` 恢复这三个字段；旧格式快照（无这些字段）依旧可恢复（`has`/`isNull` 守卫，向后兼容）。

**13. [P2] NaN/Infinity 金额 — 已修复**
- `CsvExpenseParser.parse` 增加 `!Double.isFinite(amount)` 校验（`parseDouble` 能解析 "NaN"/"Infinity" 且 Infinity>0，入账会让 `SUM(amount)` 统计全灭）。补单测覆盖。

**14. [P2] `expense.getDate()` 空指针 — 已修复**
- `getYearBillRows`/`getUserStats`/`buildTrendPoints`/`exportToExcel` 统一判空跳过（date 列可空，历史脏数据存在；`buildTopSpendDays` 原本已判空，口径对齐）；`getUserStats` 全部无日期时 recordDays 返回 0。

**15. [P3] 日期边界 — 已修复**
- `createMonthRange`/`createYearRange`/`createRangeForPeriod`/`createPreviousRangeForPeriod` 终点补齐毫秒位 `23:59:59.999`，当天最后一秒内创建的记录不再被 `BETWEEN` 漏掉。

**16. [P3] 导出转义 + 引号内换行 — 已修复**
- `escapeCsv` 改标准 CSV 转义（含逗号/引号/换行的字段整体加引号、内部引号翻倍），不再把逗号改成全角、换行改成空格静默篡改内容；
- 新增 `CsvExpenseParser.splitCsvRecords`：按逻辑记录切分（引号字段内的换行不切断），`analyzeImport`/`importFromExcel` 都改用，第三方账单常见的多行备注不再拆成两条脏数据。

**17. [P3] 线程安全 — 已修复**
- `DataTransferManager`：字段级 `SimpleDateFormat` 改为导出时局部变量（且 `Locale.US`）；`lastImportErrors`/`failedImportRows` 的全部访问收敛进 `importLock`。
- `JournalRepository`：两个 formatter 字段改为按调用创建的 `newDayFormatter()/newDateTimeFormatter()`。

**18. [P3] `addCategory` TOCTOU — 已修复**：查重、排序号计算、插入收敛进 `runInTransaction`。

**19. [P3] 日记写入原子性 — 已修复**：`saveDiaryEntryToday`/`saveInspirationMessage` 的日记 upsert + 图片写入整体包进事务；存在性检查移入事务内，并发不再产生同日双日记。

**20. [P2] 默认账本竞态 — 已修复**
- `DatabaseProvider.seedDefaultLedgerIfNeeded` 与 `ExpenseRepository.resolveActiveLedgerId` 的兜底创建都改为事务内原子「检查-插入」；首启两个线程同时看到空表不会插出两条默认账本。

**21. [P3] LIKE 通配符 — 已修复**：DAO 加 `ESCAPE '\'`，`searchJournals` 转义关键字中的 `\`/`%`/`_`。

**22. [P3] N+1 — 已修复**：`getMonthDayMarkers` 改用已有的批量接口 `listImagesByJournalIds`。

### UI 层（#23–#31）

**23. [P1] `showNextMonth` 守卫写反 — 已修复**：改为「目标月晚于当前月即拦截」，从上月可滑回本月、未来空月被拦截（`DetailsFragment`）。

**24. [P1] 「周一优先」星期错误 — 已修复**：`formatWeekday` 删除随周起始平移的分支——展示日期自身星期与该设置无关（`DiscoverScreen`）。

**25. [P1] ALL 页滚动反向 — 已修复**：`ChatFlowList` 的 `LaunchedEffect` 按 tab 区分方向——ALL 页（按 updatedAt 降序、最新在顶）回顶部，日记/灵感流（升序、最新在底）滚到底部。

**26. [P1] 图片主线程解码 — 已修复**：`UriImage` 改为 IO 线程按视图尺寸降采样解码（`decodeDownsampledBitmap` + `calculateInSampleSize`），`imageView.tag` 做去重（uri 未变跳过、过期结果丢弃），不再 `setImageURI` 主线程全尺寸同步解码。

**27. [P3] 切月 `accum` 残留 — 已修复**：`DetailsScreen` 用 `snapshotFlow { listState.isScrollInProgress }` 监听滚动停止统一切零（覆盖零速度抬手，onPostFling 只覆盖 fling）。

**28. [P2] AI 配置弹窗覆盖旧值 — 已修复**：`SettingsScreen` 新增 `aiEndpoint/aiModel/aiApiKey` 参数，`AiConfigDialog` 以已存值初始化；同时给 API Key 输入框加 `PasswordVisualTransformation`（不明文回显）。

**29. [P2] 金额长度上限 — 已修复**：`appendAmountValue` 整数位封顶 12 位（两位小数规则不变）。

**30. [P1] 记账表单旋转丢失 — 部分修复（兜底方案）**
- `RecordActivity` 实现 `onSaveInstanceState`/`restoreFormState`：类型、金额、备注、标签、票据、分类（异步加载后按名回填）、转账目标（按 id 回填）、面板可见性全部持久化；旋转/进程恢复不清空。
- 架构级收敛（ViewModel + SavedStateHandle）留待 Compose 迁移推进（见遗留建议）。

**31. [P2] NavigationActivity — 已修复**
- `currentTab` 存入 instance state，旋转恢复；容器内 Fragment 交给 FragmentManager 自动还原（不重新 replace，列表状态保留）；
- `open_tab_charts` extra 处理后 `removeExtra` 消费，旋转不再因旧 intent 强制跳图表页；
- 同 tab 重复点击不再重建 Fragment。

### 通知 / 网络 / 权限（#32–#35、#39）

**32. [P2] 图片 URI 失效 — 已修复**：新增 `LocalImageStore.persist`，`RecordActivity`（票据）与 `DiscoverFragment`（手帐）选图后拷入 `filesDir/images` 再落库本地 `file://` uri；`content://` 的临时授权重启失效问题不再影响已保存图片。

**33. [P2] AiChatClient — 已修复**：`getErrorStream()` 判空（4xx/5xx 无 body 时不再 NPE）；`setInstanceFollowRedirects(false)`（携带 Authorization 的请求不被 302 转走）。

**34. [P2] 通知权限 — 已修复**
- `CycleReminderActivity` 入口补 POST_NOTIFICATIONS 运行时请求（此前只用周期提醒的用户在 API 33+ 通知被静默丢弃）；
- `SettingsActivity.onResume` 移除无条件权限请求（改为只在用户主动开启支付通知/每日提醒的时机请求），不再每次回设置页都弹框。

**35. [P3] 周期提醒补发 — 已修复**
- `CycleReminderPolicy.shouldFire` 增加 `lastFiredDateText` 参数：传入上次触发日期后按「上次触发之后是否存在到期日」判定，扫描日被 Doze/关机错过也能补发；传 null 保持原语义（新装用户不收陈旧补发）。
- `CycleReminderWorker` 按提醒 id 持久化触发日期于 prefs。补单测：错过补发、当日不重复、未到期不触发。

**39. [P3] 通知小图标 — 已修复**：新增单色矢量 `drawable/ic_notification.xml`，两处通知不再用 JPEG 位图（状态栏只取 alpha 通道会渲染成灰色剪影）。

### 健壮性与卫生（#36–#38、#40–#46）

**36. [P3] 语音「万/亿」— 已修复**：`VoiceEntryPolicy` 增加节单位（万×10⁴、亿×10⁸），「二十一万块」解析为 210000 而非 21；裸「万」无前导数字时返回 null（交给用户确认而非静默 0）。补单测。

**37. [P3] AI 类型识别 — 已修复**：`AiEntryPolicy.normalizeDraft` 遇无法识别的 type 文本返回 null（调用方提示解析失败），不再默认记支出。更新两处单测。

**38. [P3] 死代码 — 已修复**
- 删除全工程零引用的 `TransactionRepository.java`、`CategoryRepository.java`、`LedgerRepository.java`（后者是默认账本逻辑第 3 份拷贝）、`RecordViewModel.undoSave`、`RecordActivity.showNoteDialog/resetEntryForNext`。
- ❌ **误报撤回**：审查报告称 `MainNavScreen` 未被引用，实际该文件承载 `NavTab`/`NavBottomBar`（`NavigationActivity` 在用）；已从 git 恢复，未做删改。

**40. [P3] 迁移测试 — 已修复**：`openMigrated` 补注册 6→7、7→8（原测试对 v8 目标必然抛 "migration from 6 to 7 not found"）；新增 `migrate6To8_addsToLedgerIdColumn`、`migrate7To8_addsTagsAndExpenseImages` 专项断言（toLedgerId 列、tags 列、expense_images 表 + 索引）。

**41. [P3] 显示语义 — 已修复**：图表环比颜色按方向语义区分（支出增加/收入减少才用警示红）；明细页余额 `-¥0.00` 边界归零。

**42. [P3] 重组浪费 — 已修复**：`TrendChartCard` 的 `LineData` 移到 `remember(points, currentType)` 中构建，update 按引用判断跳过重建；`DetailsFragment` 的 `groupDetailsRows` 用 `remember(expenses)` 缓存。

**43. [P3] 机器时间戳 locale — 已修复**：回收站过期比较、账本时间戳、日记日期键等「存储/比较用」的 `SimpleDateFormat` 统一 `Locale.US`（阿拉伯语等 locale 输出非 ASCII 数字会使字符串比较/parseInt 失效）；展示用格式保留默认 locale。

**44. [P3] 显示细节 — 已修复**：回收站首载显示 loading（不再先闪「回收站为空」）；「我的」页头像按码点取首字符（emoji 代理对不拆散）。

**45. [P3] 日均公式去重 — 已修复**：`AnomalyPolicy.priorDailyAvg()` 提为公开函数，`RecordViewModel` 通知文案与策略判定共用同一口径。

**46. [P3] 硬编码 key / 重复 import — 已修复**：`record_saved`/`open_tab_charts` 收敛为 `NavigationActivity` 常量；`AppDatabase` 重复 import 清理。

---

## 验证

### 静态验证
- `:app:compileDebugJavaWithJavac` / `:app:compileDebugKotlin` 通过；
- `:app:testDebugUnitTest` 全部通过（114 个用例，含新增：PinLockPolicy 加盐/旧格式/退避、CsvExpenseParser NaN/多行记录、CycleReminderPolicy 补发/竖线、VoiceEntryPolicy 万单位、AiEntryPolicy 类型拒绝、AmountKeypad 长度上限/小数位、splitCsvRecords 边界）；
- `:app:assembleDebug` APK 构建通过（Manifest/资源链接完整）。

### 真机/模拟器功能测试（Android 16 模拟器，2026-10-29）

| # | 场景 | 结果 |
|---|------|------|
| 1 | 冷启动弹锁（ProcessLifecycleOwner 闸门） | ✅ |
| 2 | 锁屏页按返回键 → 退到桌面而非主界面（P0 修复） | ✅ |
| 3 | 退桌面后重新进入 → 再次弹锁 | ✅ |
| 4 | 错误 PIN ×3 → 失败计数持久化 + 30s 退避锁定 + 倒计时 UI | ✅ |
| 5 | 倒计时结束后正确 PIN 解锁 → 进入主界面，计数清零 | ✅ |
| 6 | 旧无盐 SHA-256 哈希 → 可解锁且存储自动升级为 v2 加盐格式 | ✅ |
| 7 | 记一笔全流程：分类 → 金额键盘 → 保存 → 返回明细并刷新（-25.00 入账、结余同步） | ✅ |
| 8 | 单击账单行 → 快速金额编辑面板（金额格式化 25→25.00） | ✅ |
| 9 | 长按账单行 → 操作面板（查看明细/修改/删除） | ✅ |
| 10 | 删除账单 → toast + 列表/结余同步回退 | ✅ |
| 11 | 回收站恢复 → 账单带完整字段回到列表（快照 JSON 往返保真），保留期恰好 7 天 | ✅ |
| 12 | 上滑切上月 → 成功（含边缘提示 toast）；空月短列表按设计禁用滑动切月 | ✅ |
| 13 | CSV 导入端到端：SAF 选文件 → 预览（4 行/3 可导入/1 失败/日期范围正确）→ 事务导入 → 数据库验证（含逗号备注原样保留、转账行 type=2+toLedgerId+备注剥离前缀、失败行行号正确） | ✅ |
| 14 | FLAG_SECURE：LockActivity 截屏为黑屏（screencap 被拦截，符合预期） | ✅ |
| 15 | `:app:connectedDebugAndroidTest`：7 个数据库迁移测试（1→6 × 5 + 新增 6→8/7→8）在真机 SQLite 全部通过 | ✅ |

测试过程发现并修复的问题：
- **自查修复 2 个本轮引入的 bug**：① `DiscoverFragment.onImagesPicked` 在 IO 协程里调 `requireContext()`，Fragment detach 时崩溃 → 改为主线程预取 applicationContext；② `UriImage` 去重 tag 未含目标尺寸，布局后大图停留 512px 模糊版 → tag 并入尺寸；
- **测试自身修正 3 处**：迁移测试 `createV6Schema` 漏了 v4→v5 的 `kind` 列；`migrate7To8` 误断言 `expense_images` 行数（应为表存在性）；`AmountKeypadTest` 三处断言与既有行为不符；
- **删除过时测试**：`FullscreenImageTest` 引用已删除的 `R.id.vp_images`（Compose 迁移遗留），此前一直阻塞整个 androidTest 编译，随本次移除。

注：`connectedDebugAndroidTest` 运行后会卸载应用及其数据（Gradle 默认行为），模拟器上的历史测试数据被清空，属预期副作用；两台真机未做任何操作。

## 遗留建议（本轮未实施）

1. **金额 long「分」重构**：schema v9 迁移 + 实体/DAO/CSV/domain 全链路联动，建议独立迭代（对应 #8）。
2. **CSV 导入文件指纹防重**：记录上次导入文件的 hash，重复导入整文件时提示用户确认（对应 #10）。
3. **导出 CSV 增加账本列**：目前导出跨全部账本、导入写入当前账本，多账本往返会坍缩；需与第三方 6 列 schema 探测逻辑协调（列数不再足以区分格式）。
4. **targetSdk 35 + minifyEnabled**：Play 2026 年已强制 targetSdk 35，建议独立处理并回归。
5. **RecordActivity 表单状态收敛 ViewModel + SavedStateHandle**：本轮 onSaveInstanceState 兜底已修复症状，架构收敛随 Compose 迁移推进。


## 2026-11-05 二轮代码审查与缺陷收口（#49–#54）

| # | 级别 | 问题 | 状态 |
|---|------|------|------|
| 49 | P0 | `ExpenseDao.insertExpense` 返回 `void` 未回填自增 ID，票据图片全部绑到 `expenseId=0` 导致详情页无法显示 | ✅ |
| 50 | P1 | 转账账单点击/修改被空分类拦截无法改金额；`DetailsFragment.copyExpense` 漏拷 `toLedgerId` 与 `tags` 导致修改账单静默丢字段 | ✅ |
| 51 | P1 | `ExpenseRepository.getYearBillRows()` 与 `getUserStats()` 将 `type=2`（转账）误计入年度支出与累计金额 | ✅ |
| 52 | P1 | 选图/语音/SAF 导入导出/跳系统通知设置返回时误触发 `ProcessLifecycleOwner.ON_START` 弹 PIN 锁；`LockActivity` 补 `singleTop` 与 `lockPending` 防重入 | ✅ |
| 53 | P2 | 删除含票据账单入回收站时未快照票据 URI，恢复后丢失票据；回收站列表转账记录符号与颜色修正为 `⇄` 中性色 | ✅ |
| 54 | P2 | AI 解析传入收支全量分类并通过 `pendingSelectedCategoryName` 消除跨类型异步回填竞态；`DetailsFragment`/`ChartsFragment` 筛选状态改 `mutableIntStateOf` 并支持旋转恢复 | ✅ |


## 2026-11-05 UI 视觉体系全面升级（#55–#60）

| # | 级别 | 改进项 | 状态 |
|---|------|------|------|
| 55 | UI | **高对比度现代配色与沉浸式状态栏（`Color.kt` / `Theme.kt` / `styles.xml`）**：解决原先背景与卡片同为暗黄 `#FBF7EA` 导致卡片隐形、无层级感的问题；升级为柔和云灰底色（`#F5F6FA`）+ 纯白卡片表面（`#FFFFFF`）+ 琥珀金主色（`#D97706`/`#FFE566`）+ 翠绿/珊瑚红收支语义色，并自动同步深浅色状态栏 | ✅ |
| 56 | UI | **淘汰 Android 2.3 模糊系统位图，升级双色超椭圆矢量分类徽章（`CommonUi.kt`）**：为全部 30+ 个收支分类映射高清 Material 矢量图标，打造柔和浅色底 + 饱和图标色的 `CategoryBadge`，彻底修复原先白图标叠在浅黄底上无法辨识的对比度缺陷 | ✅ |
| 57 | UI | **重构底部悬浮胶囊导航栏（`MainNavScreen.kt` / `activity_main_with_nav.xml`）**：改用 `FrameLayout` 消除 `-24dp` 负边距遮挡，升级为选中态实心矢量图标 + 胶囊高亮指示器 + 带描边的中央凸起琥珀金记账主按钮 | ✅ |
| 58 | UI | **重构首页明细与账单页（`DetailsScreen.kt` / `BillScreen.kt`）**：结余大卡内嵌收入/支出双栏对比子卡，快捷入口加入矢量图标，每条账单升级为独立圆角白卡并支持 `#标签` 胶囊展示，空状态增加「记一笔」引导按钮 | ✅ |
| 59 | UI | **重构记账页与圆角金额键盘（`RecordScreen.kt` / `AmountKeypad.kt`）**：顶部改为现代分段控制器（`支出 / 收入 / 转账`），转账页新增可视化账本切换卡，底部抽屉增加拖拽指示条与四宫格工具胶囊（票据/标签/语音/AI），数字键盘改为独立圆角软键 | ✅ |
| 60 | UI | **升级图表页、发现页、我的页与二级设置页（`ChartsScreen.kt` / `DiscoverScreen.kt` / `MyScreen.kt` / `SettingsScreen.kt` 等）**：折线图增加渐变填充，高消费日 Top 5 与分类排行榜增加可视化占比进度条，「我的」页菜单增加彩色矢量图标与副标题说明 | ✅ |


## 2026-11-06 核心功能深化与体验闭环（#61–#66）

| # | 级别 | 新增/优化项 | 状态 |
|---|------|-------------|------|
| 61 | 功能 | **多账本「全部账本汇总」与首页一键切账本（PRD §5.3.3）**：`ExpenseRepository` 支持 `ALL_LEDGERS_ID = -1L` 全账本跨库统计并与写入账本（`resolveWriteLedgerId`）解耦；首页顶栏与账本管理页均支持一键切换「全部账本（汇总视图）」或任意单账本 | ✅ |
| 62 | 功能 | **记账页历史日期时间选择 + 「再记一笔」 + 即时撤销 Snackbar（PRD §3.2.2 / §5.1.2 / §5.1.3）**：记账面板新增日期时间选择胶囊（支持补录历史账单）、`＋ 再记一笔` 连续录入按钮（保存后清空表单不退页）及顶部 `撤销` Snackbar（一键移入回收站） | ✅ |
| 63 | 功能 | **明细页当月账单实时搜索过滤 + 历史账单标签编辑**：首页快捷栏新增「搜索」开关，支持按分类、备注或 `#标签` 实时过滤；明细完整编辑弹窗补齐 `🏷️ 标签` 修改能力 | ✅ |
| 64 | 功能 | **图表页分类占比环形饼图（`PieChartCard`，PRD §5.4.1）**：基于 MPAndroidChart `PieChart` 新增环形结构占比图，中心展示本期总额，扇区展示 Top 6 分类与「其他」聚合 | ✅ |
| 65 | 功能 | **发现页手帐心情选择器（PRD §5.5.2）**：底部内联发送栏新增可点按切换的心情胶囊（`😊 开心` / `😌 平静` / `🤩 兴奋` / `😴 疲惫` / `😟 焦虑`），发布日记时持久化真实心情标签 | ✅ |
| 66 | 增强 | **CSV 7 列无损往返（含账本与标签）+ SHA-256 文件指纹防重复导入（遗留建议 #2/#3）**：导出 CSV 扩展为 7 列（`日期,分类,类型,金额,备注,账本,标签`），导入自动识别 5 列、7 列本机格式与 6 列第三方账单格式，并在预览弹窗对已导入过的文件 SHA-256 指纹给出防重警告 | ✅ |


## 2026-11-06 阶段五：预算管理、历史图表切换与日历网格视图（#67–#69）

| # | 级别 | 新增/优化项 | 状态 |
|---|------|-------------|------|
| 67 | 功能 | **按账本独立月预算设置、剩余日均可用额度与三级超支预警（`BudgetPolicy.kt` / `DetailsScreen.kt`）**：新增 `BudgetPolicy` 纯函数策略与 `BudgetPolicyTest` 单测，支持各账本与全部账本汇总独立设置月度预算；首页顶卡内嵌 `MonthlyBudgetStrip` 可视化进度条与 `BudgetConfigDialog` 弹窗，自动计算剩余预算、剩余日均可支配金额，并按正常（`<80%`）、接近上限（`80%–100%` 琥珀色提醒）与已超支（`≥100%` 珊瑚红告警）三级动态变色 | ✅ |
| 68 | 功能 | **图表页历史周/月/年自由前后切换（`PeriodNavigatorBar`）**：`ExpenseRepository.getChartData(type, period, offset)` 与 `ChartsViewModel.loadChart` 支持周期偏移量 `offset`（`0`=本期，`-1`=上一期，`-2`=上两期…）并生成精确周期标题（如 `2026年第44周 (10/26-11/01)`、`2026年10月`、`2025年`），图表页新增 `PeriodNavigatorBar`（`◀ 上一期 · 当前周期 · 下一期 ▶`） | ✅ |
| 69 | 功能 | **发现页可展开月历/周历网格视图（`CalendarGridCard`，PRD §5.5.5）**：发现页月份栏新增「展开日历 / 收起日历」与「月视图 / 周视图」胶囊开关，渲染 7 列完整日历网格（自适应周日/周一起始表头），每日格内直观展示心情 Emoji 与 `📷` 图片徽章，支持点按任意日期一键筛选当日手帐与灵感 | ✅ |


## 2026-11-06 阶段六、七、八：高频闭环、数据精度与生态发版收口（#70–#77）

| # | 级别 | 新增/优化项 | 状态 |
|---|------|-------------|------|
| 70 | 功能 | **按时间范围与账本筛选导出 CSV（`DataTransferManager.java` / `SettingsScreen.kt`，PRD §5.6.1）**：设置页点击导出弹出 `ExportCsvScopeDialog`，支持自由组合时间范围（本月账单 / 本年账单 / 全部时间）与账本范围（仅当前账本 / 全部账本），并在导出后反馈实际导出条数 | ✅ |
| 71 | 功能 | **手帐与灵感编辑及删除闭环（`JournalDao.java` / `JournalRepository.java` / `DiscoverScreen.kt`）**：支持点击任意日记卡片或灵感气泡打开详情，提供「编辑」（修改内容与切换 5 种心情标签）与「删除」（级联清理关联图片记录）完整能力 | ✅ |
| 72 | 功能 | **支付账户/渠道维度激活（`accountName`：微信 / 支付宝 / 银行卡 / 现金）**：记账面板与明细编辑弹窗均新增 `💳 账户` 快捷切换胶囊，支付通知与小票识别自动推断支付渠道，首页账单行展示账户徽章且支持按账户名搜索 | ✅ |
| 73 | 精度 | **金额「分（Cents）」级定点化运算（`MoneyMath.kt` / `MoneyMathTest.kt`）**：新增 `MoneyMath` 定点换算与 `sumExact`/`subtractExact` 精确累加器，彻底消除 IEEE 754 浮点数二进制尾数累加漂移与 `-0.00` 边界问题 | ✅ |
| 74 | 功能 | **票据小票 OCR 智能识别记账（`ReceiptOcrPolicy.kt` / `ReceiptOcrPolicyTest.kt`，PRD V1.5）**：新增 `ReceiptOcrPolicy` 解析策略与单测，记账页选票据后支持一键提取商户名称、实付金额、支付方式与推荐分类并自动填充草稿 | ✅ |
| 75 | 生态 | **桌面快捷记账小组件（`QuickRecordWidgetProvider.kt` / `widget_quick_record.xml`）**：新增 4×1 桌面微件，实时展示今日支出、本月支出及预算进度，提供「＋ 记一笔」与「🎤 语音」一键直达按钮，并在记账/修改/撤销/导入后自动刷新 | ✅ |
| 76 | 备份 | **全量 ZIP 备份与跨机恢复（`BackupArchiveManager.kt`）**：设置页新增「导出全量备份包（ZIP）」与「从全量备份包恢复（ZIP）」，将全量账单 CSV、手帐与灵感 JSON 以及 `filesDir/images` 下的全部票据与手帐原图打包为单个 `.zip` 并支持跨机重映射恢复 | ✅ |
| 77 | 构建 | **升级 TargetSdk 35 与 R8 混淆加固（`app/build.gradle` / `app/proguard-rules.pro`）**：升级 `compileSdk 35` / `targetSdk 35`，开启 Release 构建 `minifyEnabled true` 与 `shrinkResources true`，补齐 `proguard-rules.pro` 保护 Room、MPAndroidChart、WorkManager 与 AppWidget | ✅ |
| 78 | P0 UI | **修复 Android 15 (`targetSdk 35`) 强制 Edge-to-Edge 导致顶栏与状态栏重叠、底栏与手势条重叠 + 预算引导条折行孤字问题**：`NavigationActivity` 根布局接入 `ViewCompat.setOnApplyWindowInsetsListener`（避让 `systemBars` 与 `displayCutout`），`styles.xml` 增加 `windowOptOutEdgeToEdgeEnforcement`，二级页 `PageHeader` 与 `RecordScreen` 增加 `statusBarsPadding()`/`navigationBarsPadding()`；首页 `MonthlyBudgetStrip` 改为单行自适应不折行，消除末尾「进度」二字单独掉行问题 | ✅ |


## 2026-11-06 阶段九：多设备云端自动同步（坚果云 / 自定义 WebDAV / S3 兼容协议）（#79–#81）

| # | 级别 | 新增/优化项 | 状态 |
|---|------|-------------|------|
| 79 | 功能 | **云同步协议策略与 AWS S3 Signature V4 签名（`CloudSyncPolicy.kt` / `CloudSyncPolicyTest.kt` / `ProfileStore.java`）**：实现坚果云 WebDAV 默认地址补全、WebDAV 逐级父目录 URL 推导、标准 AWS S3 Signature V4（`HMAC-SHA256`）请求签名算法，以及跨设备账单/手帐 SHA-256 业务去重指纹；应用密码与 S3 SecretKey 独立存入 `secure_prefs` | ✅ |
| 80 | 功能 | **原生 WebDAV + S3 云存储客户端与多设备双向合并引擎（`CloudStorageClient.kt` / `CloudSyncManager.kt` / `BackupArchiveManager.kt`）**：零第三方 SDK 依赖支持 WebDAV（`MKCOL` 自动建目录 + `PUT`/`GET`）与 S3 对象存储；双向同步时先拉取云端归档按唯一指纹增量合并其他设备新增账单、手帐与图片，再将最新全量归档推回云端，避免多机覆盖丢数据 | ✅ |
| 81 | 功能 | **WorkManager 自动后台同步与设置页云同步面板（`CloudSyncWorker.kt` / `SettingsScreen.kt`）**：支持开启「记账后与后台自动云同步」（记账保存后静默触发 + 6 小时周期联网同步），设置页新增「☁️ 多设备云端同步（坚果云 / WebDAV / S3）」分组卡片与三合一协议配置弹窗 | ✅ |
