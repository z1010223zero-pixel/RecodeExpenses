package com.example.recordexpenses.sync

import com.example.recordexpenses.Opening
import com.example.recordexpenses.model.AssetOpening
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.model.SyncCheckpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SyncOpeningsTest {
    private class FakeSyncStore : SyncBook.Store {
        var txCount = 0
        var legacyPrepared = false
        val checkpoints = mutableMapOf<String, String>()
        val ledgers = mutableListOf<Ledger>()
        val openingRows = mutableListOf<AssetOpening>()
        private var nextLedgerId = 1L

        override fun <T> runInTransaction(block: () -> T): T {
            txCount++
            return block()
        }

        override fun prepareLegacyOpenings() {
            legacyPrepared = true
        }

        override fun readCheckpoint(scope: String): String? = checkpoints[scope]
        override fun deleteCheckpoint(scope: String) { checkpoints.remove(scope) }
        override fun saveCheckpoint(checkpoint: SyncCheckpoint) { checkpoints[checkpoint.scope] = checkpoint.state }
        override fun allLedgers(): List<Ledger> = ledgers.toList()
        override fun defaultLedger(): Ledger? = ledgers.firstOrNull { it.isDefault == 1 }
        override fun insertLedger(ledger: Ledger): Long {
            val id = nextLedgerId++
            ledger.id = id
            ledgers.add(ledger)
            return id
        }
        override fun openings(): List<AssetOpening> = openingRows.toList()
        override fun deleteOpeningsByLedgerId(ledgerId: Long) { openingRows.removeAll { it.ledgerId == ledgerId } }
        override fun insertOpenings(rows: List<AssetOpening>) { openingRows.addAll(rows) }
        override fun allExpenses(): List<Expense> = emptyList()
        override fun insertExpense(expense: Expense): Long = 0L
        override fun updateExpense(expense: Expense) {}
        override fun deleteExpense(id: Long) {}
        override fun allExpenseImages(): List<ExpenseImage> = emptyList()
        override fun deleteExpenseImagesByExpenseId(expenseId: Long) {}
        override fun insertExpenseImages(images: List<ExpenseImage>) {}
        override fun allJournals(): List<Journal> = emptyList()
        override fun insertJournal(journal: Journal): Long = 0L
        override fun updateJournal(journal: Journal) {}
        override fun deleteJournalById(id: Long) {}
        override fun journalImagesByJournalIds(journalIds: List<Long>): List<JournalImage> = emptyList()
        override fun deleteJournalImagesByJournalId(journalId: Long) {}
        override fun insertJournalImage(image: JournalImage) {}
    }

    @Test
    fun archiveRoundTripPreservesAssetOpenings() {
        val dir = Files.createTempDirectory("sync-openings-test").toFile()
        try {
            val stage = File(dir, "stage").apply { mkdirs() }
            val images = File(dir, "images").apply { mkdirs() }
            val archive = SyncArchive(stage, images)
            val openings = mapOf(
                "个人账本" to Opening("现金", mapOf("现金" to 10000L, "银行卡" to 250000L))
            )
            val encrypted = archive.pack(emptyMap(), "StrongPassw0rd!2026", openings)
            val payload = archive.unpackPayload(encrypted, "StrongPassw0rd!2026")
            assertEquals(openings, payload.openings)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun mergeAssetOpeningsCombinesDisjointAndRejectsConflict() {
        val local = mapOf("账本A" to Opening("现金", mapOf("现金" to 500L)))
        val remote = mapOf("账本B" to Opening("微信", mapOf("微信" to 800L)))
        val merged = CloudSyncManager.mergeAssetOpenings(local, remote)
        assertEquals(2, merged.size)
        assertEquals(500L, merged.getValue("账本A").cents["现金"])
        assertEquals(800L, merged.getValue("账本B").cents["微信"])

        val conflicting = mapOf("账本A" to Opening("现金", mapOf("现金" to 999L)))
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncManager.mergeAssetOpenings(local, conflicting)
        }
    }

    @Test
    fun commitWritesOpeningsAtomicallyAndMarksFirstLedgerDefault() {
        val dir = Files.createTempDirectory("sync-book-atomic").toFile()
        try {
            val store = FakeSyncStore()
            val book = SyncBook(store, dir, "scope-1")
            val before = book.prepare(emptyMap())
            val txBeforeCommit = store.txCount
            val incoming = mapOf("蜜蜂账本" to Opening("现金", mapOf("现金" to 12345L, "储蓄卡" to 50000L)))

            book.commit(before, emptyMap(), emptyMap(), incoming)

            assertEquals("commit + openings should share one transaction", txBeforeCommit + 1, store.txCount)
            assertEquals(1, store.ledgers.size)
            assertEquals("蜜蜂账本", store.ledgers.single().name)
            assertEquals(1, store.ledgers.single().isDefault)
            assertEquals(incoming, book.readOpenings())
            assertTrue(store.legacyPrepared)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun readOpeningsRejectsCorruptedFallbackRowsWithClearError() {
        val dir = Files.createTempDirectory("sync-book-corrupt").toFile()
        try {
            val store = FakeSyncStore()
            val ledgerId = store.insertLedger(Ledger("个人账本", 1, "2026-01-01 00:00:00", "2026-01-01 00:00:00"))
            store.insertOpenings(listOf(
                AssetOpening(ledgerId, "现金", 100L, false),
                AssetOpening(ledgerId, "微信", 200L, false)
            ))
            val book = SyncBook(store, dir, "scope-2")

            val err = assertThrows(IllegalStateException::class.java) {
                book.readOpenings()
            }
            assertTrue(err.message.orEmpty().contains("默认账户"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun conflictResolverFormatsAndResolvesOpeningConflict() {
        val local = Opening("现金", mapOf("现金" to 10000L, "银行卡" to 20000L))
        val remote = Opening("现金", mapOf("现金" to 15000L, "银行卡" to 20000L))
        val key = "o:个人账本"
        val localMap = mapOf(key to CloudSyncManager.encodeOpening(local))
        val remoteMap = mapOf(key to CloudSyncManager.encodeOpening(remote))

        val conflict = assertThrows(SyncConflict::class.java) {
            ConflictResolver.resolve("scope-open", listOf(key), localMap, remoteMap, null)
        }
        assertEquals(1, conflict.items.size)
        assertTrue(conflict.items[0].local.contains("期初余额 · 个人账本"))
        assertTrue(conflict.items[0].local.contains("100.00"))
        assertTrue(conflict.items[0].remote.contains("150.00"))

        val resolved = ConflictResolver.resolve(
            "scope-open",
            listOf(key),
            localMap,
            remoteMap,
            ConflictDecision(conflict.token, mapOf(key to VersionChoice.CLOUD))
        )
        assertEquals(remote, CloudSyncManager.decodeOpening(resolved.getValue(key)))
    }

    @Test
    fun commitReplacesExistingOpeningsWhenConflictResolvedToCloud() {
        val dir = Files.createTempDirectory("sync-book-update-openings").toFile()
        try {
            val store = FakeSyncStore()
            val book = SyncBook(store, dir, "scope-upd")
            val first = mapOf("个人账本" to Opening("现金", mapOf("现金" to 10000L)))
            val before1 = book.prepare(emptyMap())
            book.commit(before1, emptyMap(), emptyMap(), first)
            assertEquals(first, book.readOpenings())

            val updated = mapOf("个人账本" to Opening("银行卡", mapOf("现金" to 15000L, "银行卡" to 50000L)))
            val before2 = book.prepare(emptyMap())
            book.commit(before2, emptyMap(), emptyMap(), updated)
            assertEquals(updated, book.readOpenings())
            assertEquals(2, store.openingRows.size)
        } finally {
            dir.deleteRecursively()
        }
    }
}
