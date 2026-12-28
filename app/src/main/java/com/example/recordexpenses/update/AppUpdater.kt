package com.example.recordexpenses.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.recordexpenses.RecordExpensesApp
import com.example.recordexpenses.domain.AppUpdatePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * 基于 GitHub Releases 的应用内在线更新器：
 * - 查询最新 Release（支持正式版与 RC 预发布版）
 * - 仅允许 HTTPS（含手动跟踪 HTTPS 重定向，兼容 GitHub CDN 302 跳转）
 * - 流式下载 APK 并实时回调进度，下载后自动核对 SHA256SUMS.txt
 * - 通过 FileProvider 唤起系统安装器完成同签名覆盖升级（保留原有账单与设置）
 */
object AppUpdater {

    private const val RELEASES_API_URL =
        "https://api.github.com/repos/z1010223zero-pixel/RecodeExpenses/releases?per_page=10"
    private const val PREFS_NAME = "app_update_prefs"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_IGNORED_TAG = "ignored_tag"
    private const val UPDATES_DIR_NAME = "updates"
    private const val MAX_REDIRECTS = 5
    private const val MAX_API_BYTES = 2 * 1024 * 1024
    private const val MAX_CHECKSUM_BYTES = 64 * 1024
    private const val MAX_APK_BYTES = 150L * 1024L * 1024L
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000

    sealed class CheckResult {
        data class UpdateAvailable(val release: AppUpdatePolicy.ReleaseInfo) : CheckResult()
        data class UpToDate(val currentVersion: String) : CheckResult()
        data class Failed(val message: String) : CheckResult()
    }

    sealed class DownloadResult {
        data class Ready(val apkFile: File, val verifiedSha256: Boolean) : DownloadResult()
        data class Failed(val message: String) : DownloadResult()
    }

    fun getInstalledVersionName(context: Context): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.takeIf { it.isNotBlank() } ?: "0.0.0"
        } catch (_: Exception) {
            "0.0.0"
        }
    }

    fun ignoreVersion(context: Context, tagName: String) {
        prefs(context).edit().putString(KEY_IGNORED_TAG, tagName.trim()).apply()
    }

    fun clearIgnoredVersion(context: Context) {
        prefs(context).edit().remove(KEY_IGNORED_TAG).apply()
    }

    suspend fun checkForUpdate(context: Context, isManual: Boolean): CheckResult =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val currentVersion = getInstalledVersionName(appContext)
            val sharedPrefs = prefs(appContext)
            val now = System.currentTimeMillis()

            if (!isManual && !AppUpdatePolicy.shouldAutoCheck(
                    sharedPrefs.getLong(KEY_LAST_CHECK_MS, 0L),
                    now
                )
            ) {
                return@withContext CheckResult.UpToDate(currentVersion)
            }

            try {
                val json = fetchTextHttps(
                    url = RELEASES_API_URL,
                    maxBytes = MAX_API_BYTES,
                    acceptHeader = "application/vnd.github+json",
                    userAgent = "RecordExpenses/$currentVersion"
                )
                sharedPrefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()

                val latest = AppUpdatePolicy.findLatestUpdate(
                    releasesJson = json,
                    currentVersionName = currentVersion,
                    includePrerelease = true
                ) ?: return@withContext CheckResult.UpToDate(currentVersion)

                if (!isManual && !AppUpdatePolicy.shouldPromptAutoUpdate(
                        latest.tagName,
                        sharedPrefs.getString(KEY_IGNORED_TAG, null)
                    )
                ) {
                    return@withContext CheckResult.UpToDate(currentVersion)
                }

                CheckResult.UpdateAvailable(latest)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CheckResult.Failed(e.message?.takeIf { it.isNotBlank() } ?: "网络请求失败")
            }
        }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: AppUpdatePolicy.ReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val updatesDir = File(appContext.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
        val safeName = sanitizeApkFileName(release.apkFileName)
        val targetFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.part")
        val currentVersion = getInstalledVersionName(appContext)

        // 清理旧版本安装包与残留临时文件
        updatesDir.listFiles()?.forEach { file ->
            if (file.name != safeName) {
                file.delete()
            }
        }

        val checksumsText: String? = release.checksumsDownloadUrl?.takeIf { it.isNotBlank() }?.let { checksumUrl ->
            try {
                fetchTextHttps(
                    url = checksumUrl,
                    maxBytes = MAX_CHECKSUM_BYTES,
                    acceptHeader = "text/plain,*/*",
                    userAgent = "RecordExpenses/$currentVersion"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

        // fail-closed：未获取到有效校验清单或缺少目标包 SHA-256 条目时，绝不进入可安装状态
        val preCheck = AppUpdatePolicy.resolveExpectedSha256(
            checksumsUrl = release.checksumsDownloadUrl,
            checksumsText = checksumsText,
            apkFileName = release.apkFileName
        )
        if (preCheck is AppUpdatePolicy.IntegrityCheckResult.Rejected) {
            targetFile.delete()
            tempFile.delete()
            return@withContext DownloadResult.Failed(preCheck.userMessage)
        }
        val expectedSha256 = (preCheck as AppUpdatePolicy.IntegrityCheckResult.Verified).sha256

        // 若本地缓存已有完整、APK 结构合法且 SHA-256 校验通过的同版本 APK，直接复用
        if (targetFile.isFile && targetFile.length() > 0L) {
            val cachedHash = runCatching { sha256OfFile(targetFile) }.getOrNull()
            val cachedValid = AppUpdatePolicy.verifyDownloadedArtifact(
                checksumsUrl = release.checksumsDownloadUrl,
                checksumsText = checksumsText,
                apkFileName = release.apkFileName,
                actualSha256 = cachedHash,
                downloadedBytes = targetFile.length(),
                hasValidApkStructure = AppUpdatePolicy.isValidApkArchive(targetFile)
            )
            if (cachedValid is AppUpdatePolicy.IntegrityCheckResult.Verified &&
                cachedValid.sha256.equals(expectedSha256, ignoreCase = true)
            ) {
                val size = targetFile.length()
                onProgress(size, size)
                return@withContext DownloadResult.Ready(targetFile, verifiedSha256 = true)
            }
            targetFile.delete()
        }

        var conn: HttpsURLConnection? = null
        try {
            conn = openHttpsWithRedirects(
                urlString = release.apkDownloadUrl,
                acceptHeader = "application/octet-stream,*/*",
                userAgent = "RecordExpenses/$currentVersion"
            )
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext DownloadResult.Failed("下载失败（HTTP $code）")
            }

            val contentLength = conn.contentLengthLong
            val totalBytes = when {
                contentLength > 0L -> contentLength
                release.apkSizeBytes > 0L -> release.apkSizeBytes
                else -> -1L
            }
            if (totalBytes > MAX_APK_BYTES) {
                return@withContext DownloadResult.Failed("安装包体积超出安全限制")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastEmitTime = 0L
            onProgress(0L, totalBytes)

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        downloaded += read
                        if (downloaded > MAX_APK_BYTES) {
                            throw IOException("安装包体积超出安全限制")
                        }
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)

                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
                            lastEmitTime = now
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L) {
                tempFile.delete()
                return@withContext DownloadResult.Failed("下载文件为空")
            }

            val actualSha256 = bytesToHex(digest.digest())
            val verification = AppUpdatePolicy.verifyDownloadedArtifact(
                checksumsUrl = release.checksumsDownloadUrl,
                checksumsText = checksumsText,
                apkFileName = release.apkFileName,
                actualSha256 = actualSha256,
                downloadedBytes = downloaded,
                hasValidApkStructure = AppUpdatePolicy.isValidApkArchive(tempFile)
            )
            if (verification is AppUpdatePolicy.IntegrityCheckResult.Rejected) {
                tempFile.delete()
                return@withContext DownloadResult.Failed(verification.userMessage)
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded)
            DownloadResult.Ready(targetFile, verifiedSha256 = true)
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            DownloadResult.Failed(e.message?.takeIf { it.isNotBlank() } ?: "下载失败，请稍后重试")
        } finally {
            conn?.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownAppSourcesSettings(context: Context): Result<Unit> = runCatching {
        RecordExpensesApp.suppressNextForegroundLock(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        require(apkFile.isFile && apkFile.length() > 0L) { "安装包不存在或已失效" }
        RecordExpensesApp.suppressNextForegroundLock(context)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun sanitizeApkFileName(raw: String): String {
        val base = raw.substringAfterLast('/').trim().ifEmpty { "update.apk" }
        val clean = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (clean.endsWith(".apk", ignoreCase = true)) clean else "$clean.apk"
    }

    private fun fetchTextHttps(
        url: String,
        maxBytes: Int,
        acceptHeader: String,
        userAgent: String
    ): String {
        val conn = openHttpsWithRedirects(url, acceptHeader, userAgent)
        try {
            val code = conn.responseCode
            if (code == 403) {
                throw IOException("GitHub API 访问受限，请稍后再试")
            }
            if (code !in 200..299) {
                throw IOException("服务器返回 HTTP $code")
            }
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) {
                        throw IOException("响应体过大")
                    }
                    out.write(buf, 0, n)
                }
                return out.toString(StandardCharsets.UTF_8.name())
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openHttpsWithRedirects(
        urlString: String,
        acceptHeader: String,
        userAgent: String
    ): HttpsURLConnection {
        var currentUrl = URL(urlString)
        for (hop in 0..MAX_REDIRECTS) {
            if (!currentUrl.protocol.equals("https", ignoreCase = true)) {
                throw IOException("仅允许 HTTPS 下载地址")
            }
            val conn = (currentUrl.openConnection() as? HttpsURLConnection)
                ?: throw IOException("无法建立 HTTPS 连接")
            conn.instanceFollowRedirects = false
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", acceptHeader)
            conn.setRequestProperty("User-Agent", userAgent)

            val code = conn.responseCode
            if (code in setOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")?.trim()
                conn.disconnect()
                if (location.isNullOrEmpty()) {
                    throw IOException("重定向目标为空")
                }
                currentUrl = URL(currentUrl, location)
                continue
            }
            return conn
        }
        throw IOException("重定向次数过多")
    }

    private fun sha256OfFile(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                digest.update(buffer, 0, n)
            }
        }
        return bytesToHex(digest.digest())
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(Character.forDigit((b.toInt() shr 4) and 0xF, 16))
            sb.append(Character.forDigit(b.toInt() and 0xF, 16))
        }
        return sb.toString()
    }
}
