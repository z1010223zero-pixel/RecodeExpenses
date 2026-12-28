package com.example.recordexpenses.sync

import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.domain.CloudSyncPolicy
import com.example.recordexpenses.ArchiveIO
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 原生多协议云存储网络客户端（无第三方重型 SDK 依赖）：
 * - 支持坚果云 WebDAV（`https://dav.jianguoyun.com/dav/`）与任意自定义 WebDAV（Nextcloud / 群晖 NAS / Alist）
 * - 支持 S3 兼容对象存储（AWS S3 / Cloudflare R2 / 阿里云 OSS / 腾讯云 COS / MinIO，基于 AWS Signature V4）
 */
object CloudStorageClient {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    data class RemoteArchive(val bytes: ByteArray, val etag: String?)

    private fun connection(address: String): HttpURLConnection {
        val url = URL(address)
        require(url.protocol == "https" && url.userInfo == null && url.host.isNotBlank()) {
            "云同步必须使用 HTTPS"
        }
        return (url.openConnection() as HttpURLConnection).apply { useCaches = false }
    }

    private fun HttpURLConnection.protectUpload(previous: RemoteArchive?) {
        if (previous == null) {
            setRequestProperty("If-None-Match", "*")
        } else {
            val tag = previous.etag
            require(tag != null && tag.startsWith('"') && tag.endsWith('"')) {
                "服务器未提供强 ETag，已停止覆盖，可使用仅拉取"
            }
            setRequestProperty("If-Match", tag)
        }
    }

    /** 上传同步归档字节流到用户配置的云存储。 */
    @JvmStatic
    fun uploadArchive(config: ProfileStore.CloudSyncConfig, zipBytes: ByteArray, previous: RemoteArchive?) {
        if (!config.isConfigured) {
            throw IllegalStateException("请先完成云同步连接配置")
        }
        if (ProfileStore.CLOUD_PROTOCOL_S3 == config.protocol) {
            uploadS3(config, zipBytes, previous)
        } else {
            uploadWebDav(config, zipBytes, previous)
        }
    }

    /**
     * 从云存储下载同步归档字节流。
     * 若远端尚无备份文件（HTTP 404），返回 null，表示首次同步可直接上传。
     */
    @JvmStatic
    fun downloadArchiveIfExists(config: ProfileStore.CloudSyncConfig): RemoteArchive? {
        if (!config.isConfigured) {
            throw IllegalStateException("请先完成云同步连接配置")
        }
        return if (ProfileStore.CLOUD_PROTOCOL_S3 == config.protocol) {
            downloadS3(config)
        } else {
            downloadWebDav(config)
        }
    }

    internal fun uploadWebDav(
        config: ProfileStore.CloudSyncConfig,
        zipBytes: ByteArray,
        previous: RemoteArchive?,
        opener: (String) -> HttpURLConnection = ::connection
    ) {
        val authHeader = CloudSyncPolicy.buildBasicAuthHeader(config.username, config.secret)
        // 逐级发送 MKCOL 确保远端文件夹已创建（如 /RecordExpenses/）
        val parentDirs = CloudSyncPolicy.resolveWebDavParentDirectoryUrls(
            config.endpoint,
            config.remotePath + ".sync-v1"
        )
        for (dirUrl in parentDirs) {
            try {
                val conn = opener(dirUrl).apply {
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "MKCOL"
                    setRequestProperty("Authorization", authHeader)
                }
                try { conn.responseCode } finally { conn.disconnect() }
            } catch (_: Exception) {
                // 部分 WebDAV 服务端对已存在目录返回 405 或不支持标准 MKCOL，忽略并继续 PUT
            }
        }

        val fileUrl = CloudSyncPolicy.resolveWebDavFileUrl(config.endpoint, config.remotePath + ".sync-v1")
        val conn = opener(fileUrl).apply {
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "PUT"
            protectUpload(previous)
            doOutput = true
            setFixedLengthStreamingMode(zipBytes.size)
            setRequestProperty("Authorization", authHeader)
            setRequestProperty("Content-Type", "application/octet-stream")
        }
        try {
            conn.outputStream.use { out ->
                out.write(zipBytes)
                out.flush()
            }
            val code = conn.responseCode
            if (code == 412 || code == 409) error("云端文件已更改，请重新同步")
            if (code !in 200..299) {
                throw IllegalStateException("WebDAV 上传失败（HTTP $code）")
            }
        } finally {
            conn.disconnect()
        }
    }

    internal fun downloadWebDav(
        config: ProfileStore.CloudSyncConfig,
        opener: (String) -> HttpURLConnection = ::connection
    ): RemoteArchive? {
        val authHeader = CloudSyncPolicy.buildBasicAuthHeader(config.username, config.secret)
        val fileUrl = CloudSyncPolicy.resolveWebDavFileUrl(config.endpoint, config.remotePath + ".sync-v1")
        val conn = opener(fileUrl).apply {
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("Authorization", authHeader)
        }
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return null
            }
            if (code !in 200..299) {
                throw IllegalStateException("WebDAV 下载失败（HTTP $code）")
            }
            check(code == 200) { "云端备份响应不完整" }
            val data = conn.inputStream.use { ArchiveIO.read(it, com.example.recordexpenses.BackupCipher.MAX_BYTES) }
            require(data.isNotEmpty()) { "云端备份为空，未覆盖" }
            return RemoteArchive(data, conn.getHeaderField("ETag"))
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadS3(config: ProfileStore.CloudSyncConfig, zipBytes: ByteArray, previous: RemoteArchive?) {
        val signed = CloudSyncPolicy.signS3Request(
            method = "PUT",
            endpoint = config.endpoint,
            bucket = config.bucket,
            objectKey = config.remotePath + ".sync-v1",
            region = config.region,
            accessKey = config.username,
            secretKey = config.secret,
            payloadBytes = zipBytes,
            amzDate = currentAmzDate(),
            useVirtualHostedStyle = config.useVirtualHostedStyle
        )
        val conn = connection(signed.url).apply {
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "PUT"
            protectUpload(previous)
            doOutput = true
            setFixedLengthStreamingMode(zipBytes.size)
            setRequestProperty("Host", signed.hostHeader)
            setRequestProperty("x-amz-date", signed.amzDate)
            setRequestProperty("x-amz-content-sha256", signed.payloadSha256)
            setRequestProperty("Authorization", signed.authorizationHeader)
            setRequestProperty("Content-Type", "application/octet-stream")
        }
        try {
            conn.outputStream.use { out ->
                out.write(zipBytes)
                out.flush()
            }
            val code = conn.responseCode
            if (code == 412 || code == 409) error("云端文件已更改，请重新同步")
            if (code !in 200..299) {
                throw IllegalStateException("S3 上传失败（HTTP $code）")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadS3(config: ProfileStore.CloudSyncConfig): RemoteArchive? {
        val signed = CloudSyncPolicy.signS3Request(
            method = "GET",
            endpoint = config.endpoint,
            bucket = config.bucket,
            objectKey = config.remotePath + ".sync-v1",
            region = config.region,
            accessKey = config.username,
            secretKey = config.secret,
            payloadBytes = ByteArray(0),
            amzDate = currentAmzDate(),
            useVirtualHostedStyle = config.useVirtualHostedStyle
        )
        val conn = connection(signed.url).apply {
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("Host", signed.hostHeader)
            setRequestProperty("x-amz-date", signed.amzDate)
            setRequestProperty("x-amz-content-sha256", signed.payloadSha256)
            setRequestProperty("Authorization", signed.authorizationHeader)
        }
        try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return null
            }
            if (code !in 200..299) {
                throw IllegalStateException("S3 下载失败（HTTP $code）")
            }
            check(code == 200) { "云端备份响应不完整" }
            val data = conn.inputStream.use { ArchiveIO.read(it, com.example.recordexpenses.BackupCipher.MAX_BYTES) }
            require(data.isNotEmpty()) { "云端备份为空，未覆盖" }
            return RemoteArchive(data, conn.getHeaderField("ETag"))
        } finally {
            conn.disconnect()
        }
    }

    private fun currentAmzDate(): String {
        val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

}
