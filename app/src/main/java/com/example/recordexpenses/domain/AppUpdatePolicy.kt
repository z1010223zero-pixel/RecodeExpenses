package com.example.recordexpenses.domain

import org.json.JSONArray
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * 应用内在线更新纯 JVM 领域策略：
 * - 语义化版本解析与比较（支持 v1.3.0-rc7 < v1.3.0-rc8 < v1.3.0）
 * - GitHub Releases JSON 筛选（跳过 draft 与 unsigned 包，优先签名 release APK + SHA256SUMS.txt）
 * - SHA256SUMS.txt 校验和解析
 * - 启动自动检查节流与忽略版本判断
 */
object AppUpdatePolicy {

    const val DEFAULT_AUTO_CHECK_INTERVAL_MS: Long = 12L * 60L * 60L * 1000L

    private val VERSION_REGEX =
        Regex("""^[vV]?(\d+)\.(\d+)(?:\.(\d+))?(?:-([A-Za-z]+)[.\-]?(\d*))?(?:\+.*)?$""")
    private val SHA256_LINE_REGEX =
        Regex("""^([0-9a-fA-F]{64})\s+\*?(.+)$""")
    private val HEX64_REGEX = Regex("""^[0-9a-fA-F]{64}$""")

    enum class IntegrityFailureReason {
        CHECKSUM_URL_MISSING,
        CHECKSUM_FETCH_FAILED,
        CHECKSUM_ENTRY_MISSING,
        CHECKSUM_MISMATCH,
        INVALID_APK_CONTENT
    }

    sealed class IntegrityCheckResult {
        data class Verified(val sha256: String) : IntegrityCheckResult()
        data class Rejected(
            val reason: IntegrityFailureReason,
            val userMessage: String
        ) : IntegrityCheckResult()
    }

    data class SemanticVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preReleaseStage: String = "",
        val preReleaseNumber: Int = 0
    ) : Comparable<SemanticVersion> {

        val isPrerelease: Boolean get() = preReleaseStage.isNotEmpty()

        override fun compareTo(other: SemanticVersion): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)
            if (!isPrerelease && !other.isPrerelease) return 0
            if (!isPrerelease && other.isPrerelease) return 1
            if (isPrerelease && !other.isPrerelease) return -1
            val stageOrder = stageRank(preReleaseStage).compareTo(stageRank(other.preReleaseStage))
            if (stageOrder != 0) return stageOrder
            val stageNameOrder = preReleaseStage.lowercase(Locale.ROOT)
                .compareTo(other.preReleaseStage.lowercase(Locale.ROOT))
            if (stageNameOrder != 0) return stageNameOrder
            return preReleaseNumber.compareTo(other.preReleaseNumber)
        }

        private fun stageRank(stage: String): Int = when (stage.lowercase(Locale.ROOT)) {
            "alpha", "a" -> 1
            "beta", "b" -> 2
            "rc" -> 3
            else -> 0
        }
    }

    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val title: String,
        val releaseNotes: String,
        val apkFileName: String,
        val apkDownloadUrl: String,
        val apkSizeBytes: Long,
        val checksumsDownloadUrl: String?,
        val htmlUrl: String,
        val isPrerelease: Boolean
    )

    fun parseVersion(raw: String?): SemanticVersion? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val match = VERSION_REGEX.matchEntire(text) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        val stage = match.groupValues[4].lowercase(Locale.ROOT)
        val preNum = match.groupValues[5].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        return SemanticVersion(major, minor, patch, stage, preNum)
    }

    fun isNewerVersion(candidate: String, current: String): Boolean {
        val c = parseVersion(candidate) ?: return false
        val cur = parseVersion(current) ?: return false
        return c > cur
    }

    /**
     * 从 GitHub `/releases` 接口返回的 JSON 数组中挑选高于 [currentVersionName] 的最高版本。
     * 自动过滤草稿与未签名包（*-unsigned.apk），并提取同 Release 下的 SHA256SUMS.txt 链接。
     */
    fun findLatestUpdate(
        releasesJson: String,
        currentVersionName: String,
        includePrerelease: Boolean = true
    ): ReleaseInfo? {
        val currentSemVer = parseVersion(currentVersionName) ?: return null
        val array = runCatching { JSONArray(releasesJson) }.getOrNull() ?: return null

        var bestVersion: SemanticVersion? = null
        var bestRelease: ReleaseInfo? = null

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft", false)) continue
            val isPre = obj.optBoolean("prerelease", false)
            if (isPre && !includePrerelease) continue

            val tagName = obj.optString("tag_name", "").trim()
            val candidateVer = parseVersion(tagName) ?: continue
            if (candidateVer <= currentSemVer) continue

            val assets = obj.optJSONArray("assets") ?: continue
            var apkName: String? = null
            var apkUrl: String? = null
            var apkSize = 0L
            var apkPreferred = false
            var checksumsUrl: String? = null

            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val name = asset.optString("name", "").trim()
                val downloadUrl = asset.optString("browser_download_url", "").trim()
                if (!downloadUrl.startsWith("https://")) continue

                if (name.equals("SHA256SUMS.txt", ignoreCase = true)) {
                    checksumsUrl = downloadUrl
                    continue
                }
                if (name.endsWith(".apk", ignoreCase = true) &&
                    !name.contains("unsigned", ignoreCase = true)
                ) {
                    val preferred = name.endsWith("-release.apk", ignoreCase = true)
                    if (apkUrl == null || (preferred && !apkPreferred)) {
                        apkName = name
                        apkUrl = downloadUrl
                        apkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                        apkPreferred = preferred
                    }
                }
            }

            if (apkName == null || apkUrl == null) continue

            if (bestVersion == null || candidateVer > bestVersion) {
                bestVersion = candidateVer
                val normalizedVersion = tagName.removePrefix("v").removePrefix("V")
                bestRelease = ReleaseInfo(
                    tagName = tagName,
                    versionName = normalizedVersion,
                    title = obj.optString("name", "").trim().ifEmpty { tagName },
                    releaseNotes = obj.optString("body", "").trim(),
                    apkFileName = apkName,
                    apkDownloadUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    checksumsDownloadUrl = checksumsUrl,
                    htmlUrl = obj.optString("html_url", "").trim(),
                    isPrerelease = isPre || candidateVer.isPrerelease
                )
            }
        }
        return bestRelease
    }

    /**
     * 解析 `sha256sum` 输出文本，返回与 [targetFileName] 匹配的小写 64 位 SHA-256 十六进制串。
     */
    fun parseSha256ForFile(checksumsText: String, targetFileName: String): String? {
        val targetBase = targetFileName.substringAfterLast('/').trim()
        if (targetBase.isEmpty()) return null
        for (rawLine in checksumsText.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val match = SHA256_LINE_REGEX.matchEntire(line) ?: continue
            val hash = match.groupValues[1].lowercase(Locale.ROOT)
            val filePath = match.groupValues[2].trim().removePrefix("./")
            val fileBase = filePath.substringAfterLast('/')
            if (fileBase.equals(targetBase, ignoreCase = false)) {
                return hash
            }
        }
        return null
    }

    /**
     * 校验下载前所需的发布完整性资料（fail-closed：缺少清单、拉取失败或清单无对应条目均拒绝进入可安装状态）。
     */
    fun resolveExpectedSha256(
        checksumsUrl: String?,
        checksumsText: String?,
        apkFileName: String
    ): IntegrityCheckResult {
        if (checksumsUrl.isNullOrBlank()) {
            return IntegrityCheckResult.Rejected(
                IntegrityFailureReason.CHECKSUM_URL_MISSING,
                "该发布版本缺少 SHA256SUMS.txt 校验清单，无法确认安装包完整性，已取消安装。"
            )
        }
        if (checksumsText == null) {
            return IntegrityCheckResult.Rejected(
                IntegrityFailureReason.CHECKSUM_FETCH_FAILED,
                "无法获取校验清单（SHA256SUMS.txt），请检查网络后重试。"
            )
        }
        val expected = parseSha256ForFile(checksumsText, apkFileName)
            ?: return IntegrityCheckResult.Rejected(
                IntegrityFailureReason.CHECKSUM_ENTRY_MISSING,
                "校验清单中未找到目标安装包（$apkFileName）的 SHA-256 记录，已取消安装。"
            )
        return IntegrityCheckResult.Verified(expected)
    }

    /**
     * 校验已下载安装包与发布完整性清单是否一致：
     * 仅当校验清单有效、下载非空、APK 压缩结构有效且 SHA-256 精确匹配时才返回 [IntegrityCheckResult.Verified]。
     */
    fun verifyDownloadedArtifact(
        checksumsUrl: String?,
        checksumsText: String?,
        apkFileName: String,
        actualSha256: String?,
        downloadedBytes: Long,
        hasValidApkStructure: Boolean
    ): IntegrityCheckResult {
        val expectedResult = resolveExpectedSha256(checksumsUrl, checksumsText, apkFileName)
        if (expectedResult is IntegrityCheckResult.Rejected) {
            return expectedResult
        }
        val expectedSha256 = (expectedResult as IntegrityCheckResult.Verified).sha256
        if (downloadedBytes <= 0L || !hasValidApkStructure) {
            return IntegrityCheckResult.Rejected(
                IntegrityFailureReason.INVALID_APK_CONTENT,
                "下载文件为空或不是有效的 Android 安装包（APK），已删除临时文件并取消安装。"
            )
        }
        val actual = actualSha256?.trim().orEmpty()
        if (!HEX64_REGEX.matches(actual) || !actual.equals(expectedSha256, ignoreCase = true)) {
            return IntegrityCheckResult.Rejected(
                IntegrityFailureReason.CHECKSUM_MISMATCH,
                "安装包 SHA-256 校验不匹配，文件可能已损坏，已删除临时文件并取消安装。"
            )
        }
        return IntegrityCheckResult.Verified(expectedSha256)
    }

    /**
     * 检查文件是否为合法 APK 压缩包（ZIP 魔数 + 含 AndroidManifest.xml 条目），
     * 防止错误页或截断文件进入可安装状态；系统签名校验仍由 Android PackageInstaller 强制执行。
     */
    fun isValidApkArchive(file: File): Boolean {
        if (!file.isFile || file.length() < 4L) return false
        return try {
            FileInputStream(file).use { fis ->
                val magic = ByteArray(4)
                if (fis.read(magic) != 4) return false
                if (magic[0] != 'P'.code.toByte() || magic[1] != 'K'.code.toByte()) return false
            }
            var hasManifest = false
            ZipInputStream(FileInputStream(file)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name == "AndroidManifest.xml") {
                        hasManifest = true
                        break
                    }
                }
            }
            hasManifest
        } catch (_: Exception) {
            false
        }
    }

    fun shouldAutoCheck(
        lastCheckEpochMs: Long,
        nowEpochMs: Long,
        minIntervalMs: Long = DEFAULT_AUTO_CHECK_INTERVAL_MS
    ): Boolean {
        if (lastCheckEpochMs <= 0L) return true
        if (nowEpochMs < lastCheckEpochMs) return true
        return (nowEpochMs - lastCheckEpochMs) >= minIntervalMs
    }

    fun shouldPromptAutoUpdate(releaseTag: String, ignoredTag: String?): Boolean {
        val clean = releaseTag.trim()
        if (clean.isEmpty()) return false
        return clean != ignoredTag?.trim()
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
