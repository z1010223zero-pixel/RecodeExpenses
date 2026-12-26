package com.example.recordexpenses

import com.example.recordexpenses.dao.LedgerDao
import com.example.recordexpenses.domain.MoneyMath
import com.example.recordexpenses.model.Ledger

internal interface LedgerPreferences {
    fun getActiveLedgerId(): Long
    fun setActiveLedgerId(ledgerId: Long)
    fun getMonthlyBudget(ledgerId: Long): Double
    fun setMonthlyBudget(ledgerId: Long, amount: Double)
}

internal fun LedgerDao.defaultOrCreate(): Long {
    defaultLedger?.let { return it.id }
    allLedgers.firstOrNull()?.let { return it.id }
    val now = databaseTime()
    return insertLedger(Ledger("个人账本", 1, now, now))
}

class LedgerRepository internal constructor(
    private val runner: TransactionRunner,
    private val dao: LedgerDao,
    private val prefs: LedgerPreferences,
    private val bin: RecycleBinRepository,
    private val reclaimer: ImageReclaimer?,
    private val prepareOpenings: Runnable? = null
) {
    companion object {
        @JvmStatic fun normalizeLedgerName(name: String?) = name.orEmpty().trim()
        @JvmStatic fun validateLedgerName(name: String?): String {
            val value = normalizeLedgerName(name)
            require(value.isNotEmpty()) { "账本名称不能为空" }
            require(value != "全部账本" && value != "全部账本（汇总视图）") { "账本名称不能使用系统保留名称" }
            return value
        }
    }

    private fun defaultId(): Long {
        var id = 0L
        runner.runInTransaction { id = dao.defaultOrCreate() }
        return id
    }

    fun getAllLedgers(): List<Ledger> {
        defaultId()
        return dao.allLedgers
    }

    private fun ensureUnique(name: String, exclude: Long) {
        require(dao.countByNormalizedNameExcludeId(name, exclude) == 0 && dao.allLedgers.none {
            it.id != exclude && normalizeLedgerName(it.name).equals(name, ignoreCase = true)
        }) { "账本名称不能重复" }
    }

    fun createLedger(name: String?): Long {
        val clean = validateLedgerName(name)
        defaultId()
        var id = 0L
        runner.runInTransaction {
            ensureUnique(clean, 0)
            val now = databaseTime()
            id = dao.insertLedger(Ledger(clean, 0, now, now))
        }
        return id
    }

    fun renameLedger(id: Long, name: String?) {
        require(id > 0) { "账本不存在" }
        val clean = validateLedgerName(name)
        runner.runInTransaction {
            val row = requireNotNull(dao.getLedgerById(id)) { "账本不存在" }
            ensureUnique(clean, id)
            if (clean != row.name) {
                prepareOpenings?.run()
                dao.renameLedger(id, clean, databaseTime())
            }
        }
    }

    fun deleteLedger(id: Long, target: Long) {
        require(id > 0 && target > 0 && id != target) { "请选择有效的迁移账本" }
        val files = mutableListOf<String>()
        runner.runInTransaction {
            val source = requireNotNull(dao.getLedgerById(id)) { "账本不存在" }
            requireNotNull(dao.getLedgerById(target)) { "账本不存在" }
            prepareOpenings?.run()
            require(dao.openings.none { it.ledgerId == id }) { "该账本含账户期初余额，暂不支持删除合并" }
            require(source.isDefault == 0) { "默认账本不能删除" }
            require(dao.countLedgers() > 1) { "至少保留一个账本" }
            dao.deleteSelfTransferImagesOnMerge(id, target)
            dao.deleteSelfTransfersOnMerge(id, target)
            dao.migrateExpenseLedger(id, target)
            dao.migrateTransferTargetLedger(id, target)
            bin.migrate(id, target, files)
            dao.deleteLedgerById(id)
        }
        reclaimer?.afterCommit(files)
        if (prefs.getActiveLedgerId() == id) setActiveLedger(target)
        prefs.setMonthlyBudget(id, 0.0)
    }

    fun setActiveLedger(id: Long) = prefs.setActiveLedgerId(id)

    fun resolveActiveLedgerId(): Long {
        val id = prefs.getActiveLedgerId()
        if (id == ExpenseRepository.ALL_LEDGERS_ID) {
            defaultId()
            return id
        }
        return dao.getLedgerById(id)?.id ?: defaultId().also(::setActiveLedger)
    }

    fun resolveWriteLedgerId(): Long =
        resolveActiveLedgerId().takeUnless { it == ExpenseRepository.ALL_LEDGERS_ID } ?: defaultId()

    fun resolveMonthlyBudget(id: Long, ledgers: List<Ledger>): Double {
        val explicit = prefs.getMonthlyBudget(id)
        if (explicit > 0 || id != ExpenseRepository.ALL_LEDGERS_ID) return explicit
        return MoneyMath.fromCents(ledgers.fold(0L) { total, row ->
            Math.addExact(total, MoneyMath.toCents(prefs.getMonthlyBudget(row.id)))
        })
    }

    fun setMonthlyBudget(id: Long, amount: Double) = prefs.setMonthlyBudget(id, amount)
}
