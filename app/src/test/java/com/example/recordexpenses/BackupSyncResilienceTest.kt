package com.example.recordexpenses

import com.example.recordexpenses.sync.syncScope
import com.example.recordexpenses.sync.BrokenImage
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.model.SyncCheckpoint
import com.example.recordexpenses.sync.SyncArchive
import com.example.recordexpenses.sync.SyncBook
import com.example.recordexpenses.sync.SyncMerge
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupSyncResilienceTest {
    @Test fun repairRequiresMatchingKindOwnerAndFile() {
        val image = BrokenImage('j', 8, 17, "file:///images/moon.jpg", "手帐")
        val state = """{"e:1":[8,"a"],"j:2":[8,"b"]}"""
        val rows = mapOf("e:1" to """[["moon.jpg"]]""", "j:2" to """[["sun.jpg"]]""")
        assertThrows(IllegalStateException::class.java) { image.remoteName(state, rows) }
        assertThrows(IllegalStateException::class.java) { image.copy(owner = 9).remoteName(state, rows) }
        assertEquals("moon.jpg", image.copy(kind = 'e').remoteName(state, rows))
        assertThrows(IllegalStateException::class.java) { image.remoteName(state, mapOf("j:2" to "")) }
    }

    @Test fun scanRecognizesEmptyMissingExternalAndRepairedFiles() {
        val file = File(tempRoot, "scan.jpg")
        val item = BrokenImage('e', 1, 2, file.toURI().toString(), "账单")
        assertTrue(item.broken(tempRoot))
        file.createNewFile()
        assertTrue(item.broken(tempRoot))
        file.writeBytes(byteArrayOf(1))
        assertFalse(item.broken(tempRoot))
        assertTrue(item.copy(uri = "content://picker/scan.jpg").broken(tempRoot))
    }

    @Test fun changedLocationRequiresConfirmationAndKeepsSourceMapping() {
        val db = InMemoryDb()
        db.syncStore.insertExpense(Expense("a", 2.0, 0, Date(1000), "").apply { ledgerId = 1 })
        val source = SyncBook(db.syncStore, tempRoot, "source")
        val first = source.prepare()
        source.commit(first, first.rows, first.rows)
        db.checkpoints["another"] = db.checkpoints.getValue("source") + " "
        val moved = SyncBook(db.syncStore, tempRoot, "target", "legacy")
        assertThrows(IllegalStateException::class.java) { moved.prepare(first.rows) }
        assertThrows(IllegalStateException::class.java) { moved.bind("source", mapOf("e:other" to "")) }
        assertFalse(db.checkpoints.containsKey("target"))
        moved.bind("source", first.rows)
        assertEquals(first.rows, moved.prepare(first.rows).rows)
        assertTrue(db.checkpoints.containsKey("source"))
        assertThrows(IllegalStateException::class.java) { moved.bind(null, first.rows) }
    }

    @Test fun staleRc5LegacyRowCannotReplaceNewerBaseline() {
        val db = InMemoryDb()
        db.checkpoints["stable"] = "{}"
        db.checkpoints["legacy"] = """{"e:old":[1,"base"]}"""
        val book = SyncBook(db.syncStore, tempRoot, "stable", "legacy")
        assertTrue(book.prepare().rows.isEmpty())
        assertFalse(db.checkpoints.containsKey("legacy"))
    }


    private lateinit var tempRoot: File

    @Before
    fun setUp() {
        tempRoot = File(System.getProperty("java.io.tmpdir"), "backup-resilience-" + UUID.randomUUID())
        assertTrue(tempRoot.mkdirs())
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    private class InMemoryDb(
        initialLedgers: List<Pair<Long, String>> = listOf(1L to "个人账本", 2L to "家庭账本")
    ) {
        val expenses = mutableListOf<Expense>()
        val ledgers = mutableListOf<Ledger>()
        val expenseImages = mutableListOf<ExpenseImage>()
        val journals = mutableListOf<Journal>()
        val journalImages = mutableListOf<JournalImage>()
        val checkpoints = mutableMapOf<String, String>()
        private var nextLedgerId = 1L
        private var nextExpenseId = 1L
        private var nextJournalId = 1L
        private var nextImageId = 1L

        init {
            for ((id, name) in initialLedgers) {
                val ledger = Ledger(name, if (id == 1L) 1 else 0, "2026-01-01 00:00:00", "2026-01-01 00:00:00")
                ledger.id = id
                ledgers += ledger
                if (id >= nextLedgerId) nextLedgerId = id + 1
            }
        }

        private val transferStore = object : DataTransferManager.Store {
            override fun getAllExpenses(): List<Expense> = expenses.toList()
            override fun getAllLedgers(): List<Ledger> = ledgers.toList()
            override fun createLedger(name: String): Long = insertLedgerRecord(name, 0)
            override fun resolveWriteLedgerId(): Long = ledgers.firstOrNull { it.isDefault == 1 }?.id ?: 1L
            override fun insertExpense(expense: Expense) { insertExpenseRecord(expense) }
            override fun insertExpensesInTransaction(list: List<Expense>) { list.forEach(::insertExpense) }
            override fun hasImportedCsvHash(sha256: String): Boolean = false
            override fun recordImportedCsvHash(sha256: String) {}
        }

        private val transferManager = DataTransferManager(null, transferStore)

        val backupStore: BackupArchiveManager.Store = object : BackupArchiveManager.Store {
            override fun <T> runInTransaction(block: () -> T): T = block()
            override fun allExpenses(): List<Expense> =
                expenses.sortedByDescending { it.date?.time ?: Long.MIN_VALUE }
            override fun allLedgers(): List<Ledger> = ledgers.toList()
            override fun createLedger(name: String): Long = insertLedgerRecord(name, 0)
            override fun insertExpense(expense: Expense): Long = insertExpenseRecord(expense)
            override fun allExpenseImages(): List<ExpenseImage> = expenseImages.toList()
            override fun insertExpenseImages(images: List<ExpenseImage>) {
                for (img in images) {
                    if (img.id == 0L) img.id = nextImageId++
                    expenseImages += img
                }
            }
            override fun allJournals(): List<Journal> = journals.toList()
            override fun journalImagesByJournalIds(ids: List<Long>): List<JournalImage> =
                journalImages.filter { it.journalId in ids }
            override fun insertJournal(journal: Journal): Long = insertJournalRecord(journal)
            override fun insertJournalImage(image: JournalImage) {
                if (image.id == 0L) image.id = nextImageId++
                journalImages += image
            }
            override fun buildFullCsvString(expenses: List<Expense>): String =
                transferManager.buildFullCsvString(expenses)
        }

        val syncStore: SyncBook.Store = object : SyncBook.Store {
            override fun <T> runInTransaction(block: () -> T): T = block()
            override fun readCheckpoint(scope: String): String? = checkpoints[scope]
            override fun deleteCheckpoint(scope: String) { checkpoints.remove(scope) }
            override fun saveCheckpoint(checkpoint: SyncCheckpoint) {
                checkpoints[checkpoint.scope] = checkpoint.state
            }
            override fun allLedgers(): List<Ledger> = ledgers.toList()
            override fun defaultLedger(): Ledger? = ledgers.firstOrNull { it.isDefault == 1 }
            override fun insertLedger(ledger: Ledger): Long {
                if (ledger.id == 0L) ledger.id = nextLedgerId++
                ledgers += ledger
                return ledger.id
            }
            override fun allExpenses(): List<Expense> =
                expenses.sortedByDescending { it.date?.time ?: Long.MIN_VALUE }
            override fun insertExpense(expense: Expense): Long = insertExpenseRecord(expense)
            override fun updateExpense(expense: Expense) {
                val idx = expenses.indexOfFirst { it.id == expense.id }
                if (idx >= 0) expenses[idx] = expense
            }
            override fun deleteExpense(id: Long) { expenses.removeAll { it.id == id } }
            override fun allExpenseImages(): List<ExpenseImage> = expenseImages.toList()
            override fun deleteExpenseImagesByExpenseId(expenseId: Long) {
                expenseImages.removeAll { it.expenseId == expenseId }
            }
            override fun insertExpenseImages(images: List<ExpenseImage>) {
                for (img in images) {
                    if (img.id == 0L) img.id = nextImageId++
                    expenseImages += img
                }
            }
            override fun allJournals(): List<Journal> = journals.toList()
            override fun insertJournal(journal: Journal): Long = insertJournalRecord(journal)
            override fun updateJournal(journal: Journal) {
                val idx = journals.indexOfFirst { it.id == journal.id }
                if (idx >= 0) journals[idx] = journal
            }
            override fun deleteJournalById(id: Long) { journals.removeAll { it.id == id } }
            override fun journalImagesByJournalIds(journalIds: List<Long>): List<JournalImage> =
                journalImages.filter { it.journalId in journalIds }
            override fun deleteJournalImagesByJournalId(journalId: Long) {
                journalImages.removeAll { it.journalId == journalId }
            }
            override fun insertJournalImage(image: JournalImage) {
                if (image.id == 0L) image.id = nextImageId++
                journalImages += image
            }
        }

        private fun insertLedgerRecord(name: String, isDefault: Int): Long {
            val id = nextLedgerId++
            val ledger = Ledger(name, isDefault, "2026-01-01 00:00:00", "2026-01-01 00:00:00")
            ledger.id = id
            ledgers += ledger
            return id
        }

        private fun insertExpenseRecord(expense: Expense): Long {
            if (expense.id == 0L) expense.id = nextExpenseId++
            expenses += expense
            return expense.id
        }

        private fun insertJournalRecord(journal: Journal): Long {
            if (journal.id == 0L) journal.id = nextJournalId++
            journals += journal
            return journal.id
        }
    }

    private fun createManager(db: InMemoryDb, subDir: String): Pair<BackupArchiveManager, File> {
        val root = File(tempRoot, subDir)
        val images = File(root, "images").apply { mkdirs() }
        val cache = File(root, "cache").apply { mkdirs() }
        return BackupArchiveManager(images, cache, db.backupStore) to images
    }

    @Test
    fun resolveExpenseTimestamp_handlesNullDateDeterministically() {
        val expectedParsed = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            .parse("2026-04-01 12:30:45")!!.time

        val withDate = Expense("餐饮", 10.0, 0, Date(1700000000123L), "has-date")
        assertEquals(1700000000123L, BackupArchiveManager.resolveExpenseTimestamp(withDate))

        val withCreatedAtText = Expense("餐饮", 10.0, 0, null, "text-created").apply {
            createdAt = "2026-04-01 12:30:45"
        }
        assertEquals(expectedParsed, BackupArchiveManager.resolveExpenseTimestamp(withCreatedAtText))

        val withNumericCreatedAt = Expense("餐饮", 10.0, 0, null, "num-created").apply {
            createdAt = "1712000000000"
        }
        assertEquals(1712000000000L, BackupArchiveManager.resolveExpenseTimestamp(withNumericCreatedAt))

        for (bad in listOf(null, "", "   ", "0", "-42", "not-a-date", "1969-01-01 00:00:00")) {
            val exp = Expense("餐饮", 10.0, 0, null, "bad").apply { createdAt = bad }
            assertEquals(0L, BackupArchiveManager.resolveExpenseTimestamp(exp))
        }
    }

    @Test
    fun backupAndRestore_handlesNullDatesBrokenTransfersAndInvalidImagesGracefully() {
        val sourceDb = InMemoryDb()
        val (sourceManager, sourceImages) = createManager(sourceDb, "source")

        val validReceipt = File(sourceImages, "receipt-ok.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val emptyReceipt = File(sourceImages, "receipt-empty.jpg").apply { writeBytes(byteArrayOf()) }
        val validJournalImg = File(sourceImages, "journal-ok.png").apply { writeBytes(byteArrayOf(9, 8, 7)) }

        val e1 = Expense("餐饮", 18.5, 0, null, "空日期有创建时间").apply {
            ledgerId = 1L
            createdAt = "2026-04-01 12:30:45"
        }
        val e2 = Expense("交通", 9.0, 0, null, "空日期无创建时间").apply {
            ledgerId = 1L
            createdAt = null
        }
        val e3ValidTransfer = Expense("转账", 100.0, 2, Date(1712000000000L), "有效转账").apply {
            ledgerId = 1L
            toLedgerId = 2L
            tags = "调拨"
        }
        val e4NullTargetTransfer = Expense("转账", 50.0, 2, Date(1712000005000L), "空目标转账").apply {
            ledgerId = 1L
            toLedgerId = null
        }
        val e5MissingTargetTransfer = Expense("转账", 60.0, 2, Date(1712000010000L), "缺失目标转账").apply {
            ledgerId = 1L
            toLedgerId = 999L
        }
        val e6SelfTransfer = Expense("转账", 70.0, 2, Date(1712000015000L), "自转账降级").apply {
            ledgerId = 1L
            toLedgerId = 1L
        }
        listOf(e1, e2, e3ValidTransfer, e4NullTargetTransfer, e5MissingTargetTransfer, e6SelfTransfer)
            .forEach { sourceDb.backupStore.insertExpense(it) }

        sourceDb.backupStore.insertExpenseImages(listOf(
            ExpenseImage(e1.id, BackupArchiveManager.toFileUriString(validReceipt), 0, ""),
            ExpenseImage(e1.id, "content://media/external/images/media/123", 1, ""),
            ExpenseImage(e1.id, BackupArchiveManager.toFileUriString(File(sourceImages, "missing.jpg")), 2, ""),
            ExpenseImage(e1.id, BackupArchiveManager.toFileUriString(emptyReceipt), 3, ""),
            ExpenseImage(e2.id, "https://example.com/remote.jpg", 0, ""),
            ExpenseImage(e2.id, "", 1, "")
        ))

        val j1 = Journal("2026-04-01", Journal.KIND_DIARY, "开心", "附带多种图片", "", "")
        sourceDb.backupStore.insertJournal(j1)
        sourceDb.backupStore.insertJournalImage(
            JournalImage(j1.id, BackupArchiveManager.toFileUriString(validJournalImg), 0, "")
        )
        sourceDb.backupStore.insertJournalImage(
            JournalImage(j1.id, "content://com.android.providers.media.documents/document/image%3A9", 1, "")
        )
        sourceDb.backupStore.insertJournalImage(
            JournalImage(j1.id, BackupArchiveManager.toFileUriString(File(sourceImages, "j-missing.jpg")), 2, "")
        )

        val (zipBytes, exportSummary) = sourceManager.buildBackupZipBytes()
        assertEquals(6, exportSummary.expenseCount)
        assertEquals(1, exportSummary.journalCount)
        assertEquals(2, exportSummary.imageCount)
        assertEquals(7, exportSummary.skippedImageCount)

        // 幂等校验：原库再次合并同一份归档，应跳过全部 6 笔账单和 1 条手帐
        val reimportSame = sourceManager.mergeFromZipBytes(zipBytes)
        assertEquals(0, reimportSame.expenseCount)
        assertEquals(0, reimportSame.journalCount)

        // 恢复到全新空库：验证所有数据、有效转账、降级转账和有效图片完整保留
        val targetDb = InMemoryDb(initialLedgers = listOf(1L to "个人账本"))
        val (targetManager, targetImages) = createManager(targetDb, "target")
        val restoreSummary = targetManager.mergeFromZipBytes(zipBytes)
        assertEquals(6, restoreSummary.expenseCount)
        assertEquals(1, restoreSummary.journalCount)
        assertEquals(2, restoreSummary.imageCount)

        val expectedCreatedTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            .parse("2026-04-01 12:30:45")!!.time
        val restoredE1 = targetDb.expenses.single { it.note == "空日期有创建时间" }
        assertEquals(expectedCreatedTime, restoredE1.date.time)
        val restoredE1Images = targetDb.expenseImages.filter { it.expenseId == restoredE1.id }
        assertEquals(1, restoredE1Images.size)
        assertTrue(restoredE1Images.single().uri.endsWith("/receipt-ok.jpg"))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), File(targetImages, "receipt-ok.jpg").readBytes())

        val restoredE2 = targetDb.expenses.single { it.note == "空日期无创建时间" }
        assertEquals(0L, restoredE2.date.time)
        assertTrue(targetDb.expenseImages.none { it.expenseId == restoredE2.id })

        val familyLedger = targetDb.ledgers.singleOrNull { it.name == "家庭账本" }
        assertNotNull(familyLedger)
        val restoredValidTransfer = targetDb.expenses.single { it.note == "有效转账" }
        assertEquals(2, restoredValidTransfer.type)
        assertEquals(familyLedger!!.id, restoredValidTransfer.toLedgerId)

        for (brokenNote in listOf("空目标转账", "缺失目标转账", "自转账降级")) {
            val broken = targetDb.expenses.single { it.note == brokenNote }
            assertEquals(2, broken.type)
            assertNull(broken.toLedgerId)
        }
        assertFalse(targetDb.ledgers.any { it.name.isBlank() })

        val restoredJournalImgs = targetDb.journalImages.filter { it.journalId == targetDb.journals.single().id }
        assertEquals(1, restoredJournalImgs.size)
        assertArrayEquals(byteArrayOf(9, 8, 7), File(targetImages, "journal-ok.png").readBytes())

        // 再次导入同一归档到目标库：0 重复
        assertEquals(0, targetManager.mergeFromZipBytes(zipBytes).expenseCount)
    }

    @Test
    fun syncBookAndSyncArchive_handlesNullDatesBrokenTransfersAndMissingOrContentImages() {
        val dbA = InMemoryDb()
        val dbB = InMemoryDb(initialLedgers = listOf(1L to "个人账本"))
        val dirA = File(tempRoot, "sync-a/images").apply { mkdirs() }
        val dirB = File(tempRoot, "sync-b/images").apply { mkdirs() }
        val stageA = File(tempRoot, "sync-a/stage").apply { mkdirs() }
        val stageB = File(tempRoot, "sync-b/stage").apply { mkdirs() }
        val scope = "test-scope"
        val password = "sync-resilience-password-123"

        val validImg = File(dirA, "sync-ok.jpg").apply { writeBytes(byteArrayOf(10, 20, 30)) }
        val emptyImg = File(dirA, "sync-empty.jpg").apply { writeBytes(byteArrayOf()) }
        val validJournalImg = File(dirA, "sync-j.jpg").apply { writeBytes(byteArrayOf(40, 50)) }

        val eNullDate = Expense("餐饮", 12.5, 0, null, "同步空日期").apply {
            ledgerId = 1L
            createdAt = "1712000000000"
        }
        val eNullDateZero = Expense("日用", 3.2, 0, null, "同步零时间").apply {
            ledgerId = 1L
            createdAt = "bad"
        }
        val eValidTransfer = Expense("转账", 88.0, 2, Date(1712000000000L), "有效同步转账").apply {
            ledgerId = 1L
            toLedgerId = 2L
        }
        val eBrokenTransfer = Expense("转账", 44.0, 2, Date(1712000002000L), "断链同步转账").apply {
            ledgerId = 1L
            toLedgerId = 888L
        }
        listOf(eNullDate, eNullDateZero, eValidTransfer, eBrokenTransfer)
            .forEach { dbA.syncStore.insertExpense(it) }
        dbA.syncStore.insertExpenseImages(listOf(
            ExpenseImage(eNullDate.id, BackupArchiveManager.toFileUriString(validImg), 0, ""),
            ExpenseImage(eNullDate.id, "content://media/external/images/99", 1, ""),
            ExpenseImage(eNullDate.id, BackupArchiveManager.toFileUriString(File(dirA, "absent.jpg")), 2, ""),
            ExpenseImage(eNullDate.id, BackupArchiveManager.toFileUriString(emptyImg), 3, "")
        ))
        val j = Journal("2026-04-02", Journal.KIND_INSPIRATION, "", "同步手帐", "", "")
        dbA.syncStore.insertJournal(j)
        dbA.syncStore.insertJournalImage(
            JournalImage(j.id, BackupArchiveManager.toFileUriString(validJournalImg), 0, "")
        )
        dbA.syncStore.insertJournalImage(
            JournalImage(j.id, "content://picker/1", 1, "")
        )

        val bookA = SyncBook(dbA.syncStore, dirA, scope)
        val archiveA = SyncArchive(stageA, dirA)
        assertThrows(IllegalStateException::class.java) { bookA.prepare() }
        dbA.expenseImages.subList(1, dbA.expenseImages.size).clear()
        assertThrows(IllegalStateException::class.java) { bookA.prepare() }
        dbA.journalImages.removeAt(1)
        val snapA = bookA.prepare()
        val encrypted = archiveA.pack(snapA.rows, password)
        bookA.commit(snapA, snapA.rows, snapA.rows)

        val bookB = SyncBook(dbB.syncStore, dirB, scope)
        val archiveB = SyncArchive(stageB, dirB)
        val remoteRows = archiveB.unpack(encrypted, password)
        val snapB = bookB.prepare()
        val merged = (snapB.rows.keys + remoteRows.keys).associateWith { key ->
            SyncMerge.choose(snapB.links[key]?.base, snapB.rows[key], remoteRows[key])!!
        }
        archiveB.install(merged) { bookB.commit(snapB, merged, remoteRows) }

        assertEquals(4, dbB.expenses.size)
        assertEquals(1712000000000L, dbB.expenses.single { it.note == "同步空日期" }.date.time)
        assertEquals(0L, dbB.expenses.single { it.note == "同步零时间" }.date.time)
        val familyB = dbB.ledgers.single { it.name == "家庭账本" }
        assertEquals(familyB.id, dbB.expenses.single { it.note == "有效同步转账" }.toLedgerId)
        val brokenB = dbB.expenses.single { it.note == "断链同步转账" }
        assertEquals(2, brokenB.type)
        assertNull(brokenB.toLedgerId)

        assertArrayEquals(byteArrayOf(10, 20, 30), File(dirB, "sync-ok.jpg").readBytes())
        assertArrayEquals(byteArrayOf(40, 50), File(dirB, "sync-j.jpg").readBytes())
        assertEquals(1, dbB.expenseImages.size)
        assertEquals(1, dbB.journalImages.size)

        // Device B 再次 prepare 的业务行应与 Device A 一致
        val snapBAfter = bookB.prepare()
        assertEquals(snapA.rows, snapBAfter.rows)

        check(validImg.delete())
        validJournalImg.writeBytes(byteArrayOf())
        assertThrows(IllegalStateException::class.java) { bookA.prepare() }
        val remote = archiveA.unpack(encrypted, password)
        val healed = bookA.prepare(remote)
        assertEquals(remote, healed.rows)
        archiveA.install(remote) { bookA.commit(healed, remote, remote) }
        assertArrayEquals(byteArrayOf(10, 20, 30), validImg.readBytes())
        assertArrayEquals(byteArrayOf(40, 50), validJournalImg.readBytes())
        dbA.expenseImages.clear()
        val removed = bookA.prepare(remote)
        assertFalse(remote == removed.rows)
    }

    @Test
    fun rotatingS3KeysPreservesLegacyRowIdentityBeforeOrAfterUpgrade() {
        fun cfg(key: String, protocol: String = "S3") = ProfileStore.CloudSyncConfig(
            protocol, "https://example.org", key, "secret", "bucket", "region", "book", false, "", "")
        val stable = syncScope(cfg("new"))
        assertEquals(stable, syncScope(cfg("old")))
        assertFalse(syncScope(cfg("a", "WebDAV")) == syncScope(cfg("b", "WebDAV")))
        for (key in listOf("new", "old")) {
            val db = InMemoryDb()
            db.syncStore.insertExpense(Expense("test", 12.0, 0, Date(1234), "").apply { ledgerId = 1 })
            val old = SyncBook(db.syncStore, tempRoot, syncScope(cfg("old"), true))
            val initial = old.prepare()
            old.commit(initial, initial.rows, initial.rows)
            val book = SyncBook(db.syncStore, tempRoot, stable, syncScope(cfg(key), true))
            if (key == "new") {
                assertThrows(IllegalStateException::class.java) { book.prepare(initial.rows) }
                book.bind(syncScope(cfg("old"), true), initial.rows)
            }
            val upgraded = book.prepare(initial.rows)
            assertEquals(key == "new", db.checkpoints.containsKey(syncScope(cfg("old"), true)))
            assertEquals(initial.rows, upgraded.rows)
            book.commit(upgraded, initial.rows, initial.rows)
            assertEquals(1, db.expenses.size)
        }
    }

    @Test
    fun backupRestore_keepsStrictValidationOnMissingReferencedZipImageAndConflictingContent() {
        val db = InMemoryDb()
        val (manager, imagesDir) = createManager(db, "strict")
        val existing = File(imagesDir, "conflict.jpg").apply { writeBytes(byteArrayOf(1, 1, 1)) }
        assertTrue(existing.isFile)

        fun buildCustomZip(
            csv: String,
            details: JSONArray?,
            includeConflictImageBytes: ByteArray?
        ): ByteArray {
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { zos ->
                zos.putNextEntry(ZipEntry("expenses.csv"))
                zos.write(csv.toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("journals.json"))
                zos.write("[]".toByteArray())
                zos.closeEntry()
                if (details != null) {
                    zos.putNextEntry(ZipEntry("expenses-v2.json"))
                    zos.write(details.toString().toByteArray())
                    zos.closeEntry()
                }
                if (includeConflictImageBytes != null) {
                    zos.putNextEntry(ZipEntry("images/conflict.jpg"))
                    zos.write(includeConflictImageBytes)
                    zos.closeEntry()
                }
            }
            return out.toByteArray()
        }

        val csvRow = "日期,分类,类型,金额,备注,账本,标签\n2026-04-01 10:00:00,餐饮,支出,12,午饭,个人账本,\n"
        val missingRefDetails = JSONArray().put(
            JSONObject()
                .put("target", "")
                .put("account", "")
                .put("note", "午饭")
                .put("time", 1712000000000L)
                .put("receipts", JSONArray().put("missing-in-zip.jpg"))
        )
        assertThrows(IllegalArgumentException::class.java) {
            manager.mergeFromZipBytes(buildCustomZip(csvRow, missingRefDetails, null))
        }

        val conflictDetails = JSONArray().put(
            JSONObject()
                .put("target", "")
                .put("account", "")
                .put("note", "午饭")
                .put("time", 1712000000000L)
                .put("receipts", JSONArray().put("conflict.jpg"))
        )
        assertThrows(IllegalArgumentException::class.java) {
            manager.mergeFromZipBytes(buildCustomZip(csvRow, conflictDetails, byteArrayOf(2, 2, 2)))
        }

        val selfTransferCsv = "日期,分类,类型,金额,备注,账本,标签\n2026-04-01 10:00:00,转账,转账,50,自转,个人账本,\n"
        val selfTransferDetails = JSONArray().put(
            JSONObject()
                .put("target", "个人账本")
                .put("account", "")
                .put("note", "自转")
                .put("time", 1712000000000L)
                .put("receipts", JSONArray())
        )
        assertThrows(IllegalArgumentException::class.java) {
            manager.mergeFromZipBytes(buildCustomZip(selfTransferCsv, selfTransferDetails, null))
        }
    }
}
