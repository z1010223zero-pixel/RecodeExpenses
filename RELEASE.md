# Release Guide

这份文档用于说明当前项目的 APK 打包、签名和发布流程。

## 当前产物

构建产物（相对项目根目录，未随源码分发）：

- 调试包：`app/build/outputs/apk/debug/app-debug.apk`
- 已签名发布包：`app/build/outputs/apk/release/app-release.apk`
- Android App Bundle：`app/build/outputs/bundle/release/app-release.aab`

## 构建命令

在项目根目录执行：

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest
.\gradlew.bat assembleRelease bundleRelease
```

说明：

- `assembleDebug` 生成调试包
- `connectedDebugAndroidTest` 需要独立的模拟器或测试设备。
- `assembleRelease` 生成可安装的通用 APK，含各架构的本机中文识别模型。
- `bundleRelease` 生成上架测试用 AAB，不可作为 APK 直接安装。请分别用 `apksigner verify --verbose --print-certs` 和 `jarsigner -verify` 校验签名。

## 环境要求

- JDK 17 及以上
- Android SDK 平台 36.1 已安装
- `local.properties` 中的 `sdk.dir` 指向可用 SDK

## 当前签名配置

项目已经接入本地 `release` 签名。

相关文件：

- Gradle 配置：[`app/build.gradle`](app/build.gradle)
- 签名参数：`keystore.properties`
- Keystore：项目根目录 `recordexpenses-release.jks`

当前签名参数结构：

- `storeFile`
- `storePassword`
- `keyAlias`
- `keyPassword`

## 当前签名用途

当前 keystore 是为这个项目本地生成的测试签名，适合：

- 本地安装测试
- 内部演示
- 临时交付安装包

不建议直接作为长期正式发布证书使用，原因是：

- 后续升级必须始终使用同一把签名证书
- 如果 keystore 丢失，后续正式升级会受影响

## 正式发布建议

如果要用于长期发布或交付真实用户，建议：

1. 先确定应用 ID、签名和升级策略。已分发的 APK 不能直接换用无关联证书覆盖升级。仅在确认发行路径后才创建或更换密钥。
2. 替换 `keystore.properties` 中的签名参数
3. 保证 `app/build.gradle` 中的签名路径与别名同步更新
4. 对正式 keystore 做离线备份

## 安全注意事项

以下文件不应提交到远程仓库：

- `recordexpenses-release.jks`
- `keystore.properties`

项目已经通过 [`.gitignore`](.gitignore) 排除了这些敏感文件。

## 常见问题

### 1. 为什么会生成 `app-release-unsigned.apk`

当 `release` 未配置签名时，Gradle 默认产出未签名包。  
当前项目已经接入签名，正常产物应为：

- `app/build/outputs/apk/release/app-release.apk`

### 2. 生成的 release APK 能不能直接安装

当前的 `app/build/outputs/apk/release/app-release.apk` 是已签名包，可以直接安装到 Android 手机上。

### 3. 后续修改签名应该改哪里

优先修改：

- `keystore.properties`
- [`app/build.gradle`](app/build.gradle)

## 推荐发布流程

1. 确认代码已通过本地构建
2. 执行 `.\gradlew.bat assembleRelease`
3. 检查 `app/build/outputs/apk/release/app-release.apk` 是否生成
4. 在真机上安装验证核心功能
5. 再对外分发
