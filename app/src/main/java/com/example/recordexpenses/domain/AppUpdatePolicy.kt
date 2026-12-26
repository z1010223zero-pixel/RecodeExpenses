package com.example.recordexpenses.domain

import org.json.JSONArray
import java.util.Locale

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
