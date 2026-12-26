package com.example.recordexpenses

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

internal object ArchiveIO {
    const val MAX_ZIP = 32 * 1024 * 1024
    const val MAX_TEXT = 8 * 1024 * 1024
    const val MAX_TOTAL = 64 * 1024 * 1024
    const val MAX_LOCAL = 512 * 1024 * 1024
    private const val MAX_ENTRIES = 4096

    fun imageName(name: String): String {
        require(name.isNotBlank() && name != "." && name != ".." &&
            name.none { it == '/' || it == '\\' || it.isISOControl() }) { "图片文件名不合法" }
        return name
    }

    fun copy(input: InputStream, output: OutputStream, limit: Int): Int {
        val buffer = ByteArray(8192)
        var size = 0
        while (true) {
            val n = input.read(buffer)
            if (n == -1) break
            size += n
            require(size <= limit) { "文件超过大小限制，已停止处理" }
            output.write(buffer, 0, n)
        }
        return size
    }

    fun read(input: InputStream, limit: Int = MAX_ZIP): ByteArray {
        val output = ByteArrayOutputStream()
        copy(input, output, limit)
        return output.toByteArray()
    }

    fun unpack(bytes: ByteArray, sync: Boolean = false, image: (String) -> OutputStream): Map<String, String> {
        require(bytes.size in 22..MAX_ZIP) { "备份为空或超过 32 MiB" }
        // 本应用写出的普通 ZIP 无尾注；拒绝被截断的下载。
        val tail = bytes.size - 22
        require(bytes[tail] == 80.toByte() && bytes[tail+1] == 75.toByte() &&
            bytes[tail+2] == 5.toByte() && bytes[tail+3] == 6.toByte()) { "备份文件不完整" }
        return unpackStream(bytes.inputStream(), sync, MAX_TOTAL, image)
    }

    fun unpackStream(input: InputStream, sync: Boolean = false, limit: Int = MAX_LOCAL,
                     image: (String) -> OutputStream): Map<String, String> {
        val texts = mutableMapOf<String, String>()
        val seen = HashSet<String>()
        var remaining = limit
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                require(seen.add(name) && seen.size <= MAX_ENTRIES) { "备份条目重复或过多" }
                when {
                    (if (sync) name == "sync.json" else name in setOf("expenses.csv", "journals.json", "expenses-v2.json", AssetBooks.ENTRY)) -> {
                        val data = read(zip, minOf(MAX_TEXT, remaining))
                        remaining -= data.size
                        texts[name] = data.decodeToString(throwOnInvalidSequence = true)
                    }
                    name.startsWith("images/") && !entry.isDirectory -> {
                        image(imageName(name.removePrefix("images/"))).use {
                            remaining -= copy(zip, it, remaining)
                        }
                    }
                    else -> error("无法识别备份条目")
                }
                zip.closeEntry()
            }
            // ZipInputStream 在中央目录处就会停止；读到加密流 EOF 才验证了最后一段。
            val tailBuffer = ByteArray(8192)
            var trailing = 0L
            while (true) {
                val n = input.read(tailBuffer)
                if (n < 0) break
                trailing += n
                require(trailing <= MAX_TEXT) { "备份目录过大" }
            }
        }
        if (sync) require(!texts["sync.json"].isNullOrBlank()) { "云端缺少同步清单" }
        else require(!texts["expenses.csv"].isNullOrBlank() && !texts["journals.json"].isNullOrBlank()) {
            "缺少账单或手帐，未执行恢复"
        }
        return texts
    }
}
