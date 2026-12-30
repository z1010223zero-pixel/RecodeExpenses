package com.example.recordexpenses

import com.example.recordexpenses.dao.AccountBalanceSummary
import org.junit.Assert.*
import org.junit.Test

class AssetOverviewTest {
    @Test fun historyUsesReceivingFallbackAndNeverCountsOtherLedgerPayments() {
        val book = AssetOverview(1, "test", Opening("cash", mapOf("cash" to 0L)), emptyMap())
        val row = com.example.recordexpenses.model.Expense().apply {
            ledgerId = 2L
            accountName = "bank"
            amountCents = 275L
            type = 2
            toLedgerId = 1L
        }
        assertEquals(275L, book.changeFor(row, "cash"))
        assertEquals(0L, book.changeFor(row, "bank"))
        row.ledgerId = 1L
        row.toLedgerId = 2L
        assertEquals(-275L, book.changeFor(row, "bank"))
        row.type = 1
        row.accountName = ""
        assertEquals(275L, book.changeFor(row, "cash"))
        row.type = 0
        assertEquals(-275L, book.changeFor(row, "cash"))
    }

    private fun change(name: String?, value: Long) = AccountBalanceSummary().apply {
        accountName = name
        deltaCents = value
    }

    @Test fun movementIsNotAnOpeningAndEditsDoNotAddTransactions() {
        val before = AssetOverview.from(1, "生活", null, listOf(change("微信", -1750)), 0)
        assertNull(before.opening)
        assertEquals(-1750L, before.total)
        val after = before.withInitial("微信", 10000)
        assertEquals(8250L, after.total)
        assertEquals(8250L, after.accounts["微信"])
        assertEquals(before.movement, after.movement)
        assertEquals("未指定", after.fallback)
        assertEquals(after, after.withInitial("微信", 10000))
        assertEquals(-3750L, after.withInitial("微信", -2000).total)
    }

    @Test fun importedFallbackReceivesTransfersAndUnnamedEntriesExactlyOnce() {
        val initial = Opening("现金流", mapOf("现金流" to 23362220L, "负余额" to -100L))
        val summary = AssetOverview.from(5, "导入", initial,
            listOf(change(null, -20), change("现金流", 20)), 100)
        assertEquals(23362220L, summary.total)
        assertEquals(100L, summary.delta)
        val updated = summary.withInitial("微信", 30)
        assertEquals("现金流", updated.fallback)
        assertEquals(23362250L, updated.total)
        assertEquals(-100L, updated.accounts["负余额"])
        assertEquals(initial.cents, updated.opening!!.cents - "微信")
    }

    @Test fun exactSignedCentsOnly() {
        assertEquals(-1L, AssetOverview.parseCents("-0.01"))
        assertEquals(23362220L, AssetOverview.parseCents("233622.2"))
        listOf("", "--1", "1.001", "3e5", "92233720368547758.08").forEach {
            assertNull(AssetOverview.parseCents(it))
        }
    }

    @Test fun invalidPreviewCannotWrap() {
        val book = AssetOverview.from(1, "生活", null, listOf(change("微信", 1)), 0)
        assertThrows(ArithmeticException::class.java) { book.withInitial("微信", Long.MAX_VALUE) }
        assertThrows(ArithmeticException::class.java) { book.withInitial("现金", Long.MAX_VALUE) }
    }

    @Test fun calibrateTargetBalanceDerivesOpeningWithoutMutatingMovement() {
        val before = AssetOverview.from(1, "生活", null, listOf(change("微信", -3505)), 0)
        val required = before.requiredOpeningForTarget("微信", 100000L)
        assertEquals(103505L, required)
        val calibrated = before.withTargetBalance("微信", 100000L)
        assertEquals(103505L, calibrated.opening!!.cents["微信"])
        assertEquals(100000L, calibrated.accounts["微信"])
        assertEquals(100000L, calibrated.total)
        assertEquals(before.movement, calibrated.movement)

        val negativeTarget = calibrated.withTargetBalance("微信", -5000L)
        assertEquals(-1495L, negativeTarget.opening!!.cents["微信"])
        assertEquals(-5000L, negativeTarget.accounts["微信"])
        assertEquals(before.movement, negativeTarget.movement)

        val zeroMovement = before.withTargetBalance("现金", 2500L)
        assertEquals(2500L, zeroMovement.opening!!.cents["现金"])
        assertEquals(2500L, zeroMovement.accounts["现金"])
    }

    @Test fun calibrateTargetBalanceRejectsOverflow() {
        val book = AssetOverview.from(1, "生活", null, listOf(change("微信", -10)), 0)
        assertThrows(ArithmeticException::class.java) { book.withTargetBalance("微信", Long.MAX_VALUE) }
        assertThrows(ArithmeticException::class.java) {
            AssetOverview.from(1, "生活", null, listOf(change("微信", 10)), 0)
                .withTargetBalance("微信", Long.MIN_VALUE)
        }
    }
}
