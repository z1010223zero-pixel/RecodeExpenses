package com.example.recordexpenses

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recordexpenses.database.AppDatabase
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.sync.CloudSyncManager
import com.example.recordexpenses.sync.SyncBook
import com.example.recordexpenses.sync.SyncConflict
import com.example.recordexpenses.sync.ConflictDecision
import com.example.recordexpenses.sync.VersionChoice
import java.io.File
import java.util.Date
import java.util.UUID
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncIntegrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "test-" + UUID.randomUUID())
    private val manager = CloudSyncManager(context)
    private val a = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val b = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val first = SyncBook(a, File(root, "a"), "scope")
    private val second = SyncBook(b, File(root, "b"), "scope")
    private var remote: ByteArray? = null
    private val password = "temporary passphrase 123"
    private fun sync(book: SyncBook, push: Boolean = true, decision: ConflictDecision? = null) {
        manager.reconcile(book, "scope", password, remote, push, decision) { remote = it }
    }

    @After fun close() {
        a.close()
        b.close()
        root.deleteRecursively()
    }

    private fun seed() {
        val origin = a.ledgerDao().insertLedger(Ledger("生活", 1, "", ""))
        val e = Expense("午饭", 1.005, 0, Date(), "原始")
        e.ledgerId = origin
        a.expenseDao().insertExpense(e)
    }

    @Test fun recycleRoundTripKeepsLedgerAndReceipts() {
        seed()
        val repo = ExpenseRepository(TransactionRunner { action -> a.runInTransaction(action) },
            a.categoryDao(), a.expenseDao(), a.ledgerDao(), a.deletedTransactionDao(),
            a.expenseImageDao(), ProfileStore(context), null)
        val expense = a.expenseDao().allExpenses.single()
        val uris = listOf("file:///images/one.jpg", "file:///images/two.jpg")
        repo.saveExpenseImages(expense.id, uris)
        repo.deleteExpense(expense)
        assertTrue(a.expenseDao().allExpenses.isEmpty())
        assertTrue(a.expenseImageDao().allImages.isEmpty())
        repo.restoreExpense(repo.listRecycleBin().single().id)
        val restored = a.expenseDao().allExpenses.single()
        assertEquals(expense.ledgerId, restored.ledgerId)
        assertEquals(expense.amountCents, restored.amountCents)
        assertEquals(uris, repo.listExpenseImages(restored.id).map { it.uri })
        assertTrue(repo.listRecycleBin().isEmpty())
    }

    @Test fun staleRepairCannotRemoveReplacementOrSibling() {
        seed()
        val owner = a.expenseDao().allExpenses.single().id
        val dao = a.expenseImageDao()
        dao.insertExpenseImages(listOf(ExpenseImage(owner, "lost", 0, ""), ExpenseImage(owner, "keep", 1, "")))
        val id = dao.getByExpenseId(owner).first().id
        assertEquals(1, dao.replaceBroken(id, owner, "lost", "repaired"))
        assertEquals(0, dao.removeBroken(id, owner, "lost"))
        assertEquals(0, dao.removeBroken(id, owner + 1, "repaired"))
        assertEquals(listOf("repaired", "keep"), dao.getByExpenseId(owner).map { it.uri })
        assertEquals(1, dao.removeBroken(id, owner, "repaired"))
        assertEquals("keep", dao.getByExpenseId(owner).single().uri)
        assertEquals(owner, a.expenseDao().allExpenses.single().id)
    }

    @Test fun encryptedExchangeEditDeleteAndConflict() {
        seed()
        a.journalDao().insertJournal(Journal("2026-12-12", "diary", "ok", "原文", "", ""))
        sync(first)
        sync(second, false)
        val copy = b.expenseDao().allExpenses.single()
        assertEquals(101L, copy.amountCents)
        copy.amount = 12.34
        b.expenseDao().updateExpense(copy)
        val journal = b.journalDao().allJournals.single()
        journal.content = "编辑"
        b.journalDao().updateJournal(journal)
        sync(second)
        sync(first, false)
        val original = a.expenseDao().allExpenses.single()
        assertEquals(1234L, original.amountCents)
        assertEquals("编辑", a.journalDao().allJournals.single().content)
        original.amount = 5.25
        a.expenseDao().updateExpense(original)
        b.expenseDao().deleteExpense(copy.id)
        b.journalDao().deleteById(journal.id)
        sync(second)
        val previous = remote
        val conflict = runCatching { sync(first) }.exceptionOrNull() as SyncConflict
        assertSame(previous, remote)
        assertEquals(525L, a.expenseDao().allExpenses.single().amountCents)
        sync(first, decision = ConflictDecision(conflict.token, conflict.items.associate { it.key to VersionChoice.CLOUD }))
        assertTrue(a.expenseDao().allExpenses.isEmpty())
        assertTrue(a.journalDao().allJournals.isEmpty())
        sync(first)
        sync(second)
        assertTrue(b.expenseDao().allExpenses.isEmpty())
    }

    @Test fun failedUploadAndConcurrentLocalWrite() {
        seed()
        val failure = runCatching {
            manager.reconcile(first, "scope", password, null, true) { error("HTTP 412") }
        }.exceptionOrNull()
        assertEquals("HTTP 412", failure?.message)
        sync(first)
        sync(second)
        val row = a.expenseDao().allExpenses.single()
        row.amount = 7.5
        a.expenseDao().updateExpense(row)
        val race = runCatching {
            manager.reconcile(first, "scope", password, remote, true) {
                remote = it
                row.amount = 8.25
                a.expenseDao().updateExpense(row)
            }
        }.exceptionOrNull()
        assertTrue(race is IllegalStateException)
        assertEquals(825L, a.expenseDao().allExpenses.single().amountCents)
        val conflict = runCatching { sync(first) }.exceptionOrNull() as SyncConflict
        sync(first, decision = ConflictDecision(conflict.token, conflict.items.associate { it.key to VersionChoice.LOCAL }))
        sync(second)
        assertEquals(825L, b.expenseDao().allExpenses.single().amountCents)
    }
}
