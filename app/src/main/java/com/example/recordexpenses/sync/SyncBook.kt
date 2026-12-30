package com.example.recordexpenses.sync

import com.example.recordexpenses.ArchiveIO
import com.example.recordexpenses.AssetBooks
import com.example.recordexpenses.BackupArchiveManager
import com.example.recordexpenses.database.AppDatabase
import com.example.recordexpenses.Opening
import com.example.recordexpenses.model.AssetOpening
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.model.SyncCheckpoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Callable

/** 每个远端保存独立的本地主键映射和上次共同版本，不把本机 Room 主键发送到云端。 */
internal class SyncBook internal constructor(
    private val store: Store,
    val directory: File,
    private val scope: String,
    private val legacyScope: String? = null
) {

    constructor(
        db: AppDatabase,
        directory: File,
        scope: String,
        legacyScope: String? = null,
        legacyOpeningsDir: File? = null
    ) : this(RoomStore(db, legacyOpeningsDir), directory, scope, legacyScope)

    companion object {
        internal const val OPENINGS_CHECKPOINT_KEY = "__openings__"
        internal const val OPENING_LEDGERS_CHECKPOINT_KEY = "__opening_ledgers__"
    }

    data class Link(val id: Long, val base: String?)
    data class Snapshot(
        val links: Map<String, Link>,
        val rows: Map<String, String>,
        val openingBases: Map<String, String> = emptyMap(),
        val openings: Map<String, Opening> = emptyMap(),
        val openingLedgerNames: Map<Long, String> = emptyMap(),
        val ledgerIdsByName: Map<String, Long> = emptyMap(),
        val ledgerNamesById: Map<Long, String> = emptyMap()
    )

    internal interface Store {
        fun <T> runInTransaction(block: () -> T): T
        fun readCheckpoint(scope: String): String?
        fun deleteCheckpoint(scope: String)
        fun saveCheckpoint(checkpoint: SyncCheckpoint)
        fun allLedgers(): List<Ledger>
        fun defaultLedger(): Ledger?
        fun insertLedger(ledger: Ledger): Long
        fun renameLedger(id: Long, name: String, updatedAt: String) {}
        fun allExpenses(): List<Expense>
        fun insertExpense(expense: Expense): Long
        fun updateExpense(expense: Expense)
        fun deleteExpense(id: Long)
        fun allExpenseImages(): List<ExpenseImage>
        fun deleteExpenseImagesByExpenseId(expenseId: Long)
        fun insertExpenseImages(images: List<ExpenseImage>)
        fun allJournals(): List<Journal>
        fun insertJournal(journal: Journal): Long
        fun updateJournal(journal: Journal)
        fun deleteJournalById(id: Long)
        fun journalImagesByJournalIds(journalIds: List<Long>): List<JournalImage>
        fun deleteJournalImagesByJournalId(journalId: Long)
        fun insertJournalImage(image: JournalImage)
        fun prepareLegacyOpenings() {}
        fun openings(): List<AssetOpening> = emptyList()
        fun deleteOpeningsByLedgerId(ledgerId: Long) {}
        fun insertOpenings(rows: List<AssetOpening>) {}
    }

    private class RoomStore(private val db: AppDatabase, private val legacyOpeningsDir: File? = null) : Store {
        override fun <T> runInTransaction(block: () -> T): T =
            db.runInTransaction(Callable { block() })

        override fun readCheckpoint(scope: String): String? = db.syncCheckpointDao().read(scope)
        override fun deleteCheckpoint(scope: String) = db.syncCheckpointDao().delete(scope)
        override fun saveCheckpoint(checkpoint: SyncCheckpoint) = db.syncCheckpointDao().save(checkpoint)
        override fun allLedgers(): List<Ledger> = db.ledgerDao().allLedgers
        override fun defaultLedger(): Ledger? = db.ledgerDao().defaultLedger
        override fun insertLedger(ledger: Ledger): Long = db.ledgerDao().insertLedger(ledger)
        override fun renameLedger(id: Long, name: String, updatedAt: String) =
            db.ledgerDao().renameLedger(id, name, updatedAt)
        override fun prepareLegacyOpenings() {
            if (legacyOpeningsDir != null) {
                AssetBooks.load(db, legacyOpeningsDir)
            }
        }
        override fun openings(): List<AssetOpening> = db.ledgerDao().openings
        override fun deleteOpeningsByLedgerId(ledgerId: Long) = db.ledgerDao().deleteOpeningsByLedgerId(ledgerId)
        override fun insertOpenings(rows: List<AssetOpening>) = db.ledgerDao().insertOpenings(rows)
        override fun allExpenses(): List<Expense> = db.expenseDao().allExpenses
        override fun insertExpense(expense: Expense): Long = db.expenseDao().insertExpense(expense)
        override fun updateExpense(expense: Expense) = db.expenseDao().updateExpense(expense)
        override fun deleteExpense(id: Long) = db.expenseDao().deleteExpense(id)
        override fun allExpenseImages(): List<ExpenseImage> = db.expenseImageDao().allImages
        override fun deleteExpenseImagesByExpenseId(expenseId: Long) =
            db.expenseImageDao().deleteByExpenseId(expenseId)
        override fun insertExpenseImages(images: List<ExpenseImage>) =
            db.expenseImageDao().insertExpenseImages(images)
        override fun allJournals(): List<Journal> = db.journalDao().allJournals
        override fun insertJournal(journal: Journal): Long = db.journalDao().insertJournal(journal)
        override fun updateJournal(journal: Journal) = db.journalDao().updateJournal(journal)
        override fun deleteJournalById(id: Long) = db.journalDao().deleteById(id)
        override fun journalImagesByJournalIds(journalIds: List<Long>): List<JournalImage> =
            db.journalImageDao().getByJournalIds(journalIds)
        override fun deleteJournalImagesByJournalId(journalId: Long) =
            db.journalImageDao().deleteByJournalId(journalId)
        override fun insertJournalImage(image: JournalImage) =
            db.journalImageDao().insertJournalImage(image)
    }

    private fun save(
        links: Map<String, Link>,
        openingBases: Map<String, String>,
        openingLedgerNames: Map<Long, String>
    ) {
        val state = JSONObject()
        links.forEach { (uuid, link) ->
            state.put(uuid, JSONArray().put(link.id).put(link.base ?: JSONObject.NULL))
        }
        if (openingBases.isNotEmpty()) {
            val openingsObj = JSONObject()
            openingBases.keys.sorted().forEach { ledgerName ->
                openingsObj.put(ledgerName, openingBases.getValue(ledgerName))
            }
            state.put(OPENINGS_CHECKPOINT_KEY, openingsObj)
        }
        if (openingLedgerNames.isNotEmpty()) {
            val ledgerNamesObj = JSONObject()
            openingLedgerNames.keys.sorted().forEach { ledgerId ->
                ledgerNamesObj.put(ledgerId.toString(), openingLedgerNames.getValue(ledgerId))
            }
            state.put(OPENING_LEDGERS_CHECKPOINT_KEY, ledgerNamesObj)
        }
        store.saveCheckpoint(SyncCheckpoint(scope, state.toString()))
    }

    private fun readOpeningsInTx(): Map<String, Opening> {
        store.prepareLegacyOpenings()
        val ledgers = store.allLedgers().associate { it.id to it.name }
        return store.openings().groupBy { it.ledgerId }
            .filterKeys { it in ledgers }
            .mapKeys { ledgers.getValue(it.key) }
            .mapValues { (ledgerName, rows) ->
                val fallback = rows.singleOrNull { it.fallback }
                    ?: throw IllegalStateException("账本「$ledgerName」的账户期初数据异常：缺少或存在多个默认账户")
                Opening(fallback.name, rows.associate { it.name to it.cents })
            }
    }

    private fun snapshot(remote: Map<String, String> = emptyMap()): Snapshot {
        val state = JSONObject(store.readCheckpoint(scope) ?: "{}")
        val openingBases = mutableMapOf<String, String>()
        state.optJSONObject(OPENINGS_CHECKPOINT_KEY)?.let { obj ->
            obj.keys().asSequence().forEach { ledgerName ->
                if (!obj.isNull(ledgerName)) {
                    openingBases[ledgerName] = obj.getString(ledgerName)
                }
            }
        }
        val openingLedgerNames = mutableMapOf<Long, String>()
        val rawLedgerNames = state.optJSONObject(OPENING_LEDGERS_CHECKPOINT_KEY)
        if (rawLedgerNames != null) {
            rawLedgerNames.keys().asSequence().forEach { idKey ->
                val id = idKey.toLongOrNull()
                if (id != null && !rawLedgerNames.isNull(idKey)) {
                    openingLedgerNames[id] = rawLedgerNames.getString(idKey)
                }
            }
        }
        val links = state.keys().asSequence()
            .filter { it != OPENINGS_CHECKPOINT_KEY && it != OPENING_LEDGERS_CHECKPOINT_KEY }
            .associateWith { uuid ->
                val a = state.getJSONArray(uuid)
                Link(a.getLong(0), if (a.isNull(1)) null else a.getString(1))
            }.toMutableMap()
        val ids = links.entries.associate { (uuid, link) -> uuid.first() to link.id to uuid }
        val rows = mutableMapOf<String, String>()
        fun image(kind: Char, id: Long, uri: String?, label: () -> String): String {
            BackupArchiveManager.resolveExportableImageName(uri, directory)?.let { return it }
            // unpack already validated the staged files. Only reuse the same record's image.
            val name = BackupArchiveManager.extractFileImageName(uri)
            val row = ids[kind to id]?.let { remote[it] }
            val local = name?.let { File(directory, it) }
            if (name != null && local != null && (!local.exists() || local.isFile && local.length() == 0L)
                && !row.isNullOrEmpty()) {
                val files = JSONArray(row).getJSONArray(0)
                if ((0 until files.length()).any { files.getString(it) == name }) return name
            }
            error("${label()} #$id 的图片 ${name ?: "外部引用"} 不可用。请在设置 → 数据完整性检查中修复。")
        }
        fun record(kind: Char, id: Long, payload: JSONArray) {
            val uuid = ids[kind to id] ?: "$kind:" + UUID.randomUUID()
            links.putIfAbsent(uuid, Link(id, null))
            rows[uuid] = payload.toString()
        }
        val ledgers = store.allLedgers().associate { it.id to it.name }
        require(ledgers.values.distinct().size == ledgers.size) { "存在同名账本，请先重命名" }
        val ledgerIdsByName = ledgers.entries.associate { (id, name) -> name to id }
        if (rawLedgerNames == null && openingBases.isNotEmpty()) {
            openingBases.keys.forEach { syncedName ->
                ledgerIdsByName[syncedName]?.let { id -> openingLedgerNames[id] = syncedName }
            }
        }
        val fallbackLedgerName = store.defaultLedger()?.name
            ?: ledgers.values.firstOrNull()
            ?: "个人账本"
        val receipts = store.allExpenseImages().groupBy { it.expenseId }
        for (e in store.allExpenses()) {
            val files = receipts[e.id].orEmpty().map {
                image('e', e.id, it.uri) { "账单 ${e.category} ${e.date ?: "日期未知"}" }
            }
            val to = BackupArchiveManager.resolveTransferTargetName(e, ledgers)
            val ledgerName = ledgers[e.ledgerId] ?: fallbackLedgerName
            val timeMillis = BackupArchiveManager.resolveExpenseTimestamp(e)
            record('e', e.id, JSONArray().put(JSONArray(files)).put(ledgerName)
                .put(e.category.orEmpty()).put(e.amountCents).put(e.type).put(timeMillis)
                .put(e.note.orEmpty()).put(e.accountName.orEmpty()).put(e.tags.orEmpty()).put(to)
                .put(e.source.orEmpty()).put(e.status.orEmpty()).put(e.createdAt.orEmpty()).put(e.updatedAt.orEmpty()))
        }
        val journals = store.allJournals()
        val images = journals.map { it.id }.chunked(900)
            .flatMap { store.journalImagesByJournalIds(it) }.groupBy { it.journalId }
        for (j in journals) {
            val files = images[j.id].orEmpty().map {
                image('j', j.id, it.uri) { "手帐 ${j.journalDate}" }
            }
            record('j', j.id, JSONArray().put(JSONArray(files)).put(j.journalDate.orEmpty()).put(j.kind.orEmpty())
                .put(j.mood.orEmpty()).put(j.content.orEmpty()).put(j.createdAt.orEmpty()).put(j.updatedAt.orEmpty()))
        }
        for (uuid in links.keys) rows.putIfAbsent(uuid, "")
        return Snapshot(
            links = links,
            rows = rows,
            openingBases = openingBases.toMap(),
            openings = readOpeningsInTx(),
            openingLedgerNames = openingLedgerNames.toMap(),
            ledgerIdsByName = ledgerIdsByName,
            ledgerNamesById = ledgers
        )
    }

    fun prepare(remote: Map<String, String> = emptyMap()): Snapshot = store.runInTransaction {
        val current = store.readCheckpoint(scope)
        val old = legacyScope?.takeIf { it != scope && store.readCheckpoint(it) != null }
        if (current == null && old != null) {
            store.saveCheckpoint(SyncCheckpoint(scope, checkNotNull(store.readCheckpoint(old))))
        }
        if (current == null && old == null && remote.isNotEmpty() &&
            (store.allExpenses().isNotEmpty() || store.allJournals().isNotEmpty())) {
            error("本机和云端都有数据，未找到对应同步基线。请在设置 → 数据完整性检查中确认来源。")
        }
        if (old != null) store.deleteCheckpoint(old)
        snapshot(remote).also { save(it.links, it.openingBases, it.openingLedgerNames) }
    }

    // Explicit, non-destructive copy for a moved archive. Never guess from other accounts.
    fun bind(source: String?, remote: Map<String, String>) = store.runInTransaction {
        check(store.readCheckpoint(scope) == null && legacyScope?.let(store::readCheckpoint) == null) {
            "当前配置已有基线，请重新检查"
        }
        check(remote.isNotEmpty()) { "云端无数据，请直接同步" }
        val state = if (source == null) "{}" else {
            val raw = checkNotNull(store.readCheckpoint(source)) { "旧配置没有同步记录" }
            val json = JSONObject(raw)
            val known = json.keys().asSequence()
                .filter {
                    it != OPENINGS_CHECKPOINT_KEY &&
                        it != OPENING_LEDGERS_CHECKPOINT_KEY &&
                        !json.getJSONArray(it).isNull(1)
                }
                .toList()
            check(known.isNotEmpty() && known.all { it in remote }) { "云端记录与原配置不匹配，未更改基线" }
            raw
        }
        store.saveCheckpoint(SyncCheckpoint(scope, state))
    }

    /** 网络请求期间有本地写入时，拒绝用旧快照覆盖；下一轮按原基线重试。 */
    fun commit(
        before: Snapshot,
        merged: Map<String, String>,
        accepted: Map<String, String>,
        openings: Map<String, Opening> = emptyMap(),
        acceptedOpenings: Map<String, Opening> = openings,
        renames: Map<Long, String> = emptyMap(),
        removedOpeningNames: Set<String> = emptySet(),
        acceptedLedgerRenames: Set<Long> = emptySet()
    ) {
        store.runInTransaction {
            check(snapshot() == before) { "同步期间本机记录发生变化，请重新同步" }
            val nowTs = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            renames.forEach { (ledgerId, newName) ->
                require(newName.isNotBlank())
                store.renameLedger(ledgerId, newName, nowTs)
            }
            val ledgers = store.allLedgers().associate { it.name to it.id }.toMutableMap()
            require(ledgers.size == store.allLedgers().size) { "存在同名账本，请先重命名" }
            fun ledger(name: String): Long {
                require(name.isNotBlank())
                return ledgers.getOrPut(name) {
                    store.insertLedger(Ledger(name, if (ledgers.isEmpty()) 1 else 0, nowTs, nowTs))
                }
            }
            val links = before.links.toMutableMap()
            for ((uuid, row) in merged) {
                val old = links[uuid]
                var id = old?.id ?: 0L
                if (row != before.rows[uuid]) {
                    val isExpense = uuid.startsWith("e:")
                    if (before.rows[uuid].isNullOrEmpty()) id = 0L
                    if (id != 0L) {
                        if (isExpense) store.deleteExpenseImagesByExpenseId(id)
                        else store.deleteJournalImagesByJournalId(id)
                    }
                    if (row.isEmpty()) {
                        if (id != 0L) {
                            if (isExpense) store.deleteExpense(id) else store.deleteJournalById(id)
                        }
                        id = 0
                    } else {
                        val data = JSONArray(row)
                        val files = data.getJSONArray(0)
                        val uris = List(files.length()) { i ->
                            val file = File(directory, ArchiveIO.imageName(files.getString(i)))
                            require(file.isFile && file.length() > 0) { "缺少同步图片" }
                            BackupArchiveManager.toFileUriString(file)
                        }
                        if (isExpense) {
                            val exp = Expense().apply {
                                ledgerId = ledger(data.getString(1))
                                category = data.getString(2)
                                amountCents = data.getLong(3)
                                type = data.getInt(4)
                                date = Date(data.getLong(5))
                                note = data.getString(6)
                                accountName = data.getString(7)
                                tags = data.getString(8)
                                if (type == 2) {
                                    val targetName = data.getString(9).trim()
                                    if (targetName.isNotEmpty()) {
                                        toLedgerId = ledger(targetName)
                                    }
                                }
                                source = data.getString(10)
                                status = data.getString(11)
                                createdAt = data.getString(12)
                                updatedAt = data.getString(13)
                                require(type in 0..2 && amountCents > 0 && ledgerId != toLedgerId)
                            }
                            exp.id = id
                            if (id == 0L) id = store.insertExpense(exp)
                            else store.updateExpense(exp)
                            store.insertExpenseImages(uris.mapIndexed { i, uri ->
                                ExpenseImage(id, uri, i, exp.createdAt)
                            })
                        } else {
                            val j = Journal(data.getString(1), data.getString(2), data.getString(3),
                                data.getString(4), data.getString(5), data.getString(6))
                            j.id = id
                            if (id == 0L) id = store.insertJournal(j)
                            else store.updateJournal(j)
                            uris.forEachIndexed { i, uri ->
                                store.insertJournalImage(JournalImage(id, uri, i, j.createdAt))
                            }
                        }
                    }
                }
                links[uuid] = Link(id, accepted[uuid]?.let(SyncMerge::hash) ?: old?.base)
            }
            if (openings.isNotEmpty()) {
                val existingByLedger = store.openings().groupBy { it.ledgerId }
                openings.forEach { (ledgerName, opening) ->
                    val ledgerId = ledger(ledgerName)
                    val desired = opening.cents.map { (acct, cents) ->
                        AssetOpening(ledgerId, acct, cents, acct == opening.fallback)
                    }
                    val current = existingByLedger[ledgerId].orEmpty()
                    val unchanged = current.size == desired.size &&
                        current.associate { it.name to (it.cents to it.fallback) } ==
                        desired.associate { it.name to (it.cents to it.fallback) }
                    if (!unchanged) {
                        if (current.isNotEmpty()) {
                            store.deleteOpeningsByLedgerId(ledgerId)
                        }
                        store.insertOpenings(desired)
                    }
                }
            }
            val nextOpeningBases = before.openingBases.toMutableMap()
            removedOpeningNames.forEach { nextOpeningBases.remove(it) }
            acceptedOpenings.forEach { (ledgerName, opening) ->
                nextOpeningBases[ledgerName] = SyncMerge.hash(CloudSyncManager.encodeOpening(opening))
            }
            val nextOpeningLedgerNames = before.openingLedgerNames.toMutableMap()
            if (removedOpeningNames.isNotEmpty()) {
                nextOpeningLedgerNames.entries.removeAll { (_, name) ->
                    name in removedOpeningNames && name !in acceptedOpenings
                }
            }
            renames.forEach { (ledgerId, newName) ->
                nextOpeningLedgerNames[ledgerId] = newName
            }
            acceptedLedgerRenames.forEach { ledgerId ->
                before.ledgerNamesById[ledgerId]?.let { currentName ->
                    nextOpeningLedgerNames[ledgerId] = currentName
                }
            }
            acceptedOpenings.keys.forEach { ledgerName ->
                ledgers[ledgerName]?.let { ledgerId ->
                    nextOpeningLedgerNames[ledgerId] = ledgerName
                }
            }
            save(links, nextOpeningBases, nextOpeningLedgerNames)
        }
    }

    fun readOpenings(): Map<String, Opening> = store.runInTransaction { readOpeningsInTx() }

    fun applyOpenings(incoming: Map<String, Opening>) {
        if (incoming.isEmpty()) return
        store.runInTransaction {
            val ledgers = store.allLedgers().associate { it.name to it.id }.toMutableMap()
            val existingByLedger = store.openings().groupBy { it.ledgerId }
            val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            incoming.forEach { (ledgerName, opening) ->
                val ledgerId = ledgers[ledgerName] ?: store.insertLedger(
                    Ledger(ledgerName, if (ledgers.isEmpty()) 1 else 0, now, now)
                ).also {
                    ledgers[ledgerName] = it
                }
                if (ledgerId !in existingByLedger) {
                    store.insertOpenings(opening.cents.map { (acct, cents) ->
                        AssetOpening(ledgerId, acct, cents, acct == opening.fallback)
                    })
                }
            }
        }
    }
}
