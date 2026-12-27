package com.example.recordexpenses

import com.example.recordexpenses.dao.CategoryDao
import com.example.recordexpenses.dao.DeletedTransactionDao
import com.example.recordexpenses.dao.ExpenseDao
import com.example.recordexpenses.dao.ExpenseImageDao
import com.example.recordexpenses.dao.LedgerDao
import com.example.recordexpenses.domain.AnomalyPolicy
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.DeletedTransaction
import org.json.JSONObject
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.model.Ledger
import java.lang.reflect.Proxy
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #10（账本名称唯一性、重命名、安全删除迁移）与 Issue #13（BETWEEN 日期上界 23:59:59.999 修复）JVM 单元测试。
 */
class LedgerAndDayRangeTest {
    @Test fun unexpiredMalformedSnapshotBlocksLedgerRemoval() {
        val harness = RepoHarness()
        val id = harness.repository.createLedger("旅行")
        harness.bin.add(DeletedTransaction(1, "broken", "", "2999-01-01 00:00:00"))
        assertThrows(IllegalStateException::class.java) { harness.repository.deleteLedger(id, 1L) }
        assertTrue(harness.ledgers.any { it.id == id })
    }


    private fun cal(
        year: Int,
        monthZero: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
        millis: Int
    ): Date = Calendar.getInstance().apply {
        set(year, monthZero, day, hour, minute, second)
        set(Calendar.MILLISECOND, millis)
    }.time

    private fun inBetween(target: Date, range: ExpenseRepository.DateRange): Boolean =
        !target.before(range.start) && !target.after(range.end)

    @Test
    fun createDayRangeCoversExactDayAndExcludesNextDayMidnight() {
        val midDay = cal(2026, Calendar.MAY, 15, 14, 32, 18, 456)
        val range = ExpenseRepository.createDayRange(midDay)

        val expectedStart = cal(2026, Calendar.MAY, 15, 0, 0, 0, 0)
        val expectedEnd = cal(2026, Calendar.MAY, 15, 23, 59, 59, 999)
        assertEquals(expectedStart, range.start)
        assertEquals(expectedEnd, range.end)

        assertTrue(inBetween(cal(2026, Calendar.MAY, 15, 0, 0, 0, 0), range))
        assertTrue(inBetween(cal(2026, Calendar.MAY, 15, 23, 59, 59, 999), range))
        assertFalse(inBetween(cal(2026, Calendar.MAY, 14, 23, 59, 59, 999), range))
        // 回归核心：SQLite BETWEEN 闭区间下，次日 00:00:00.000（+1ms）必须排除
        assertFalse(inBetween(cal(2026, Calendar.MAY, 16, 0, 0, 0, 0), range))
    }

    @Test
    fun createDayRangeHandlesLeapDayAndYearBoundaryAndRejectsNull() {
        val leapRange = ExpenseRepository.createDayRange(cal(2024, Calendar.FEBRUARY, 29, 23, 59, 59, 999))
        assertEquals(cal(2024, Calendar.FEBRUARY, 29, 0, 0, 0, 0), leapRange.start)
        assertEquals(cal(2024, Calendar.FEBRUARY, 29, 23, 59, 59, 999), leapRange.end)
        assertFalse(inBetween(cal(2024, Calendar.MARCH, 1, 0, 0, 0, 0), leapRange))

        val yearEndRange = ExpenseRepository.createDayRange(cal(2026, Calendar.DECEMBER, 31, 0, 0, 0, 0))
        assertEquals(cal(2026, Calendar.DECEMBER, 31, 0, 0, 0, 0), yearEndRange.start)
        assertEquals(cal(2026, Calendar.DECEMBER, 31, 23, 59, 59, 999), yearEndRange.end)
        assertFalse(inBetween(cal(2027, Calendar.JANUARY, 1, 0, 0, 0, 0), yearEndRange))

        assertThrows(IllegalArgumentException::class.java) {
            ExpenseRepository.createDayRange(null)
        }
    }

    @Test
    fun anomalyThirtyDayWindowUpperBoundUsesDayEndAndExcludesTomorrowMidnight() {
        val dayRange = ExpenseRepository.createDayRange(cal(2026, Calendar.JUNE, 10, 9, 15, 0, 0))
        val windowStart = Calendar.getInstance().apply {
            time = dayRange.start
            add(Calendar.DAY_OF_YEAR, -(AnomalyPolicy.WINDOW_DAYS - 1))
        }.time
        val windowRange = ExpenseRepository.DateRange(windowStart, dayRange.end)

        assertTrue(inBetween(cal(2026, Calendar.MAY, 12, 0, 0, 0, 0), windowRange))
        assertTrue(inBetween(cal(2026, Calendar.JUNE, 10, 23, 59, 59, 999), windowRange))
        assertFalse(inBetween(cal(2026, Calendar.MAY, 11, 23, 59, 59, 999), windowRange))
        assertFalse(inBetween(cal(2026, Calendar.JUNE, 11, 0, 0, 0, 0), windowRange))
    }

    @Test
    fun validateLedgerNameRejectsBlankAndReservedNamesAndTrims() {
        assertEquals("旅行账本", ExpenseRepository.validateLedgerName("  旅行账本 \t"))
        assertThrows(IllegalArgumentException::class.java) {
            ExpenseRepository.validateLedgerName(null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ExpenseRepository.validateLedgerName("")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ExpenseRepository.validateLedgerName("   \n\t ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ExpenseRepository.validateLedgerName(" 全部账本 ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ExpenseRepository.validateLedgerName("全部账本（汇总视图）")
        }
    }

    @Test
    fun createLedgerEnforcesTrimmedAndCaseInsensitiveUniquenessInTransaction() {
        val harness = RepoHarness()
        val repo = harness.repository

        val travelId = repo.createLedger("  Travel  ")
        assertTrue(travelId > 1L)
        assertEquals("Travel", harness.ledgers.single { it.id == travelId }.name)
        assertTrue(harness.transactionCount >= 2)

        assertThrows(IllegalArgumentException::class.java) {
            repo.createLedger("Travel")
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.createLedger("  travel ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.createLedger("TRAVEL")
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.createLedger(" 个人账本 ")
        }
        assertEquals(2, harness.ledgers.size)
    }

    @Test
    fun renameLedgerValidatesUniquenessAndAllowsSelfCaseOrSameName() {
        val harness = RepoHarness()
        val repo = harness.repository
        val workId = repo.createLedger("Work")
        repo.createLedger("Family")

        assertThrows(IllegalArgumentException::class.java) {
            repo.renameLedger(0L, "Valid")
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.renameLedger(999L, "Valid")
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.renameLedger(workId, "   ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.renameLedger(workId, "全部账本")
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.renameLedger(workId, " family ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.renameLedger(workId, "个人账本")
        }

        // 同名无变化与仅改大小写均允许
        repo.renameLedger(workId, "Work")
        repo.renameLedger(workId, "  work  ")
        assertEquals("work", harness.ledgers.single { it.id == workId }.name)

        // 默认账本允许重命名（仍保留 isDefault = 1）
        repo.renameLedger(1L, " 日常主账本 ")
        val defaultLedger = harness.ledgers.single { it.id == 1L }
        assertEquals("日常主账本", defaultLedger.name)
        assertEquals(1, defaultLedger.isDefault)
    }

    @Test
    fun deleteLedgerProtectsDefaultAndLastAndMigratesExpensesAndTransfersSafely() {
        val harness = RepoHarness()
        val repo = harness.repository
        val travelId = repo.createLedger("旅行")
        val targetId = repo.createLedger("家庭")
        val otherId = repo.createLedger("副业")

        // 默认账本禁止删除，自身迁移禁止
        assertThrows(IllegalArgumentException::class.java) {
            repo.deleteLedger(1L, targetId)
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.deleteLedger(travelId, travelId)
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.deleteLedger(travelId, 999L)
        }

        val now = Date(1712000000000L)
        // 普通支出/收入
        val exp = Expense("餐饮", 35.0, ExpenseRepository.TYPE_EXPENSE, now, "机票餐").apply {
            id = 10L
            ledgerId = travelId
        }
        val inc = Expense("退款", 12.0, ExpenseRepository.TYPE_INCOME, now, "退税").apply {
            id = 11L
            ledgerId = travelId
        }
        // 转出到第三方账本：travel -> other => 应迁移为 target -> other
        val outgoing = Expense("转账", 100.0, ExpenseRepository.TYPE_TRANSFER, now, "转副业").apply {
            id = 12L
            ledgerId = travelId
            toLedgerId = otherId
        }
        // 来自第三方账本的转入：other -> travel => 应迁移为 other -> target
        val incoming = Expense("转账", 200.0, ExpenseRepository.TYPE_TRANSFER, now, "副业转入").apply {
            id = 13L
            ledgerId = otherId
            toLedgerId = travelId
        }
        // travel <-> target 互转（含票据图片）：合并后必须清理，不能形成 target -> target 自转账
        val internalOut = Expense("转账", 300.0, ExpenseRepository.TYPE_TRANSFER, now, "转家庭").apply {
            id = 14L
            ledgerId = travelId
            toLedgerId = targetId
        }
        val internalIn = Expense("转账", 400.0, ExpenseRepository.TYPE_TRANSFER, now, "家庭转来").apply {
            id = 15L
            ledgerId = targetId
            toLedgerId = travelId
        }
        harness.expenses.addAll(listOf(exp, inc, outgoing, incoming, internalOut, internalIn))
        harness.images.add(ExpenseImage(14L, "file:///tmp/t14.jpg", 0, ""))
        harness.images.add(ExpenseImage(10L, "file:///tmp/t10.jpg", 0, ""))

        // 当活动账本是其他账本时，删除 travelId 不应改动活动账本
        repo.setActiveLedger(1L)
        harness.budgets[travelId] = 2000.0
        fun recycled(id: Long, from: Long, to: Long? = null) = DeletedTransaction(id,
            JSONObject().put("ledgerId", from).put("toLedgerId", to)
                .put("type", if (to == null) 0 else 2).put("note", "keep").toString(), "", "")
            .also { it.id = id }
        harness.bin.addAll(listOf(recycled(1, travelId), recycled(2, otherId, travelId),
            recycled(3, travelId, targetId), recycled(4, targetId, travelId)))
        harness.bin.add(DeletedTransaction(5, "invalid", "", "2000-01-01 00:00:00"))
        repo.deleteLedger(travelId, targetId)
        assertEquals(listOf(1L, 2L), harness.bin.map { it.id })
        assertEquals(targetId, JSONObject(harness.bin.first().snapshotJson).getLong("ledgerId"))
        assertEquals("keep", JSONObject(harness.bin.first().snapshotJson).getString("note"))
        assertEquals(targetId, JSONObject(harness.bin.last().snapshotJson).getLong("toLedgerId"))

        assertFalse(harness.ledgers.any { it.id == travelId })
        assertEquals(1L, repo.resolveActiveLedgerId())
        assertFalse(harness.budgets.containsKey(travelId))

        // 验证迁出后的账单与转账状态
        assertEquals(targetId, harness.expenses.single { it.id == 10L }.ledgerId)
        assertEquals(targetId, harness.expenses.single { it.id == 11L }.ledgerId)
        val migratedOut = harness.expenses.single { it.id == 12L }
        assertEquals(targetId, migratedOut.ledgerId)
        assertEquals(otherId, migratedOut.toLedgerId)
        val migratedIn = harness.expenses.single { it.id == 13L }
        assertEquals(otherId, migratedIn.ledgerId)
        assertEquals(targetId, migratedIn.toLedgerId)

        // 验证内部互转及关联图片已清理，且无孤儿引用或自转账
        assertFalse(harness.expenses.any { it.id == 14L || it.id == 15L })
        assertFalse(harness.images.any { it.expenseId == 14L })
        assertTrue(harness.images.any { it.expenseId == 10L })
        assertFalse(harness.expenses.any { it.ledgerId == travelId || it.toLedgerId == travelId })
        assertFalse(harness.expenses.any { it.type == ExpenseRepository.TYPE_TRANSFER && it.ledgerId == it.toLedgerId })

        // 当活动账本是被删除账本 otherId 时，删除后活动账本自动切换到 targetLedgerId (1L)
        repo.setActiveLedger(otherId)
        repo.deleteLedger(otherId, 1L)
        assertEquals(1L, repo.resolveActiveLedgerId())

        // 当活动账本是 ALL_LEDGERS_ID 时，删除其他账本不应覆盖 ALL_LEDGERS_ID
        repo.setActiveLedger(ExpenseRepository.ALL_LEDGERS_ID)
        repo.deleteLedger(targetId, 1L)
        assertEquals(ExpenseRepository.ALL_LEDGERS_ID, repo.resolveActiveLedgerId())

        // 删到只剩默认账本后禁止继续删除
        assertEquals(1, harness.ledgers.size)
        assertThrows(IllegalArgumentException::class.java) {
            repo.deleteLedger(1L, 1L)
        }
    }

    @Test
    fun deleteLedgerCleansDegenerateSelfTransferAndProtectsLastNonDefaultLedger() {
        val harness = RepoHarness(seedDefault = false)
        val lone = Ledger("仅存", 0, "2026-01-01 00:00:00", "2026-01-01 00:00:00").apply { id = 10L }
        harness.ledgers.add(lone)
        val temp = Ledger("临时", 0, "2026-01-01 00:00:00", "2026-01-01 00:00:00").apply { id = 11L }
        harness.ledgers.add(temp)
        val degenerate = Expense("转账", 50.0, ExpenseRepository.TYPE_TRANSFER, Date(1712000000000L), "异常自转").apply {
            id = 20L
            ledgerId = 11L
            toLedgerId = 11L
        }
        harness.expenses.add(degenerate)

        harness.repository.setActiveLedger(11L)
        harness.repository.deleteLedger(11L, 10L)
        assertEquals(1, harness.ledgers.size)
        assertEquals(10L, harness.currentActiveLedgerId)
        assertTrue(harness.expenses.isEmpty())

        // 只剩最后 1 个非默认账本时同样禁止删除
        assertThrows(IllegalArgumentException::class.java) {
            harness.repository.deleteLedger(10L, 10L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            harness.repository.deleteLedger(10L, 999L)
        }
    }

    private class RepoHarness(seedDefault: Boolean = true) {
        val ledgers = mutableListOf<Ledger>()
        val expenses = mutableListOf<Expense>()
        val images = mutableListOf<ExpenseImage>()
        val budgets = mutableMapOf<Long, Double>()
        var currentActiveLedgerId: Long = 1L
        var transactionCount: Int = 0
        private var nextLedgerId = 1L

        init {
            if (seedDefault) {
                val def = Ledger("个人账本", 1, "2026-01-01 00:00:00", "2026-01-01 00:00:00").apply {
                    id = nextLedgerId++
                }
                ledgers.add(def)
            }
        }

        private val ledgerDao = object : LedgerDao {
            override fun getOpenings() = emptyList<com.example.recordexpenses.model.AssetOpening>()
            override fun insertOpenings(rows: List<com.example.recordexpenses.model.AssetOpening>) = error("unused")
            override fun deleteOpeningsByLedgerId(ledgerId: Long) = Unit
            override fun insertLedger(ledger: Ledger): Long {
                val id = nextLedgerId++
                ledger.id = id
                ledgers.add(ledger)
                return id
            }

            override fun getAllLedgers(): List<Ledger> =
                ledgers.sortedWith(compareByDescending<Ledger> { it.isDefault }.thenBy { it.id })

            override fun getDefaultLedger(): Ledger? =
                ledgers.firstOrNull { it.isDefault == 1 }

            override fun countLedgers(): Int = ledgers.size

            override fun getLedgerById(id: Long): Ledger? =
                ledgers.firstOrNull { it.id == id }

            override fun findLedgerByNormalizedName(name: String): Ledger? {
                val norm = name.trim().lowercase(Locale.ROOT)
                return ledgers.firstOrNull { it.name.trim().lowercase(Locale.ROOT) == norm }
            }

            override fun countByNormalizedNameExcludeId(name: String, excludeId: Long): Int {
                val norm = name.trim().lowercase(Locale.ROOT)
                return ledgers.count {
                    it.id != excludeId && it.name.trim().lowercase(Locale.ROOT) == norm
                }
            }

            override fun renameLedger(id: Long, name: String, updatedAt: String) {
                val idx = ledgers.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    val old = ledgers[idx]
                    ledgers[idx] = Ledger(name, old.isDefault, old.createdAt, updatedAt).apply {
                        this.id = old.id
                    }
                }
            }

            override fun deleteSelfTransferImagesOnMerge(sourceId: Long, targetId: Long) {
                val selfTransferIds = expenses.filter {
                    it.type == ExpenseRepository.TYPE_TRANSFER && (
                        (it.ledgerId == sourceId && it.toLedgerId == targetId) ||
                            (it.ledgerId == targetId && it.toLedgerId == sourceId) ||
                            (it.ledgerId == sourceId && it.toLedgerId == sourceId)
                        )
                }.map { it.id }.toSet()
                images.removeAll { it.expenseId in selfTransferIds }
            }

            override fun deleteSelfTransfersOnMerge(sourceId: Long, targetId: Long) {
                expenses.removeAll {
                    it.type == ExpenseRepository.TYPE_TRANSFER && (
                        (it.ledgerId == sourceId && it.toLedgerId == targetId) ||
                            (it.ledgerId == targetId && it.toLedgerId == sourceId) ||
                            (it.ledgerId == sourceId && it.toLedgerId == sourceId)
                        )
                }
            }

            override fun migrateExpenseLedger(sourceId: Long, targetId: Long) {
                expenses.filter { it.ledgerId == sourceId }.forEach { it.ledgerId = targetId }
            }

            override fun migrateTransferTargetLedger(sourceId: Long, targetId: Long) {
                expenses.filter { it.toLedgerId == sourceId }.forEach { it.toLedgerId = targetId }
            }

            override fun deleteLedgerById(id: Long) {
                ledgers.removeAll { it.id == id }
            }
        }

        private inline fun <reified T> unusedDao(): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
                throw UnsupportedOperationException("Unexpected DAO call: ${method.name}")
            } as T

        val bin = mutableListOf<DeletedTransaction>()
        val repository = ExpenseRepository(
            TransactionRunner { action ->
                transactionCount++
                action.run()
            },
            unusedDao<CategoryDao>(),
            unusedDao<ExpenseDao>(),
            ledgerDao,
            object : DeletedTransactionDao {
                override fun listAll() = bin.toList()
                override fun getById(id: Long) = bin.single { it.id == id }
                override fun deleteById(id: Long) { bin.removeAll { it.id == id } }
                override fun updateSnapshot(id: Long, snapshot: String) { getById(id).snapshotJson = snapshot }
                override fun insertDeletedTransaction(transaction: DeletedTransaction): Long = error("unexpected")
                override fun deleteExpired(now: String) {
                    bin.removeAll { it.expireAt.isNotEmpty() && it.expireAt < now }
                }
            },
            unusedDao<ExpenseImageDao>(),
            object : LedgerPreferences {
                override fun getActiveLedgerId(): Long = currentActiveLedgerId

                override fun setActiveLedgerId(ledgerId: Long) {
                    currentActiveLedgerId = ledgerId
                }

                override fun getMonthlyBudget(ledgerId: Long) = budgets[ledgerId] ?: 0.0
                override fun setMonthlyBudget(ledgerId: Long, amount: Double) {
                    if (amount == 0.0) budgets.remove(ledgerId) else budgets[ledgerId] = amount
                }
            }, null
        )
    }
}
