package com.example.recordexpenses.sync

import android.net.Uri
import com.example.recordexpenses.ArchiveIO
import com.example.recordexpenses.database.AppDatabase
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import com.example.recordexpenses.model.SyncCheckpoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

/** 每个远端保存独立的本地主键映射和上次共同版本，不把本机 Room 主键发送到云端。 */
internal class SyncBook(private val db: AppDatabase, val directory: File, private val scope: String) {

    data class Link(val id: Long, val base: String?)
    data class Snapshot(val links: Map<String, Link>, val rows: Map<String, String>)

    private fun save(links: Map<String, Link>) {
        val state = JSONObject()
        links.forEach { (uuid, link) ->
            state.put(uuid, JSONArray().put(link.id).put(link.base ?: JSONObject.NULL))
        }
        db.syncCheckpointDao().save(SyncCheckpoint(scope, state.toString()))
    }

    private fun snapshot(): Snapshot {
        val state = JSONObject(db.syncCheckpointDao().read(scope) ?: "{}")
        val links = state.keys().asSequence().associateWith { uuid ->
            val a = state.getJSONArray(uuid)
            Link(a.getLong(0), if (a.isNull(1)) null else a.getString(1))
        }.toMutableMap()
        val ids = links.entries.associate { (uuid, link) -> uuid.first() to link.id to uuid }
        val rows = mutableMapOf<String, String>()
        fun record(kind: Char, id: Long, payload: JSONArray) {
            val uuid = ids[kind to id] ?: "$kind:" + UUID.randomUUID()
            links.putIfAbsent(uuid, Link(id, null))
            rows[uuid] = payload.toString()
        }
        fun name(uri: String) = ArchiveIO.imageName(requireNotNull(Uri.parse(uri).lastPathSegment))
        val ledgers = db.ledgerDao().allLedgers.associate { it.id to it.name }
        require(ledgers.values.distinct().size == ledgers.size) { "存在同名账本，请先重命名" }
        val receipts = db.expenseImageDao().allImages.groupBy { it.expenseId }
        for (e in db.expenseDao().allExpenses) {
            val files = receipts[e.id].orEmpty().map { name(it.uri) }
            val to = if (e.type == 2) requireNotNull(ledgers[e.toLedgerId]) { "转账缺少目标账本" } else ""
            record('e', e.id, JSONArray().put(JSONArray(files)).put(ledgers.getValue(e.ledgerId))
                .put(e.category.orEmpty()).put(e.amountCents).put(e.type).put(e.date.time)
                .put(e.note.orEmpty()).put(e.accountName.orEmpty()).put(e.tags.orEmpty()).put(to)
                .put(e.source.orEmpty()).put(e.status.orEmpty()).put(e.createdAt.orEmpty()).put(e.updatedAt.orEmpty()))
        }
        val journals = db.journalDao().allJournals
        val images = journals.map { it.id }.chunked(900)
            .flatMap { db.journalImageDao().getByJournalIds(it) }.groupBy { it.journalId }
        for (j in journals) {
            val files = images[j.id].orEmpty().map { name(it.uri) }
            record('j', j.id, JSONArray().put(JSONArray(files)).put(j.journalDate).put(j.kind)
                .put(j.mood.orEmpty()).put(j.content.orEmpty()).put(j.createdAt.orEmpty()).put(j.updatedAt.orEmpty()))
        }
        for (uuid in links.keys) rows.putIfAbsent(uuid, "")
        return Snapshot(links, rows)
    }

    fun prepare(): Snapshot = db.runInTransaction(java.util.concurrent.Callable {
        snapshot().also { save(it.links) }
    })

    /** 网络请求期间有本地写入时，拒绝用旧快照覆盖；下一轮按原基线重试。 */
    fun commit(before: Snapshot, merged: Map<String, String>, accepted: Map<String, String>) {
        db.runInTransaction {
            check(snapshot() == before) { "同步期间本机记录发生变化，请重新同步" }
            val ledgers = db.ledgerDao().allLedgers.associate { it.name to it.id }.toMutableMap()
            fun ledger(name: String): Long {
                require(name.isNotBlank())
                return ledgers.getOrPut(name) {
                    val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(Date())
                    db.ledgerDao().insertLedger(Ledger(name, if (ledgers.isEmpty()) 1 else 0, now, now))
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
                        if (isExpense) db.expenseImageDao().deleteByExpenseId(id)
                        else db.journalImageDao().deleteByJournalId(id)
                    }
                    if (row.isEmpty()) {
                        if (id != 0L) {
                            if (isExpense) db.expenseDao().deleteExpense(id) else db.journalDao().deleteById(id)
                        }
                        id = 0
                    } else {
                        val data = JSONArray(row)
                        val files = data.getJSONArray(0)
                        val uris = List(files.length()) { i ->
                            val file = File(directory, ArchiveIO.imageName(files.getString(i)))
                            require(file.isFile && file.length() > 0) { "缺少同步图片" }
                            Uri.fromFile(file).toString()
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
                                if (type == 2) toLedgerId = ledger(data.getString(9))
                                source = data.getString(10)
                                status = data.getString(11)
                                createdAt = data.getString(12)
                                updatedAt = data.getString(13)
                                require(type in 0..2 && amountCents > 0 && ledgerId != toLedgerId)
                            }
                            exp.id = id
                            if (id == 0L) id = db.expenseDao().insertExpense(exp)
                            else db.expenseDao().updateExpense(exp)
                            db.expenseImageDao().insertExpenseImages(uris.mapIndexed { i, uri ->
                                ExpenseImage(id, uri, i, exp.createdAt)
                            })
                        } else {
                            val j = Journal(data.getString(1), data.getString(2), data.getString(3),
                                data.getString(4), data.getString(5), data.getString(6))
                            j.id = id
                            if (id == 0L) id = db.journalDao().insertJournal(j)
                            else db.journalDao().updateJournal(j)
                            uris.forEachIndexed { i, uri ->
                                db.journalImageDao().insertJournalImage(JournalImage(id, uri, i, j.createdAt))
                            }
                        }
                    }
                }
                links[uuid] = Link(id, accepted[uuid]?.let(SyncMerge::hash) ?: old?.base)
            }
            save(links)
        }
    }
}
