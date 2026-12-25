package com.example.recordexpenses

import com.example.recordexpenses.model.Expense
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AssetBooksTest {
    @Test fun legacyDoesNotReplayRowsAndIsolatedBalancesIncludeTransfers() {
        val book = AssetBooks.legacy("""{"opening":{"现金流":0,"银行卡":450},"rows":[[123]]}""")
        fun row(id: Long, kind: Int, cents: Long) = Expense().apply {
            ledgerId = id
            type = kind
            amountCents = cents
        }
        val rows = listOf(row(1, 1, 40), row(1, 0, 5), row(2, 0, 900),
            row(1, 2, 20).apply { accountName = "银行卡"; toLedgerId = 2L },
            row(2, 2, 9).apply { toLedgerId = 1L })
        assertEquals(mapOf("现金流" to 44L, "银行卡" to 430L), book.balances(1, rows))
    }

    @Test fun encryptedArchivePreservesOpeningBalances() {
        val expected = mapOf("账本" to Opening("现金", mapOf("现金" to -5L, "卡" to 500L)))
        val bytes = ByteArrayOutputStream()
        val password = "local test password"
        ZipOutputStream(BackupCipher.encryptingStream(bytes, password)).use { zip ->
            for ((name, text) in mapOf("expenses.csv" to "header", "journals.json" to "[]",
                AssetBooks.ENTRY to AssetBooks.encode(expected))) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        val decrypted = BackupCipher.decryptingStream(bytes.toByteArray().inputStream(), password)
        val texts = ArchiveIO.unpackStream(decrypted) { error("unexpected image") }
        assertEquals(expected, AssetBooks.decode(texts.getValue(AssetBooks.ENTRY)))
    }

    @Test fun invalidBalancesAreRejected() {
        for (text in listOf("""{"opening":{"现金流":1.25}}""", """{"opening":{}}""")) {
            assertTrue(runCatching { AssetBooks.legacy(text) }.isFailure)
        }
    }
}
