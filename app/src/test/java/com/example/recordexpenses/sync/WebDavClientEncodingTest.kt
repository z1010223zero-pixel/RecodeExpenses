package com.example.recordexpenses.sync

import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.domain.CloudSyncPolicy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

class WebDavClientEncodingTest {

    /**
     * 轻量级 Socket 直连 HttpURLConnection 适配器：
     * 用于在纯 JVM 单测中发送真实 HTTP/1.1 报文（支持 WebDAV MKCOL、PUT、GET），
     * 验证发往服务端的真实请求行路径不被截断、不发生二次编码。
     */
    private class RawHttpConnection(url: URL) : HttpURLConnection(url) {
        private val reqHeaders = linkedMapOf<String, String>()
        private val bodyOut = ByteArrayOutputStream()
        private var customMethod: String = "GET"
        private var requestSent = false
        private val respHeaders = linkedMapOf<String, String>()
        private var respBody: ByteArray = ByteArray(0)

        override fun setRequestMethod(method: String) {
            customMethod = method
        }

        override fun getRequestMethod(): String = customMethod

        override fun setRequestProperty(key: String, value: String) {
            reqHeaders[key] = value
        }

        override fun getOutputStream(): OutputStream = bodyOut

        override fun connect() {
            if (requestSent) return
            requestSent = true
            val port = if (url.port > 0) url.port else 80
            val target = url.file.ifEmpty { "/" }
            val bodyBytes = if (doOutput) bodyOut.toByteArray() else ByteArray(0)
            Socket(url.host, port).use { socket ->
                socket.soTimeout = 5000
                val out = socket.getOutputStream()
                val sb = StringBuilder()
                sb.append("$customMethod $target HTTP/1.1\r\n")
                sb.append("Host: ${url.host}:$port\r\n")
                sb.append("Connection: close\r\n")
                reqHeaders.forEach { (k, v) -> sb.append("$k: $v\r\n") }
                if (bodyBytes.isNotEmpty() || customMethod == "PUT") {
                    sb.append("Content-Length: ${bodyBytes.size}\r\n")
                }
                sb.append("\r\n")
                out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
                if (bodyBytes.isNotEmpty()) {
                    out.write(bodyBytes)
                }
                out.flush()

                val input = BufferedInputStream(socket.getInputStream())
                val statusLine = readAsciiLine(input)
                responseCode = statusLine.split(" ")[1].toInt()
                while (true) {
                    val line = readAsciiLine(input)
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        val name = line.substring(0, idx).trim().lowercase(Locale.US)
                        val value = line.substring(idx + 1).trim()
                        respHeaders[name] = value
                    }
                }
                respBody = input.readBytes()
            }
        }

        override fun getResponseCode(): Int {
            connect()
            return responseCode
        }

        override fun getInputStream(): InputStream {
            connect()
            return ByteArrayInputStream(respBody)
        }

        override fun getHeaderField(name: String?): String? {
            connect()
            return name?.lowercase(Locale.US)?.let { respHeaders[it] }
        }

        override fun disconnect() {}
        override fun usingProxy(): Boolean = false
    }

    private companion object {
        fun readAsciiLine(input: InputStream): String {
            val buf = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b == -1 || b == '\n'.code) break
                if (b != '\r'.code) buf.write(b)
            }
            return buf.toString(StandardCharsets.US_ASCII.name())
        }
    }

    @Test
    fun webDavPolicyEncodesSegmentsWithoutDoubleEncodingEndpoint() {
        val endpoint = "https://dav.example.com/dav/%E4%B8%AA%E4%BA%BA/"
        val remotePath = "/账本 2026//旅行 #1?a=b&c+d/备份 100%.zip"

        val dirs = CloudSyncPolicy.resolveWebDavParentDirectoryUrls(endpoint, remotePath)
        assertEquals(
            listOf(
                "https://dav.example.com/dav/%E4%B8%AA%E4%BA%BA/%E8%B4%A6%E6%9C%AC%202026/",
                "https://dav.example.com/dav/%E4%B8%AA%E4%BA%BA/%E8%B4%A6%E6%9C%AC%202026/%E6%97%85%E8%A1%8C%20%231%3Fa%3Db%26c%2Bd/"
            ),
            dirs
        )

        val fileUrl = CloudSyncPolicy.resolveWebDavFileUrl(endpoint, remotePath)
        assertEquals(
            "https://dav.example.com/dav/%E4%B8%AA%E4%BA%BA/%E8%B4%A6%E6%9C%AC%202026/%E6%97%85%E8%A1%8C%20%231%3Fa%3Db%26c%2Bd/%E5%A4%87%E4%BB%BD%20100%25.zip",
            fileUrl
        )
    }

    @Test
    fun mockWebDavServerHandlesChineseSpacesReservedCharsAndSimplePathsEndToEnd() {
        val requests = CopyOnWriteArrayList<Pair<String, String>>()
        val createdDirs = ConcurrentHashMap.newKeySet<String>()
        val files = ConcurrentHashMap<String, ByteArray>()
        val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val pool = Executors.newCachedThreadPool()

        pool.execute {
            while (!serverSocket.isClosed) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                pool.execute {
                    client.use { sock ->
                        val input = BufferedInputStream(sock.getInputStream())
                        val requestLine = readAsciiLine(input)
                        val parts = requestLine.split(" ")
                        if (parts.size < 2) return@use
                        val method = parts[0]
                        val rawTarget = parts[1]
                        var contentLength = 0
                        while (true) {
                            val line = readAsciiLine(input)
                            if (line.isEmpty()) break
                            val idx = line.indexOf(':')
                            if (idx > 0 && line.substring(0, idx).trim().equals("content-length", true)) {
                                contentLength = line.substring(idx + 1).trim().toIntOrNull() ?: 0
                            }
                        }
                        val reqBody = ByteArray(contentLength)
                        var read = 0
                        while (read < contentLength) {
                            val n = input.read(reqBody, read, contentLength - read)
                            if (n <= 0) break
                            read += n
                        }
                        requests.add(method to rawTarget)

                        val out = sock.getOutputStream()
                        when (method) {
                            "MKCOL" -> {
                                createdDirs.add(rawTarget)
                                out.write("HTTP/1.1 201 Created\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            }
                            "PUT" -> {
                                val parentDir = rawTarget.substringBeforeLast('/') + "/"
                                if (parentDir != "/dav/" && parentDir !in createdDirs) {
                                    out.write("HTTP/1.1 409 Conflict\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                } else {
                                    files[rawTarget] = reqBody
                                    out.write("HTTP/1.1 201 Created\r\nETag: \"etag-1\"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                }
                            }
                            "GET" -> {
                                val data = files[rawTarget]
                                if (data == null) {
                                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                } else {
                                    out.write("HTTP/1.1 200 OK\r\nETag: \"etag-1\"\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n".toByteArray())
                                    out.write(data)
                                }
                            }
                            else -> {
                                out.write("HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            }
                        }
                        out.flush()
                    }
                }
            }
        }

        try {
            val opener: (String) -> HttpURLConnection = { address -> RawHttpConnection(URL(address)) }
            val baseEndpoint = "http://127.0.0.1:${serverSocket.localPort}/dav/"

            // 1. 中文 + 空格 + 保留字符 (# ? & + %) 组合路径
            val complexPath = "我的 账本/旅行 #1?k=v&x+y/同步 100%.zip"
            val complexConfig = ProfileStore.CloudSyncConfig(
                ProfileStore.CLOUD_PROTOCOL_WEBDAV,
                baseEndpoint,
                "user",
                "pass",
                "",
                "auto",
                complexPath,
                false,
                "",
                ""
            )
            val payload = "webdav-encoded-payload".toByteArray()
            assertNull(CloudStorageClient.downloadWebDav(complexConfig, opener))
            CloudStorageClient.uploadWebDav(complexConfig, payload, null, opener)
            val downloaded = CloudStorageClient.downloadWebDav(complexConfig, opener)

            assertNotNull(downloaded)
            assertArrayEquals(payload, downloaded!!.bytes)
            assertEquals("\"etag-1\"", downloaded.etag)

            val expectedDir1 = "/dav/%E6%88%91%E7%9A%84%20%E8%B4%A6%E6%9C%AC/"
            val expectedDir2 = "$expectedDir1%E6%97%85%E8%A1%8C%20%231%3Fk%3Dv%26x%2By/"
            val expectedFile = "${expectedDir2}%E5%90%8C%E6%AD%A5%20100%25.zip.sync-v1"
            assertTrue(requests.contains("MKCOL" to expectedDir1))
            assertTrue(requests.contains("MKCOL" to expectedDir2))
            assertTrue(requests.contains("PUT" to expectedFile))
            assertEquals(2, requests.count { it == ("GET" to expectedFile) })

            // 2. 已有简单路径无二次错误编码且正常往返
            val simpleConfig = ProfileStore.CloudSyncConfig(
                ProfileStore.CLOUD_PROTOCOL_WEBDAV,
                baseEndpoint,
                "user",
                "pass",
                "",
                "auto",
                "RecordExpenses/sub/record-expenses-sync.zip",
                false,
                "",
                ""
            )
            val simplePayload = "simple-payload".toByteArray()
            CloudStorageClient.uploadWebDav(simpleConfig, simplePayload, null, opener)
            val simpleDownloaded = CloudStorageClient.downloadWebDav(simpleConfig, opener)
            assertNotNull(simpleDownloaded)
            assertArrayEquals(simplePayload, simpleDownloaded!!.bytes)
            val expectedSimpleFile = "/dav/RecordExpenses/sub/record-expenses-sync.zip.sync-v1"
            assertTrue(requests.contains("PUT" to expectedSimpleFile))
            assertTrue(requests.contains("GET" to expectedSimpleFile))
        } finally {
            serverSocket.close()
            pool.shutdownNow()
        }
    }
}
