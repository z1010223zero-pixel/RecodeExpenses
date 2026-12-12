package com.example.recordexpenses.domain

import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 云端同步协议与多端合并纯函数策略（阶段九）：
 * 1. 坚果云 WebDAV / 自定义 WebDAV 地址规整与逐级目录 URL 推导（供 MKCOL 创建目录）
 * 2. AWS S3 Signature Version 4（HMAC-SHA256）标准签名计算（兼容 AWS S3 / Cloudflare R2 / 阿里云 OSS / 腾讯云 COS / MinIO）
 * 3. 多设备双向同步时的账单与手帐业务去重指纹计算
 */
object CloudSyncPolicy {

    const val NUTSTORE_DEFAULT_ENDPOINT = "https://dav.jianguoyun.com/dav/"
    const val DEFAULT_REMOTE_PATH = "RecordExpenses/record-expenses-sync.zip"

    data class S3SignedRequest(
        val url: String,
        val hostHeader: String,
        val amzDate: String,
        val payloadSha256: String,
        val authorizationHeader: String
    )

    /** 规整 WebDAV 远端文件完整 URL。 */
    @JvmStatic
    fun resolveWebDavFileUrl(endpoint: String, remotePath: String): String {
        val base = endpoint.trim().trimEnd('/')
        val cleanPath = remotePath.trim().trimStart('/')
            .ifEmpty { DEFAULT_REMOTE_PATH }
        return "$base/$cleanPath"
    }

    /**
     * 推导 WebDAV 远端文件所在各级父目录 URL（用于上传前发送 MKCOL 确保目录存在）。
     * 例如 endpoint = "https://dav.jianguoyun.com/dav", remotePath = "RecordExpenses/backup/sync.zip"
     * 返回 ["https://dav.jianguoyun.com/dav/RecordExpenses/", "https://dav.jianguoyun.com/dav/RecordExpenses/backup/"]
     */
    @JvmStatic
    fun resolveWebDavParentDirectoryUrls(endpoint: String, remotePath: String): List<String> {
        val base = endpoint.trim().trimEnd('/')
        val cleanPath = remotePath.trim().trimStart('/')
        val segments = cleanPath.split('/').filter { it.isNotEmpty() }
        if (segments.size <= 1) {
            return emptyList()
        }
        val dirs = ArrayList<String>(segments.size - 1)
        var current = base
        for (i in 0 until segments.size - 1) {
            current = "$current/${segments[i]}"
            dirs.add("$current/")
        }
        return dirs
    }

    /** 生成 RFC 7617 HTTP Basic 认证头。 */
    @JvmStatic
    @OptIn(ExperimentalEncodingApi::class)
    fun buildBasicAuthHeader(username: String, password: String): String {
        val raw = "${username.trim()}:${password.trim()}".toByteArray(StandardCharsets.UTF_8)
        val encoded = Base64.Default.encode(raw)
        return "Basic $encoded"
    }

    /**
     * 生成 S3 兼容对象存储（Path-Style）AWS Signature V4 签名请求。
     *
     * @param method "PUT" 或 "GET"
     * @param endpoint 例如 "https://s3.amazonaws.com" 或 "https://<account>.r2.cloudflarestorage.com"
     * @param bucket 存储桶名称
     * @param objectKey 对象路径（如 "RecordExpenses/record-expenses-sync.zip"）
     * @param region 区域（如 "auto"、"us-east-1"、"cn-hangzhou"）
     * @param accessKey AccessKey ID
     * @param secretKey SecretAccessKey
     * @param payloadBytes 请求体字节数组（GET 传空数组）
     * @param amzDate ISO8601 基本格式 UTC 时间（如 "20261106T120000Z"）
     */
    @JvmStatic
    fun signS3Request(
        method: String,
        endpoint: String,
        bucket: String,
        objectKey: String,
        region: String,
        accessKey: String,
        secretKey: String,
        payloadBytes: ByteArray,
        amzDate: String
    ): S3SignedRequest {
        val cleanEndpoint = endpoint.trim().trimEnd('/')
        val uri = URI(cleanEndpoint)
        val host = if (uri.port > 0 && uri.port != 80 && uri.port != 443) {
            "${uri.host}:${uri.port}"
        } else {
            uri.host
        }
        val cleanBucket = bucket.trim().trim('/')
        val cleanKey = objectKey.trim().trimStart('/').ifEmpty { DEFAULT_REMOTE_PATH }
        val basePath = uri.path?.trimEnd('/') ?: ""
        val canonicalUri = "$basePath/$cleanBucket/$cleanKey".replace("//", "/")
        val fullUrl = "${uri.scheme}://$host$canonicalUri"

        val payloadHash = sha256Hex(payloadBytes)
        val dateStamp = amzDate.take(8)
        val cleanRegion = region.trim().ifEmpty { "auto" }

        val canonicalHeaders =
            "host:$host\n" +
            "x-amz-content-sha256:$payloadHash\n" +
            "x-amz-date:$amzDate\n"
        val signedHeaders = "host;x-amz-content-sha256;x-amz-date"
        val canonicalRequest = listOf(
            method.uppercase(Locale.US),
            canonicalUri,
            "",
            canonicalHeaders,
            signedHeaders,
            payloadHash
        ).joinToString("\n")

        val credentialScope = "$dateStamp/$cleanRegion/s3/aws4_request"
        val stringToSign = listOf(
            "AWS4-HMAC-SHA256",
            amzDate,
            credentialScope,
            sha256Hex(canonicalRequest.toByteArray(StandardCharsets.UTF_8))
        ).joinToString("\n")

        val signingKey = deriveS3SigningKey(secretKey.trim(), dateStamp, cleanRegion, "s3")
        val signature = hmacSha256Hex(signingKey, stringToSign)
        val authorization =
            "AWS4-HMAC-SHA256 Credential=${accessKey.trim()}/$credentialScope, " +
            "SignedHeaders=$signedHeaders, Signature=$signature"

        return S3SignedRequest(
            url = fullUrl,
            hostHeader = host,
            amzDate = amzDate,
            payloadSha256 = payloadHash,
            authorizationHeader = authorization
        )
    }

    /** 计算账单跨设备唯一业务指纹（防止多端合并时重复入库同一笔账单）。 */
    @JvmStatic
    fun expenseFingerprint(
        dateText: String?,
        type: Int,
        category: String?,
        amount: Double,
        note: String?,
        ledgerName: String?
    ): String {
        val cents = MoneyMath.toCents(amount)
        val raw = listOf(
            dateText?.trim().orEmpty(),
            type.toString(),
            category?.trim().orEmpty(),
            cents.toString(),
            note?.trim().orEmpty(),
            ledgerName?.trim().orEmpty()
        ).joinToString("|")
        return sha256Hex(raw.toByteArray(StandardCharsets.UTF_8))
    }

    /** 计算手帐/灵感跨设备唯一业务指纹。 */
    @JvmStatic
    fun journalFingerprint(
        journalDate: String?,
        kind: String?,
        content: String?
    ): String {
        val raw = listOf(
            journalDate?.trim().orEmpty(),
            kind?.trim().orEmpty(),
            content?.trim().orEmpty()
        ).joinToString("|")
        return sha256Hex(raw.toByteArray(StandardCharsets.UTF_8))
    }

    @JvmStatic
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xff))
        }
        return sb.toString()
    }

    private fun deriveS3SigningKey(
        secretKey: String,
        dateStamp: String,
        regionName: String,
        serviceName: String
    ): ByteArray {
        val kSecret = ("AWS4$secretKey").toByteArray(StandardCharsets.UTF_8)
        val kDate = hmacSha256(kSecret, dateStamp)
        val kRegion = hmacSha256(kDate, regionName)
        val kService = hmacSha256(kRegion, serviceName)
        return hmacSha256(kService, "aws4_request")
    }

    private fun hmacSha256(key: ByteArray, data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
    }

    private fun hmacSha256Hex(key: ByteArray, data: String): String {
        val bytes = hmacSha256(key, data)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xff))
        }
        return sb.toString()
    }
}
