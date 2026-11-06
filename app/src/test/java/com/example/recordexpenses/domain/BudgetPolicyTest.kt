package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class BudgetPolicyTest {

    @Test
    fun unsetWhenBudgetIsZeroOrNegative() {
        val zeroStatus = BudgetPolicy.evaluate(0.0, 500.0, 10)
        assertEquals(BudgetPolicy.BudgetLevel.UNSET, zeroStatus.level)
        assertEquals(0f, zeroStatus.usedRatio, 0.001f)

        val negativeStatus = BudgetPolicy.evaluate(-100.0, 500.0, 10)
        assertEquals(BudgetPolicy.BudgetLevel.UNSET, negativeStatus.level)
    }

    @Test
    fun normalLevelBelowEightyPercent() {
        val status = BudgetPolicy.evaluate(budget = 3000.0, spent = 1500.0, remainingDaysInMonth = 15)
        assertEquals(BudgetPolicy.BudgetLevel.NORMAL, status.level)
        assertEquals(1500.0, status.remaining, 0.001)
        assertEquals(50.0, status.usedPercent, 0.001)
        assertEquals(0.5f, status.usedRatio, 0.001f)
        assertEquals(100.0, status.dailyAllowance, 0.001)
    }

    @Test
    fun warningLevelBetweenEightyAndOneHundredPercent() {
        val status = BudgetPolicy.evaluate(budget = 2000.0, spent = 1700.0, remainingDaysInMonth = 6)
        assertEquals(BudgetPolicy.BudgetLevel.WARNING, status.level)
        assertEquals(300.0, status.remaining, 0.001)
        assertEquals(85.0, status.usedPercent, 0.001)
        assertEquals(50.0, status.dailyAllowance, 0.001)
    }

    @Test
    fun overBudgetWhenSpentExceedsBudget() {
        val status = BudgetPolicy.evaluate(budget = 2000.0, spent = 2350.0, remainingDaysInMonth = 5)
        assertEquals(BudgetPolicy.BudgetLevel.OVER_BUDGET, status.level)
        assertEquals(-350.0, status.remaining, 0.001)
        assertEquals(1f, status.usedRatio, 0.001f)
        assertEquals(0.0, status.dailyAllowance, 0.001)
    }

    @Test
    fun remainingDaysCalculationForPastCurrentAndFutureMonths() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 21, 10, 0, 0)
        }
        // 2026年11月共30天，21日当天含今天还剩 10 天
        assertEquals(10, BudgetPolicy.remainingDaysInMonth(2026, Calendar.NOVEMBER, now))
        // 历史月份返回 0
        assertEquals(0, BudgetPolicy.remainingDaysInMonth(2026, Calendar.OCTOBER, now))
        // 未来月份返回整月天数（12月=31天）
        assertEquals(31, BudgetPolicy.remainingDaysInMonth(2026, Calendar.DECEMBER, now))
    }
}
