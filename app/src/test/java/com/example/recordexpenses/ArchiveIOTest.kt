package com.example.recordexpenses

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveIOTest {
    @Test fun csvDecodesUtf8WithOrWithoutBomAndGbk() {
        val csv = "日期,分类,类型,金额,备注\n2026-04-01,餐饮,支出,10,午饭"
        assertEquals(csv, DataTransferManager.decodeCsvBytes(csv.toByteArray()))
        assertEquals(csv, DataTransferManager.decodeCsvBytes(("\uFEFF" + csv).toByteArray()))
        assertEquals(csv, DataTransferManager.decodeCsvBytes(csv.toByteArray(charset("GBK"))))
        assertThrows(IllegalArgumentException::class.java) {
            DataTransferManager.decodeCsvBytes(byteArrayOf(0x81.toByte()))
        }
    }

    private fun zip(vararg entries: String): ByteArray {
        val data = ByteArrayOutputStream()
        ZipOutputStream(data).use { out ->
            entries.forEach {
                out.putNextEntry(ZipEntry(it))
                out.write("[]".toByteArray())
                out.closeEntry()
            }
        }
        return data.toByteArray()
    }

    private fun unpack(data: ByteArray) = ArchiveIO.unpack(data) { ByteArrayOutputStream() }

    @Test fun acceptsLegacyArchive() {
        assertEquals(2, unpack(zip("expenses.csv", "journals.json", "images/a.png")).size)
    }

    @Test fun rejectsIncompleteOrEmptyArchives() {
        val valid = zip("expenses.csv", "journals.json")
        for (data in listOf(byteArrayOf(), zip(), zip("expenses.csv"), valid.copyOf(valid.size - 1))) {
            assertThrows(IllegalArgumentException::class.java) { unpack(data) }
        }
    }

    @Test fun rejectsUnsafeImageNames() {
        for (name in listOf("../x", "..", "a/b", "a\\b", ".")) {
            assertThrows(IllegalArgumentException::class.java) {
                unpack(zip("expenses.csv", "journals.json", "images/$name"))
            }
        }
    }

    @Test fun enforcesReadLimit() {
        assertEquals(16, ArchiveIO.read(ByteArray(16).inputStream(), 16).size)
        assertThrows(IllegalArgumentException::class.java) {
            ArchiveIO.read(ByteArray(17).inputStream(), 16)
        }
    }

    @Test fun invalidTimeDoesNotFallBackToMidnight() {
        assertFalse(CsvExpenseParser.parse("2026-04-01 26:00:00,餐饮,支出,10,午饭").success)
        assertFalse(CsvExpenseParser.parse("2026-04-01x,餐饮,支出,10,午饭").success)
        assertTrue(CsvExpenseParser.parse("2026-04-01 09:31,餐饮,支出,10,午饭").success)
    }

    @Test fun refusesInvalidAmountsAndTruncatedNotes() {
        for (amount in listOf("1e999", "0.001", "1.999", "NaN", "0", "-1")) {
            assertFalse(CsvExpenseParser.parse("2026-04-01,餐饮,支出,$amount,饭").success)
        }
        assertFalse(CsvExpenseParser.parse("2026-04-01,餐饮,支出,2,\"饭").success)
    }
}
