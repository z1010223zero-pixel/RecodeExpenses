package com.example.recordexpenses

import com.example.recordexpenses.dao.DeletedTransactionDao
import com.example.recordexpenses.dao.LedgerDao
import com.example.recordexpenses.domain.MoneyMath
import com.example.recordexpenses.model.DeletedTransaction
import com.example.recordexpenses.model.Expense
import java.util.Calendar
import java.util.Date
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal object ExpenseSnapshot {
    fun encode(row: Expense, images: List<String>): String = JSONObject().apply {
        put("id", row.id)
        put("ledgerId", row.ledgerId)
        put("category", row.category.orEmpty())
        put("amountCents", row.amountCents)
        put("amount", row.amount) // Retain the legacy reader's display field.
        put("type", row.type)
        put("date", row.date?.time ?: JSONObject.NULL)
        put("note", row.note.orEmpty())
        put("toLedgerId", row.toLedgerId ?: JSONObject.NULL)
        put("tags", row.tags ?: JSONObject.NULL)
        put("accountName", row.accountName.orEmpty())
        put("source", row.source ?: JSONObject.NULL)
        put("status", row.status ?: JSONObject.NULL)
        put("createdAt", row.createdAt ?: JSONObject.NULL)
        put("updatedAt", row.updatedAt ?: JSONObject.NULL)
        if (images.isNotEmpty()) put("receiptUris", JSONArray(images))
    }.toString()

    fun cents(data: JSONObject): Long = if (data.has("amountCents")) data.getLong("amountCents")
        else MoneyMath.toCents(data.getDouble("amount"))

    fun decode(data: JSONObject) = Expense().apply {
        id = data.optLong("id", 0)
        ledgerId = data.optLong("ledgerId", 1)
        category = data.optString("category", "")
        amountCents = cents(data)
        type = data.optInt("type", ExpenseRepository.TYPE_EXPENSE)
        date = if (data.isNull("date")) Date() else Date(data.getLong("date"))
        note = data.optString("note", "")
        accountName = data.optString("accountName", "")
        source = data.optString("source", "manual")
        status = data.optString("status", "confirmed")
        if (!data.isNull("createdAt")) createdAt = data.getString("createdAt")
        if (!data.isNull("updatedAt")) updatedAt = data.getString("updatedAt")
        if (!data.isNull("tags")) tags = data.getString("tags")
        if (!data.isNull("toLedgerId")) toLedgerId = data.getLong("toLedgerId")
    }

    fun receipts(data: JSONObject): List<String> {
        val array = data.optJSONArray("receiptUris") ?: return emptyList()
        return List(array.length()) { array.optString(it, "") }.filter { it.isNotEmpty() }
    }
}

class RecycleBinRepository internal constructor(
    private val runner: TransactionRunner,
    private val bin: DeletedTransactionDao,
    private val ledgers: LedgerDao,
    private val records: TransactionRepository,
    private val reclaimer: ImageReclaimer?
) {
    fun listRecycleBin(): List<DeletedTransaction> = bin.listAll()

    fun deleteExpense(row: Expense?) {
        if (row == null) return
        val expires = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 7) }
        runner.runInTransaction {
            val uris = records.listExpenseImages(row.id).mapNotNull { it.uri }.filter { it.isNotEmpty() }
            bin.insertDeletedTransaction(DeletedTransaction(row.id, ExpenseSnapshot.encode(row, uris),
                databaseTime(), databaseTime(expires.time)))
            records.remove(row.id)
        }
    }

    fun restoreExpense(id: Long) {
        val raw = checkNotNull(bin.getById(id)?.snapshotJson) { "记录不存在或已被清理" }
        val data = JSONObject(raw)
        val row = ExpenseSnapshot.decode(data)
        runner.runInTransaction {
            check(bin.getById(id)?.snapshotJson == raw) { "回收站记录已变更，请刷新后重试" }
            if (ledgers.getLedgerById(row.ledgerId) == null) row.ledgerId = ledgers.defaultOrCreate()
            if (row.type == ExpenseRepository.TYPE_TRANSFER) {
                val target = row.toLedgerId
                check(target != null && target != row.ledgerId && ledgers.getLedgerById(target) != null) {
                    "转账关联账本不存在，无法恢复"
                }
            }
            records.insertExpense(row)
            records.attach(row.id, ExpenseSnapshot.receipts(data))
            bin.deleteById(id)
        }
    }

    private fun receipts(row: DeletedTransaction) = try {
        ExpenseSnapshot.receipts(JSONObject(row.snapshotJson.orEmpty()))
    } catch (_: JSONException) {
        emptyList<String>()
    }

    fun purgeExpense(id: Long) {
        val files = mutableListOf<String>()
        runner.runInTransaction {
            bin.getById(id)?.let { files.addAll(receipts(it)) }
            bin.deleteById(id)
        }
        reclaimer?.afterCommit(files)
    }

    fun purgeExpired() {
        val files = mutableListOf<String>()
        runner.runInTransaction { expire(files) }
        reclaimer?.afterCommit(files)
    }

    private fun expire(files: MutableList<String>) {
        val now = databaseTime()
        for (row in bin.listAll()) {
            if (row.expireAt != null && row.expireAt < now) files.addAll(receipts(row))
        }
        bin.deleteExpired(now)
    }

    // Called inside the ledger merge transaction. Reclaim files only after its commit.
    internal fun migrate(source: Long, target: Long, files: MutableList<String>) {
        expire(files)
        for (row in bin.listAll()) {
            try {
                val data = JSONObject(row.snapshotJson.orEmpty())
                val from = data.optLong("ledgerId", -1)
                val to = data.optLong("toLedgerId", -1)
                if (from != source && to != source) continue
                if (from == source) data.put("ledgerId", target)
                if (to == source) data.put("toLedgerId", target)
                if (data.optInt("type") == ExpenseRepository.TYPE_TRANSFER &&
                    data.optLong("ledgerId", -1) == target && data.optLong("toLedgerId", -1) == target) {
                    files.addAll(ExpenseSnapshot.receipts(data))
                    bin.deleteById(row.id)
                } else bin.updateSnapshot(row.id, data.toString())
            } catch (error: JSONException) {
                throw IllegalStateException("回收站数据异常，账本合并已取消", error)
            }
        }
    }
}
