# RecordExpenses 1.3.0-rc2 商用验收

2026-12-12。结论：可内部试用，暂不建议面向付费用户发布。本文区分代码已实现、已验证和仍需验证的范围，历史进度不作为验收结论。

## RC2 本地实测

- Release APK：版本号 4，v2 签名通过，证书 SHA-256 与 RC1 相同。未在用户设备上安装。Android 16 模拟器与本机 JVM 共 140 项单测、15 项不同的仪器测试通过（先跑 14 项，补加文件恢复后重跑所属 5 项）。Lint 0 错误、118 警告、13 提示。
- Room v9：账单以整数分保存，旧金额十进制 HALF_UP 舍入，SQL 先按分求和。迁移测试核验 1.005 元变为 101 分，账单 ID、转入账本、标签及票据关系保留。界面、CSV 和部分统计仍有 Double 接口。
- 本地 .rebk 文件：实际文件 URI 导出、错误口令无写入、正确口令恢复 12.34 元。JVM 验证了篡改拒绝、随机盐、Android 7 兼容派生算法与标准实现结果一致。未在 Android 7 设备验证耗时。
- 同步：两套独立内存 Room 库交换加密文件，覆盖账单、手帐的编辑与删除、双端冲突、选择本机或云端、上传异常与上传期间本地写入。使用内存传输替身，不代表 WebDAV/S3 或实际 HTTP 412 已通过。
- 升级指导见 [README](../README.md)。旧 ZIP 保持原样，不自动上传。云端 .sync-v1 是独立同步协议文件，不能当作本地 .rebk 导入；保留一份独立加密备份。注意服务器仍可能保留历史明文 ZIP。

## RC1 历史实测（不代表 RC2 覆盖升级测试）

- Android 16，Pixel 10 模拟器，调试包与正式包分开安装。135 项 JVM 测试、11 项 Android 仪器测试通过，无失败或跳过。
- 仪器测试包括旧版本 Room 迁移、旧凭据迁移和端点绑定、中文 CSV 多行引号往返、转账与票据恢复、保留同秒同额消费、重复恢复、坏手帐触发账单与账本事务回滚。
- 调试包手动录入餐饮支出 12.35，首页余额、支出和明细一致；可展开日历并选择无日记的日期。未验收携带照片的日记全流程。
- 在隔离的 Android 16 模拟器数据目录安装签名版 1.2.0，录入 8.00 元餐饮支出后直接覆盖安装 1.3.0-rc1。新版本冷启动成功，分类、账户、金额、月支出和结余均保留。测试中模拟器的 System UI 出现无响应，等待后恢复；不据此推断真机性能。
- Lint：0 错误、117 警告、13 提示。Release R8 构建通过，APK v2 签名与本地 1.2.0 一致。应用 ID 为 `com.example.recordexpenses`，版本号 3，minSdk 24，targetSdk 36，编译平台 36.1。
- 在有独立测试设备的环境运行 `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug :app:assembleRelease`。未配置本地密钥时构建成功并不代表 APK 有签名。CI 工作流的实际执行待验证。

## 上线前必须完成

1. **首次关联与冲突**：新版本通过持久 ID、共同版本摘要和删除标记同步。独立导入过同一份历史的设备没有共享 ID，直接合并可能重复。先由主设备上传，其他设备在空账本上拉取。冲突界面目前只预览前 8 条，选择会应用到全部冲突，尚需逐笔选择、删除标记回收及跨时区真机验证。
2. **云服务实测**：用隔离账号验证坚果云、自定义 WebDAV、S3 的目录创建、特殊字符、强 ETag、条件写拒绝与恢复。客户端发送条件头不等于服务器正确执行。不得把唯一一份账本用于此测试。
3. **备份范围与隐私**：新本地备份和云同步文件均已加密，不含自定义分类配置、空账本、预算、回收站、提醒和设置。CSV 和旧 ZIP 仍是明文。限制为压缩 32 MiB、解压 64 MiB、单文本 8 MiB。仍需低内存、大图库、云文件提供方恢复演练和端到端性能测试。未实现数据库加密。
4. **财务一致性**：对真实旧库副本核验迁移前后收支、转账、跨月、回收站、退款、异常大金额及舍入差异。票据识别目前解析已有文本，不代表已接入图像 OCR。
5. **发行配置**：先确认运营主体、包名、商店与签名保管。更改应用 ID 将失去现有应用的原位升级路径。出具可访问的正式隐私政策、支持与删除数据入口、第三方组件及许可清单，核对通知读取、语音、AI 文本发送、云服务和商店数据披露。完成目标渠道的发布物与审核流程。
6. **真机回归**：覆盖 Android 7、13、15、16，弱网、权限拒绝、进程回收、屏幕旋转、PIN、后台通知、小组件、相册附件、旧版升级。检查 Release 版压缩后的功能，不能只依赖 Debug 通过。

## 资料

- [Android 加密建议](https://developer.android.com/privacy-and-security/cryptography)
- [OWASP 密钥派生参数](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)

- [Android Keystore](https://developer.android.com/privacy-and-security/keystore)
- [S3 条件写入](https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html)
- [Google Play 目标 API 要求](https://support.google.com/googleplay/android-developer/answer/11926878)
- [Android 16 QPR2 编译环境](https://developer.android.com/about/versions/16/qpr2/setup-sdk)
