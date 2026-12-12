package com.example.recordexpenses

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recordexpenses.database.DatabaseProvider
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Date
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CommercialReadinessTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = DatabaseProvider.getDatabase(context)
    private val manager = BackupArchiveManager(context)

    @Test fun encryptedFileExportAndRestore() {
        val store = ProfileStore(context)
        val prefs = context.getSharedPreferences("secure_prefs", Context.MODE_PRIVATE)
        val original = prefs.getString("backup_password.gcm", null)
        val password = UUID.randomUUID().toString()
        val file = File(context.cacheDir, UUID.randomUUID().toString() + ".rebk")
        val uri = Uri.fromFile(file)
        val note = UUID.randomUUID().toString()
        val row = Expense("交通", 12.34, 0, Date(), note)
        row.ledgerId = ExpenseRepository(context).resolveWriteLedgerId()
        val id = db.expenseDao().insertExpense(row)
        try {
            store.setBackupPassword(password)
            manager.exportBackupZip(uri)
            assertEquals("REBK0002", String(file.readBytes(), 0, 8, Charsets.US_ASCII))
            db.expenseDao().deleteExpense(id)
            store.setBackupPassword("wrong-" + password)
            assertTrue(runCatching { manager.restoreBackupZip(uri) }.isFailure)
            assertFalse(db.expenseDao().allExpenses.any { it.note == note })
            store.setBackupPassword(password)
            assertEquals(1, manager.restoreBackupZip(uri).expenseCount)
            assertEquals(1234L, db.expenseDao().allExpenses.single { it.note == note }.amountCents)
            val legacy = manager.buildBackupZipBytes().first
            file.writeBytes(BackupCipher.encrypt(legacy, password))
            assertEquals(0, manager.restoreBackupZip(uri).expenseCount)
        } finally {
            prefs.edit().putString("backup_password.gcm", original).apply()
            file.delete()
        }
    }

    @Test fun csvExportReimportsChineseAndQuotedMultilineNotes() {
        val repo = ExpenseRepository(context)
        val transfer = DataTransferManager(context)
        val note = "下午茶,咖啡\n第二杯\"半价\""
        val expense = Expense("餐饮", 11.25, 0, Date(), note)
        expense.ledgerId = repo.resolveWriteLedgerId()
        val csv = transfer.buildFullCsvString(listOf(expense))
        assertEquals(1, transfer.importFromCsvBytes(csv.toByteArray()))
        assertTrue(db.expenseDao().allExpenses.any { it.category == "餐饮" && it.note == note })
    }

    @Test fun encryptedCredentialsMigrateAndBindToEndpoint() {
        val prefs = context.getSharedPreferences("credential-test", Context.MODE_PRIVATE)
        val url = "https://example.org"
        prefs.edit().clear().putString("legacy", "test-value").apply()
        assertEquals("test-value", CredentialStore.read(prefs, "legacy", url))
        assertFalse(prefs.contains("legacy"))
        assertTrue(prefs.contains("legacy.gcm"))
        assertEquals("", CredentialStore.read(prefs, "legacy", "https://different.example"))
        assertEquals("test-value", CredentialStore.read(prefs, "legacy", url))
        CredentialStore.save(prefs, "legacy", "", url)
        assertFalse(prefs.contains("legacy.gcm"))
    }

    @Test fun transferAndIdenticalPaymentsRoundTripWithReceipts() {
        val repo = ExpenseRepository(context)
        val marker = UUID.randomUUID().toString()
        val origin = repo.resolveWriteLedgerId()
        val destination = repo.createLedger("目标 " + marker.take(6))
        val date = Date(1700000000123)
        val file = File(context.filesDir, "images/$marker.jpg")
        file.parentFile!!.mkdirs()
        file.writeBytes(byteArrayOf(3, 2, 1))
        val ids = (0..2).map { i ->
            val entry = Expense(if (i == 2) "转账" else "餐饮", 8.32, if (i == 2) 2 else 0, date, marker)
            entry.ledgerId = origin
            entry.accountName = "现金"
            entry.tags = "测试,标签"
            if (i == 2) entry.toLedgerId = destination
            db.expenseDao().insertExpense(entry)
        }
        db.expenseImageDao().insertExpenseImages(listOf(
            ExpenseImage(ids.last(), Uri.fromFile(file).toString(), 0, "")
        ))
        val bytes = manager.buildBackupZipBytes().first
        db.expenseImageDao().deleteByExpenseId(ids.last())
        ids.forEach { db.expenseDao().deleteExpense(it) }
        assertTrue(file.delete())
        assertEquals(3, manager.mergeFromZipBytes(bytes).expenseCount)
        assertEquals(0, manager.mergeFromZipBytes(bytes).expenseCount)
        val restored = db.expenseDao().allExpenses.filter { it.note == marker }
        assertEquals(3, restored.size)
        val transfer = restored.single { it.type == 2 }
        assertEquals(destination, transfer.toLedgerId!!)
        assertEquals(date, transfer.date)
        assertEquals("现金", transfer.accountName)
        assertEquals("测试,标签", transfer.tags)
        assertEquals(Uri.fromFile(file).toString(), db.expenseImageDao().getByExpenseId(transfer.id).single().uri)
        assertArrayEquals(byteArrayOf(3, 2, 1), file.readBytes())
    }

    @Test fun invalidJournalRollsBackExpenseAndLedger() {
        val marker = UUID.randomUUID().toString()
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { out ->
            out.putNextEntry(ZipEntry("expenses.csv"))
            out.write("日期,分类,类型,金额,备注,账本,标签\n2026-04-01,餐饮,支出,7,$marker,$marker,\n".toByteArray())
            out.closeEntry()
            out.putNextEntry(ZipEntry("journals.json"))
            out.write("[{}]".toByteArray())
            out.closeEntry()
        }
        assertTrue(runCatching { manager.mergeFromZipBytes(bytes.toByteArray()) }.isFailure)
        assertFalse(db.expenseDao().allExpenses.any { it.note == marker })
        assertFalse(ExpenseRepository(context).allLedgers.any { it.name == marker })
    }
}
