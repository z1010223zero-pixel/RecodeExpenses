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

    @Test
    fun nonFiniteBudgetAndSpentAreSanitizedToZero() {
        val nanBudgetNanSpent = BudgetPolicy.evaluate(Double.NaN, Double.NaN, 10)
        assertEquals(BudgetPolicy.BudgetLevel.UNSET, nanBudgetNanSpent.level)
        assertEquals(0.0, nanBudgetNanSpent.budget, 0.0)
        assertEquals(0.0, nanBudgetNanSpent.spent, 0.0)

        val zeroBudgetInfSpent = BudgetPolicy.evaluate(0.0, Double.POSITIVE_INFINITY, 10)
        assertEquals(BudgetPolicy.BudgetLevel.UNSET, zeroBudgetInfSpent.level)
        assertEquals(0.0, zeroBudgetInfSpent.spent, 0.0)

        val validBudgetNanSpent = BudgetPolicy.evaluate(1000.0, Double.NaN, 10)
        assertEquals(BudgetPolicy.BudgetLevel.NORMAL, validBudgetNanSpent.level)
        assertEquals(0.0, validBudgetNanSpent.spent, 0.0)
        assertEquals(1000.0, validBudgetNanSpent.remaining, 0.0)
    }

    @Test
    fun exactCentsSubtractionAvoidsFloatingPointDriftAndBoundaryNoise() {
        // 100.0 - 99.9 在 IEEE 754 下会漂移为 0.09999999999999432，定点减法应严格等于 0.1
        val nearLimit = BudgetPolicy.evaluate(budget = 100.0, spent = 99.9, remainingDaysInMonth = 2)
        assertEquals(0.1, nearLimit.remaining, 0.0)
        assertEquals(BudgetPolicy.BudgetLevel.WARNING, nearLimit.level)

        // 100% 恰好用完：remaining 严格为 0.0（不出现 -0.0），等级为 WARNING 而非 OVER_BUDGET
        val exactLimit = BudgetPolicy.evaluate(budget = 19.99, spent = 19.99, remainingDaysInMonth = 5)
        assertEquals(0.0, exactLimit.remaining, 0.0)
        assertEquals(BudgetPolicy.BudgetLevel.WARNING, exactLimit.level)
        assertEquals(0.0, exactLimit.dailyAllowance, 0.0)

        // 80.0% 预警边界与 0 剩余天数边界
        val exactWarning = BudgetPolicy.evaluate(budget = 1000.0, spent = 800.0, remainingDaysInMonth = 0)
        assertEquals(BudgetPolicy.BudgetLevel.WARNING, exactWarning.level)
        assertEquals(0.0, exactWarning.dailyAllowance, 0.0)
    }

    @Test
    fun remainingDaysHandlesLeapYearMonthEndAndInvalidMonth() {
        val dec31 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 31, 23, 59, 0)
        }
        // 年末最后一天含今天仍剩 1 天
        assertEquals(1, BudgetPolicy.remainingDaysInMonth(2026, Calendar.DECEMBER, dec31))
        // 跨年历史月返回 0
        assertEquals(0, BudgetPolicy.remainingDaysInMonth(2025, Calendar.DECEMBER, dec31))
        // 闰年 2028 年 2 月为 29 天，平年 2027 年 2 月为 28 天
        assertEquals(28, BudgetPolicy.remainingDaysInMonth(2027, Calendar.FEBRUARY, dec31))
        assertEquals(29, BudgetPolicy.remainingDaysInMonth(2028, Calendar.FEBRUARY, dec31))
        // 越界月份返回 0，避免静默回绕
        assertEquals(0, BudgetPolicy.remainingDaysInMonth(2027, 12, dec31))
        assertEquals(0, BudgetPolicy.remainingDaysInMonth(2027, -1, dec31))
    }
}
