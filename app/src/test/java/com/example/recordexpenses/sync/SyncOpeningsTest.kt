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
import java.io.IOException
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

    private fun FakeSyncStore.setLedgerOpening(ledgerName: String, opening: Opening) {
        val ledgerId = ledgers.firstOrNull { it.name == ledgerName }?.id
            ?: insertLedger(Ledger(ledgerName, if (ledgers.isEmpty()) 1 else 0, "2026-01-01 00:00:00", "2026-01-01 00:00:00"))
        deleteOpeningsByLedgerId(ledgerId)
        insertOpenings(opening.cents.map { (acct, cents) ->
            AssetOpening(ledgerId, acct, cents, acct == opening.fallback)
        })
    }

    @Test
    fun threeWayMergeAutoMergesSingleSideEditAndReverseDirection() {
        val dir = Files.createTempDirectory("sync-openings-3way").toFile()
        try {
            val stageA = File(dir, "stageA").apply { mkdirs() }
            val stageB = File(dir, "stageB").apply { mkdirs() }
            val imgA = File(dir, "imgA").apply { mkdirs() }
            val imgB = File(dir, "imgB").apply { mkdirs() }
            val storeA = FakeSyncStore()
            val storeB = FakeSyncStore()
            val bookA = SyncBook(storeA, imgA, "scope-3way")
            val bookB = SyncBook(storeB, imgB, "scope-3way")
            val password = "StrongPassw0rd!2026"
            var cloudBytes: ByteArray? = null

            // 1. 初始同步：A 建立期初并推送，B 拉取并建立共同基线
            val baseOpening = Opening("现金", mapOf("现金" to 10000L, "银行卡" to 20000L))
            storeA.setLedgerOpening("个人账本", baseOpening)
            CloudSyncManager.reconcile(bookA, "scope-3way", password, cloudBytes, true, stageA) { cloudBytes = it }
            CloudSyncManager.reconcile(bookB, "scope-3way", password, cloudBytes, true, stageB) { cloudBytes = it }
            assertEquals(mapOf("个人账本" to baseOpening), bookB.readOpenings())

            // 2. A 单边修改，B 未改 -> A 推送，B 同步应无冲突自动合并并更新 checkpoint
            val aEdited = Opening("现金", mapOf("现金" to 15000L, "银行卡" to 20000L))
            storeA.setLedgerOpening("个人账本", aEdited)
            CloudSyncManager.reconcile(bookA, "scope-3way", password, cloudBytes, true, stageA) { cloudBytes = it }
            CloudSyncManager.reconcile(bookB, "scope-3way", password, cloudBytes, true, stageB) { cloudBytes = it }
            assertEquals(mapOf("个人账本" to aEdited), bookB.readOpenings())
            assertEquals(
                SyncMerge.hash(CloudSyncManager.encodeOpening(aEdited)),
                bookB.prepare(emptyMap()).openingBases["个人账本"]
            )

            // 3. 反向场景：B 单边修改，A 未改 -> B 推送，A 同步应无冲突自动合并并更新 checkpoint
            val bEdited = Opening("银行卡", mapOf("现金" to 15000L, "银行卡" to 35000L))
            storeB.setLedgerOpening("个人账本", bEdited)
            CloudSyncManager.reconcile(bookB, "scope-3way", password, cloudBytes, true, stageB) { cloudBytes = it }
            CloudSyncManager.reconcile(bookA, "scope-3way", password, cloudBytes, true, stageA) { cloudBytes = it }
            assertEquals(mapOf("个人账本" to bEdited), bookA.readOpenings())
            assertEquals(
                SyncMerge.hash(CloudSyncManager.encodeOpening(bEdited)),
                bookA.prepare(emptyMap()).openingBases["个人账本"]
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun threeWayMergeRaisesConflictOnTrueDivergenceAndMissingBaseline() {
        val dir = Files.createTempDirectory("sync-openings-conflict").toFile()
        try {
            val stageA = File(dir, "stageA").apply { mkdirs() }
            val stageB = File(dir, "stageB").apply { mkdirs() }
            val imgA = File(dir, "imgA").apply { mkdirs() }
            val imgB = File(dir, "imgB").apply { mkdirs() }
            val storeA = FakeSyncStore()
            val storeB = FakeSyncStore()
            val bookA = SyncBook(storeA, imgA, "scope-div")
            val bookB = SyncBook(storeB, imgB, "scope-div")
            val password = "StrongPassw0rd!2026"
            var cloudBytes: ByteArray? = null

            // 1. 首次同步/旧备份无基线：两端都有不同期初余额，必须保守进入冲突，不静默覆盖
            val aInitial = Opening("现金", mapOf("现金" to 10000L))
            val bInitial = Opening("现金", mapOf("现金" to 20000L))
            storeA.setLedgerOpening("个人账本", aInitial)
            storeB.setLedgerOpening("个人账本", bInitial)
            CloudSyncManager.reconcile(bookA, "scope-div", password, cloudBytes, true, stageA) { cloudBytes = it }

            val firstSyncConflict = assertThrows(SyncConflict::class.java) {
                CloudSyncManager.reconcile(bookB, "scope-div", password, cloudBytes, true, stageB) { cloudBytes = it }
            }
            assertEquals(listOf("o:个人账本"), firstSyncConflict.items.map { it.key })

            // 解决首次冲突（采用云端），建立共同基线
            CloudSyncManager.reconcile(
                bookB, "scope-div", password, cloudBytes, true, stageB,
                ConflictDecision(firstSyncConflict.token, mapOf("o:个人账本" to VersionChoice.CLOUD))
            ) { cloudBytes = it }
            assertEquals(mapOf("个人账本" to aInitial), bookB.readOpenings())

            // 2. 两端基于相同基线各自修改 -> 真实分歧进入冲突
            val aBranch = Opening("现金", mapOf("现金" to 12000L))
            val bBranch = Opening("现金", mapOf("现金" to 18000L))
            storeA.setLedgerOpening("个人账本", aBranch)
            storeB.setLedgerOpening("个人账本", bBranch)
            CloudSyncManager.reconcile(bookA, "scope-div", password, cloudBytes, true, stageA) { cloudBytes = it }

            val trueConflict = assertThrows(SyncConflict::class.java) {
                CloudSyncManager.reconcile(bookB, "scope-div", password, cloudBytes, true, stageB) { cloudBytes = it }
            }
            assertEquals(listOf("o:个人账本"), trueConflict.items.map { it.key })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun failedUploadAndPullOnlyRetryNeverOverwritesPeerNewerOpeningChange() {
        val dir = Files.createTempDirectory("sync-openings-retry").toFile()
        try {
            val stageA = File(dir, "stageA").apply { mkdirs() }
            val stageB = File(dir, "stageB").apply { mkdirs() }
            val imgA = File(dir, "imgA").apply { mkdirs() }
            val imgB = File(dir, "imgB").apply { mkdirs() }
            val storeA = FakeSyncStore()
            val storeB = FakeSyncStore()
            val bookA = SyncBook(storeA, imgA, "scope-retry")
            val bookB = SyncBook(storeB, imgB, "scope-retry")
            val password = "StrongPassw0rd!2026"
            var cloudBytes: ByteArray? = null

            val baseOpening = Opening("现金", mapOf("现金" to 10000L))
            storeA.setLedgerOpening("个人账本", baseOpening)
            CloudSyncManager.reconcile(bookA, "scope-retry", password, cloudBytes, true, stageA) { cloudBytes = it }
            CloudSyncManager.reconcile(bookB, "scope-retry", password, cloudBytes, true, stageB) { cloudBytes = it }

            // A 本地修改后先仅拉取（不上传），再尝试上传失败 -> checkpoint 基线必须保持 baseOpening
            val aEdit = Opening("现金", mapOf("现金" to 20000L))
            storeA.setLedgerOpening("个人账本", aEdit)
            CloudSyncManager.reconcile(bookA, "scope-retry", password, cloudBytes, false, stageA) {
                error("pull-only should not upload")
            }
            assertEquals(mapOf("个人账本" to aEdit), bookA.readOpenings())
            assertEquals(
                SyncMerge.hash(CloudSyncManager.encodeOpening(baseOpening)),
                bookA.prepare(emptyMap()).openingBases["个人账本"]
            )

            assertThrows(IOException::class.java) {
                CloudSyncManager.reconcile(bookA, "scope-retry", password, cloudBytes, true, stageA) {
                    throw IOException("network drop")
                }
            }

            // 期间 B 修改并成功推送新值到云端
            val bEdit = Opening("现金", mapOf("现金" to 30000L))
            storeB.setLedgerOpening("个人账本", bEdit)
            CloudSyncManager.reconcile(bookB, "scope-retry", password, cloudBytes, true, stageB) { cloudBytes = it }

            // A 重试同步：必须检测到与 B 的真实分歧，不得静默覆盖 B 的新修改
            val conflict = assertThrows(SyncConflict::class.java) {
                CloudSyncManager.reconcile(bookA, "scope-retry", password, cloudBytes, true, stageA) { cloudBytes = it }
            }
            assertEquals(listOf("o:个人账本"), conflict.items.map { it.key })

            // 选择云端后，余额和基线均与 B 保持一致
            CloudSyncManager.reconcile(
                bookA, "scope-retry", password, cloudBytes, true, stageA,
                ConflictDecision(conflict.token, mapOf("o:个人账本" to VersionChoice.CLOUD))
            ) { cloudBytes = it }
            assertEquals(mapOf("个人账本" to bEdit), bookA.readOpenings())
            assertEquals(
                SyncMerge.hash(CloudSyncManager.encodeOpening(bEdit)),
                bookA.prepare(emptyMap()).openingBases["个人账本"]
            )
        } finally {
            dir.deleteRecursively()
        }
    }
}
