package com.example.recordexpenses

import com.example.recordexpenses.dao.AccountBalanceSummary
import com.example.recordexpenses.database.AppDatabase
import com.example.recordexpenses.model.AssetOpening
import com.example.recordexpenses.model.Expense
import org.json.JSONObject
import java.io.File

internal data class Opening(val fallback: String, val cents: Map<String, Long>) {
    init {
        require(fallback in cents && cents.keys.none { it.isBlank() }) { "账户期初数据不完整" }
    }

    fun balances(id: Long, expenses: List<Expense>): Map<String, Long> {
        val result = cents.toMutableMap()
        fun add(name: String, delta: Long) {
            result[name] = Math.addExact(result[name] ?: 0L, delta)
        }
        for (e in expenses) {
            if (e.ledgerId == id) {
                val account = e.accountName.orEmpty().ifBlank { fallback }
                add(account, if (e.type == 1) e.amountCents else Math.negateExact(e.amountCents))
            }
            if (e.type == 2 && e.toLedgerId == id) add(fallback, e.amountCents)
        }
        return result
    }

    fun balancesFromSummaries(
        summaries: List<AccountBalanceSummary>,
        incomingTransferCents: Long
    ): Map<String, Long> {
        val result = cents.toMutableMap()
        fun add(name: String, delta: Long) {
            result[name] = Math.addExact(result[name] ?: 0L, delta)
        }
        for (s in summaries) {
            val account = s.accountName.orEmpty().ifBlank { fallback }
            add(account, s.deltaCents)
        }
        if (incomingTransferCents != 0L) {
            add(fallback, incomingTransferCents)
        }
        return result
    }
}

internal object AssetBooks {
    const val ENTRY = "assets-v1.json"
    private const val LEGACY = "蜜蜂 · 默认账本"

    private fun amounts(json: JSONObject) = json.keys().asSequence().associateWith {
        requireNotNull(json.get(it).toString().toLongOrNull()) { "期初余额必须是整数分" }
    }

    fun legacy(text: String) = Opening("现金流", amounts(JSONObject(text).getJSONObject("opening")))

    fun encode(books: Map<String, Opening>) = JSONObject().apply {
        books.forEach { (name, book) ->
            put(name, JSONObject().put("default", book.fallback).put("cents", JSONObject(book.cents)))
        }
    }.toString()

    fun decode(text: String): Map<String, Opening> {
        val root = JSONObject(text)
        require(root.length() > 0)
        return root.keys().asSequence().associateWith { name ->
            require(name.isNotBlank())
            val item = root.getJSONObject(name)
            Opening(item.getString("default"), amounts(item.getJSONObject("cents")))
        }
    }

    internal fun insert(db: AppDatabase, id: Long, opening: Opening) {
        db.ledgerDao().insertOpenings(opening.cents.map { (name, cents) ->
            AssetOpening(id, name, cents, name == opening.fallback)
        })
    }

    // Caller owns the Room transaction. Never replay legacy transactions or remove the original.
    fun load(db: AppDatabase, dir: File?): Map<String, Opening> {
        val dao = db.ledgerDao()
        val ledgers = dao.allLedgers.associate { it.id to it.name }
        val books = dao.openings.groupBy { it.ledgerId }
            .filterKeys { it in ledgers }
            .mapKeys { ledgers.getValue(it.key) }
            .mapValues { (ledgerName, rows) ->
                val fallback = rows.singleOrNull { it.fallback }
                    ?: throw IllegalStateException("账本「$ledgerName」的账户期初数据异常：缺少或存在多个默认账户")
                Opening(fallback.name, rows.associate { it.name to it.cents })
            }.toMutableMap()
        val file = dir?.let { File(it, "bee-data.json") }
        if (books.isEmpty() && file != null && file.isFile) {
            val id = ledgers.entries.singleOrNull { it.value == LEGACY }?.key
            if (id != null) {
                val opening = legacy(file.readText())
                insert(db, id, opening)
                books[LEGACY] = opening
            }
        }
        return books
    }

    fun restore(db: AppDatabase, dir: File?, incoming: Map<String, Opening>, create: (String) -> Long) {
        val local = load(db, dir)
        val ids = db.ledgerDao().allLedgers.associate { it.name to it.id }
        incoming.forEach { (name, opening) ->
            require(name !in local || local[name] == opening) { "账户期初余额冲突，已取消恢复" }
            if (name !in local) insert(db, ids[name] ?: create(name), opening)
        }
    }
}
