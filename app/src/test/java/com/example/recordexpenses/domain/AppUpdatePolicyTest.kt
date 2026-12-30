package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AppUpdatePolicyTest {

    @Test
    fun versionOrdering_handlesRcAndStableCorrectly() {
        assertTrue(AppUpdatePolicy.isNewerVersion("v1.3.0-rc8", "1.3.0-rc7"))
        assertTrue(AppUpdatePolicy.isNewerVersion("1.3.0", "1.3.0-rc8"))
        assertTrue(AppUpdatePolicy.isNewerVersion("v1.3.1-alpha1", "1.3.0"))
        assertTrue(AppUpdatePolicy.isNewerVersion("v1.3.1-beta1", "1.3.1-alpha2"))
        assertTrue(AppUpdatePolicy.isNewerVersion("v1.3.1-rc1", "1.3.1-beta3"))
        assertTrue(AppUpdatePolicy.isNewerVersion("v1.3.1", "1.3.1-rc1"))

        assertFalse(AppUpdatePolicy.isNewerVersion("1.3.0-rc7", "1.3.0-rc7"))
        assertFalse(AppUpdatePolicy.isNewerVersion("1.3.0-rc6", "1.3.0-rc7"))
        assertFalse(AppUpdatePolicy.isNewerVersion("1.3.0-rc9", "1.3.0"))
        assertTrue(AppUpdatePolicy.isNewerVersion("v1.3.0-rc10", "1.3.0-rc9"))
    }

    @Test
    fun findLatestUpdate_selectsRc10ReleaseApkAndSkipsDebugAndDraft() {
        val json = """
            [
              {
                "tag_name": "v1.3.0-rc11",
                "name": "Draft RC11",
                "draft": true,
                "prerelease": true,
                "body": "draft only",
                "html_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/tag/v1.3.0-rc11",
                "assets": [
                  {
                    "name": "RecordExpenses-v1.3.0-rc11-release.apk",
                    "size": 48000000,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc11/RecordExpenses-v1.3.0-rc11-release.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.3.0-rc10",
                "name": "v1.3.0-rc10",
                "draft": false,
                "prerelease": true,
                "body": "RC10",
                "html_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/tag/v1.3.0-rc10",
                "assets": [
                  {
                    "name": "RecordExpenses-v1.3.0-rc10-debug.apk",
                    "size": 68000000,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc10/RecordExpenses-v1.3.0-rc10-debug.apk"
                  },
                  {
                    "name": "RecordExpenses-v1.3.0-rc10-release.apk",
                    "size": 47500000,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc10/RecordExpenses-v1.3.0-rc10-release.apk"
                  },
                  {
                    "name": "SHA256SUMS.txt",
                    "size": 312,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc10/SHA256SUMS.txt"
                  }
                ]
              },
              {
                "tag_name": "v1.3.0-rc9",
                "name": "v1.3.0-rc9",
                "draft": false,
                "prerelease": true,
                "body": "RC9",
                "html_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/tag/v1.3.0-rc9",
                "assets": [
                  {
                    "name": "RecordExpenses-v1.3.0-rc9-release.apk",
                    "size": 47265033,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc9/RecordExpenses-v1.3.0-rc9-release.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val release = AppUpdatePolicy.findLatestUpdate(json, "1.3.0-rc9", includePrerelease = true)
        assertNotNull(release)
        assertEquals("v1.3.0-rc10", release!!.tagName)
        assertEquals("RecordExpenses-v1.3.0-rc10-release.apk", release.apkFileName)
        assertNotNull(release.checksumsDownloadUrl)
        assertTrue(release.checksumsDownloadUrl!!.endsWith("/v1.3.0-rc10/SHA256SUMS.txt"))
        assertTrue(release.isPrerelease)
    }

    @Test
    fun findLatestUpdate_skipsDraftAndUnsignedAndPicksHighestRelease() {
        val json = """
            [
              {
                "tag_name": "v1.4.0",
                "name": "Draft Release",
                "draft": true,
                "prerelease": false,
                "body": "not published",
                "html_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/tag/v1.4.0",
                "assets": [
                  {
                    "name": "RecordExpenses-v1.4.0-release.apk",
                    "size": 18000000,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.4.0/RecordExpenses-v1.4.0-release.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.3.0-rc9",
                "name": "Unsigned Only",
                "draft": false,
                "prerelease": true,
                "body": "no signed apk",
                "html_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/tag/v1.3.0-rc9",
                "assets": [
                  {
                    "name": "RecordExpenses-v1.3.0-rc9-release-unsigned.apk",
                    "size": 18000000,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc9/RecordExpenses-v1.3.0-rc9-release-unsigned.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.3.0-rc8",
                "name": "v1.3.0-rc8",
                "draft": false,
                "prerelease": true,
                "body": "- 新增应用内在线更新\n- 记账分类搜索与层级优化",
                "html_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/tag/v1.3.0-rc8",
                "assets": [
                  {
                    "name": "RecordExpenses-v1.3.0-rc8-release-unsigned.apk",
                    "size": 17000000,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc8/RecordExpenses-v1.3.0-rc8-release-unsigned.apk"
                  },
                  {
                    "name": "RecordExpenses-v1.3.0-rc8-release.apk",
                    "size": 18454937,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc8/RecordExpenses-v1.3.0-rc8-release.apk"
                  },
                  {
                    "name": "SHA256SUMS.txt",
                    "size": 128,
                    "browser_download_url": "https://github.com/z1010223zero-pixel/RecodeExpenses/releases/download/v1.3.0-rc8/SHA256SUMS.txt"
                  }
                ]
              }
            ]
        """.trimIndent()

        val release = AppUpdatePolicy.findLatestUpdate(json, "1.3.0-rc7", includePrerelease = true)
        assertNotNull(release)
        assertEquals("v1.3.0-rc8", release!!.tagName)
        assertEquals("1.3.0-rc8", release.versionName)
        assertEquals("RecordExpenses-v1.3.0-rc8-release.apk", release.apkFileName)
        assertTrue(release.apkDownloadUrl.endsWith("RecordExpenses-v1.3.0-rc8-release.apk"))
        assertTrue(release.checksumsDownloadUrl!!.endsWith("SHA256SUMS.txt"))
        assertEquals(18454937L, release.apkSizeBytes)

        assertNull(AppUpdatePolicy.findLatestUpdate(json, "1.3.0-rc8", includePrerelease = true))
        assertNull(AppUpdatePolicy.findLatestUpdate(json, "1.3.0-rc7", includePrerelease = false))
    }

    @Test
    fun parseSha256ForFile_extractsMatchingChecksum() {
        val hashA = "a".repeat(64)
        val hashB = "0123456789abcdef".repeat(4)
        val checksums = """
            $hashA  RecordExpenses-v1.3.0-rc8-release.aab
            ${hashB.uppercase()} *./RecordExpenses-v1.3.0-rc8-release.apk
            short123  RecordExpenses-v1.3.0-rc8-release.apk
        """.trimIndent()

        assertEquals(
            hashB,
            AppUpdatePolicy.parseSha256ForFile(checksums, "RecordExpenses-v1.3.0-rc8-release.apk")
        )
        assertNull(
            AppUpdatePolicy.parseSha256ForFile(checksums, "RecordExpenses-v1.3.0-rc9-release.apk")
        )
    }

    @Test
    fun autoCheckThrottleAndIgnoreTag_workAsExpected() {
        val now = 1_700_000_000_000L
        assertTrue(AppUpdatePolicy.shouldAutoCheck(0L, now))
        assertFalse(AppUpdatePolicy.shouldAutoCheck(now - 60_000L, now))
        assertTrue(
            AppUpdatePolicy.shouldAutoCheck(
                now - AppUpdatePolicy.DEFAULT_AUTO_CHECK_INTERVAL_MS,
                now
            )
        )
        // 时钟回拨时放行检查
        assertTrue(AppUpdatePolicy.shouldAutoCheck(now + 60_000L, now))

        assertFalse(AppUpdatePolicy.shouldPromptAutoUpdate("v1.3.0-rc8", "v1.3.0-rc8"))
        assertTrue(AppUpdatePolicy.shouldPromptAutoUpdate("v1.3.0-rc9", "v1.3.0-rc8"))
        assertTrue(AppUpdatePolicy.shouldPromptAutoUpdate("v1.3.0-rc8", null))
    }

    @Test
    fun formatFileSize_formatsHumanReadableUnits() {
        assertEquals("未知大小", AppUpdatePolicy.formatFileSize(0L))
        assertEquals("512 B", AppUpdatePolicy.formatFileSize(512L))
        assertEquals("10 KB", AppUpdatePolicy.formatFileSize(10 * 1024L))
        assertEquals("18.5 MB", AppUpdatePolicy.formatFileSize((18.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun verifyDownloadedArtifact_enforcesFailClosedIntegrityPolicy() {
        val apkName = "RecordExpenses-v1.3.0-rc9-release.apk"
        val checksumsUrl = "https://example.test/releases/v1.3.0-rc9/SHA256SUMS.txt"

        // 1) 构造合成合法 APK（含 AndroidManifest.xml）并计算真实 SHA-256
        val validApk = File.createTempFile("synthetic-valid-", ".apk")
        val corruptApk = File.createTempFile("synthetic-corrupt-", ".apk")
        try {
            ZipOutputStream(FileOutputStream(validApk)).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write("synthetic-manifest".toByteArray())
                zos.closeEntry()
            }
            corruptApk.writeText("<html>502 Bad Gateway</html>")

            val validSha = sha256Hex(validApk)
            val corruptSha = sha256Hex(corruptApk)
            val manifest = "$validSha  $apkName\n"

            assertTrue(AppUpdatePolicy.isValidApkArchive(validApk))
            assertFalse(AppUpdatePolicy.isValidApkArchive(corruptApk))

            // 场景 A：有效包 + 匹配校验清单 -> Verified
            val ok = AppUpdatePolicy.verifyDownloadedArtifact(
                checksumsUrl = checksumsUrl,
                checksumsText = manifest,
                apkFileName = apkName,
                actualSha256 = validSha,
                downloadedBytes = validApk.length(),
                hasValidApkStructure = AppUpdatePolicy.isValidApkArchive(validApk)
            )
            assertEquals(AppUpdatePolicy.IntegrityCheckResult.Verified(validSha), ok)

            // 场景 B：校验资料不可用（无 URL / 拉取失败 / 清单无对应条目）-> Rejected
            val noUrl = AppUpdatePolicy.verifyDownloadedArtifact(
                checksumsUrl = null,
                checksumsText = null,
                apkFileName = apkName,
                actualSha256 = validSha,
                downloadedBytes = validApk.length(),
                hasValidApkStructure = true
            ) as AppUpdatePolicy.IntegrityCheckResult.Rejected
            assertEquals(AppUpdatePolicy.IntegrityFailureReason.CHECKSUM_URL_MISSING, noUrl.reason)
            assertTrue(noUrl.userMessage.isNotBlank())

            val fetchFailed = AppUpdatePolicy.verifyDownloadedArtifact(
                checksumsUrl = checksumsUrl,
                checksumsText = null,
                apkFileName = apkName,
                actualSha256 = validSha,
                downloadedBytes = validApk.length(),
                hasValidApkStructure = true
            ) as AppUpdatePolicy.IntegrityCheckResult.Rejected
            assertEquals(AppUpdatePolicy.IntegrityFailureReason.CHECKSUM_FETCH_FAILED, fetchFailed.reason)

            val entryMissing = AppUpdatePolicy.verifyDownloadedArtifact(
                checksumsUrl = checksumsUrl,
                checksumsText = "$validSha  other-file.apk\n",
                apkFileName = apkName,
                actualSha256 = validSha,
                downloadedBytes = validApk.length(),
                hasValidApkStructure = true
            ) as AppUpdatePolicy.IntegrityCheckResult.Rejected
            assertEquals(AppUpdatePolicy.IntegrityFailureReason.CHECKSUM_ENTRY_MISSING, entryMissing.reason)

            // 场景 C：SHA-256 不匹配 -> Rejected(CHECKSUM_MISMATCH)
            val mismatch = AppUpdatePolicy.verifyDownloadedArtifact(
                checksumsUrl = checksumsUrl,
                checksumsText = manifest,
                apkFileName = apkName,
                actualSha256 = "f".repeat(64),
                downloadedBytes = validApk.length(),
                hasValidApkStructure = true
            ) as AppUpdatePolicy.IntegrityCheckResult.Rejected
            assertEquals(AppUpdatePolicy.IntegrityFailureReason.CHECKSUM_MISMATCH, mismatch.reason)

            // 场景 D：内容验证失败（即便哈希匹配错误 HTML 页，APK 结构校验仍拒绝）-> Rejected(INVALID_APK_CONTENT)
            val badContent = AppUpdatePolicy.verifyDownloadedArtifact(
                checksumsUrl = checksumsUrl,
                checksumsText = "$corruptSha  $apkName\n",
                apkFileName = apkName,
                actualSha256 = corruptSha,
                downloadedBytes = corruptApk.length(),
                hasValidApkStructure = AppUpdatePolicy.isValidApkArchive(corruptApk)
            ) as AppUpdatePolicy.IntegrityCheckResult.Rejected
            assertEquals(AppUpdatePolicy.IntegrityFailureReason.INVALID_APK_CONTENT, badContent.reason)
        } finally {
            validApk.delete()
            corruptApk.delete()
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(file.readBytes())
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
