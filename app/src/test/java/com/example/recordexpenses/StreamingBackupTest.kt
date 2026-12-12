package com.example.recordexpenses

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StreamingBackupTest {
    private val password = "stream test password"

    @Test fun accepts512MiBButStopsBeforeWritingExtraData() {
        // 无需在测试机占用半个 GiB 的堆或磁盘。
        val encrypted = ByteArrayOutputStream()
        ZipOutputStream(BackupCipher.encryptingStream(encrypted, password)).use { zip ->
            for (name in listOf("expenses.csv", "journals.json")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write("[]".toByteArray())
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("images/boundary.jpg"))
            val block = ByteArray(65536)
            repeat(ArchiveIO.MAX_LOCAL / block.size - 1) { zip.write(block) }
            zip.write(block, 0, block.size - 4)
            zip.closeEntry()
        }
        var size = 0L
        val sink = object : OutputStream() {
            override fun write(b: Int) { size++ }
            override fun write(b: ByteArray, off: Int, len: Int) { size += len }
        }
        fun restore(limit: Int) {
            val input = BackupCipher.decryptingStream(encrypted.toByteArray().inputStream(), password)
            ArchiveIO.unpackStream(input, limit = limit) { sink }
        }
        restore(ArchiveIO.MAX_LOCAL)
        assertEquals(ArchiveIO.MAX_LOCAL - 4L, size)
        size = 0
        assertThrows(IllegalArgumentException::class.java) { restore(ArchiveIO.MAX_LOCAL - 1) }
        assertTrue(size <= ArchiveIO.MAX_LOCAL - 5L)
    }

    @Test fun roundTripAboveLegacyLimit() {
        val file = File.createTempFile("stream-test", ".rebk")
        val image = File.createTempFile("stream-test", ".bin")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val random = Random(100)
            val buffer = ByteArray(65536)
            file.outputStream().use { out ->
                ZipOutputStream(BackupCipher.encryptingStream(out, password)).use { zip ->
                    for (name in listOf("expenses.csv", "journals.json")) {
                        zip.putNextEntry(ZipEntry(name))
                        zip.write("[]".toByteArray())
                        zip.closeEntry()
                    }
                    zip.putNextEntry(ZipEntry("images/receipt.jpg"))
                    repeat(544) {
                        random.nextBytes(buffer)
                        digest.update(buffer)
                        zip.write(buffer)
                    }
                    zip.closeEntry()
                }
            }
            assertTrue(file.length() > ArchiveIO.MAX_ZIP)
            file.inputStream().use { input ->
                ArchiveIO.unpackStream(BackupCipher.decryptingStream(input, password)) { image.outputStream() }
            }
            val actual = MessageDigest.getInstance("SHA-256")
            image.forEachBlock { bytes, n -> actual.update(bytes, 0, n) }
            assertArrayEquals(digest.digest(), actual.digest())
        } finally {
            file.delete()
            image.delete()
        }
    }

    @Test fun rejectsMissingFinalTag() {
        val output = ByteArrayOutputStream()
        ZipOutputStream(BackupCipher.encryptingStream(output, password)).use { zip ->
            for (name in listOf("expenses.csv", "journals.json")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write("[]".toByteArray())
                zip.closeEntry()
            }
        }
        val bytes = output.toByteArray().copyOf(output.size() - 1)
        assertThrows(IOException::class.java) {
            ArchiveIO.unpackStream(BackupCipher.decryptingStream(bytes.inputStream(), password)) { ByteArrayOutputStream() }
        }
    }
}
