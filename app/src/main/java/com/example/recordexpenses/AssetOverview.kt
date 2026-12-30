package com.example.recordexpenses

import com.example.recordexpenses.dao.AccountBalanceSummary
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.database.AppDatabase
import java.io.File
import java.math.BigDecimal
import java.util.concurrent.Callable

internal data class AssetOverview(
    val id: Long,
    val name: String,
    val opening: Opening?,
    val movement: Map<String, Long>
) {
    val fallback = opening?.fallback ?: "未指定"
    val accounts = (opening?.cents.orEmpty().keys + movement.keys).associateWith { account ->
        Math.addExact(opening?.cents?.get(account) ?: 0L, movement[account] ?: 0L)
    }
    val total = accounts.values.fold(0L, Math::addExact)
    val delta = movement.values.fold(0L, Math::addExact)

    fun changeFor(row: Expense, account: String): Long {
        val outgoing = row.ledgerId == id && row.accountName.orEmpty().ifBlank { fallback } == account
        val incoming = row.type == 2 && row.toLedgerId == id && account == fallback
        return when {
            incoming && outgoing -> 0L
            incoming -> row.amountCents
            !outgoing -> 0L
            row.type == 1 -> row.amountCents
            else -> Math.negateExact(row.amountCents)
        }
    }

    fun withInitial(account: String, cents: Long): AssetOverview {
        require(account.isNotBlank())
        val values = opening?.cents.orEmpty().toMutableMap()
        values.putIfAbsent(fallback, 0L)
        values[account] = cents
        return copy(opening = Opening(fallback, values))
    }

    fun requiredOpeningForTarget(account: String, actualCents: Long): Long {
        require(account.isNotBlank())
        return Math.subtractExact(actualCents, movement[account] ?: 0L)
    }

    fun withTargetBalance(account: String, actualCents: Long): AssetOverview =
        withInitial(account, requiredOpeningForTarget(account, actualCents))

    companion object {
        private val currency = Regex("""-?[0-9]+(?:\.[0-9]{1,2})?""")

        fun parseCents(text: String): Long? {
            val clean = text.trim()
            if (!currency.matches(clean)) return null
            return try {
                BigDecimal(clean).movePointRight(2).longValueExact()
            } catch (_: ArithmeticException) {
                null
            }
        }

        fun from(id: Long, name: String, opening: Opening?, summaries: List<AccountBalanceSummary>,
                 incoming: Long): AssetOverview {
            val fallback = opening?.fallback ?: "未指定"
            val changes = Opening(fallback, mapOf(fallback to 0L))
                .balancesFromSummaries(summaries, incoming).toMutableMap()
            if (changes[fallback] == 0L && summaries.none { it.accountName.isNullOrBlank() || it.accountName == fallback }) {
                changes.remove(fallback)
            }
            return AssetOverview(id, name, opening, changes)
        }
    }
}

internal class AssetOverviewStore(private val db: AppDatabase, private val dir: File) {
    private fun snapshot(): List<AssetOverview> {
        val books = AssetBooks.load(db, dir)
        val dao = db.expenseDao()
        val ledgers = db.ledgerDao().allLedgers
        check(ledgers.distinctBy { it.name }.size == ledgers.size)
        return ledgers.map { ledger ->
            AssetOverview.from(ledger.id, ledger.name, books[ledger.name],
                dao.getAccountBalanceSummaries(ledger.id), dao.getIncomingTransferCents(ledger.id))
        }
    }

    fun load(): List<AssetOverview> = db.runInTransaction(Callable { snapshot() })

    fun recent(book: AssetOverview, account: String) =
        db.expenseDao().recentForAccount(book.id, account, account == book.fallback)

    fun save(expected: AssetOverview, account: String, cents: Long): List<AssetOverview> =
        db.runInTransaction(Callable {
            val current = snapshot()
            // Never overwrite a concurrent sync, rename or another editor's changes.
            check(current.singleOrNull { it.id == expected.id } == expected)
            val updated = expected.withInitial(account, cents)
            db.ledgerDao().deleteOpeningsByLedgerId(expected.id)
            AssetBooks.insert(db, expected.id, requireNotNull(updated.opening))
            snapshot().also { check(updated in it) }
        })
}
