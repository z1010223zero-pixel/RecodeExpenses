package com.example.recordexpenses.domain

import java.util.Calendar

/**
 * 月度预算策略（纯函数，JVM 可直接单测）：
 * 计算当前账本或汇总视图下的预算使用率、剩余额度、日均可花金额与预警等级。
 */
object BudgetPolicy {

    enum class BudgetLevel {
        UNSET,
        NORMAL,
        WARNING,
        OVER_BUDGET
    }

    data class BudgetStatus(
        val budget: Double,
        val spent: Double,
        val remaining: Double,
        val usedRatio: Float,
        val usedPercent: Double,
        val dailyAllowance: Double,
        val level: BudgetLevel
    )

    private const val WARNING_THRESHOLD_PERCENT = 80.0

    @JvmStatic
    fun evaluate(budget: Double, spent: Double, remainingDaysInMonth: Int): BudgetStatus {
        val safeSpent = if (spent.isFinite() && spent > 0.0) MoneyMath.roundToCents(spent) else 0.0
        val safeBudget = if (budget.isFinite() && budget > 0.0) MoneyMath.roundToCents(budget) else 0.0
        if (safeBudget <= 0.0) {
            return BudgetStatus(
                budget = 0.0,
                spent = safeSpent,
                remaining = 0.0,
                usedRatio = 0f,
                usedPercent = 0.0,
                dailyAllowance = 0.0,
                level = BudgetLevel.UNSET
            )
        }
        val remaining = MoneyMath.subtractExact(safeBudget, safeSpent)
        val usedPercent = (safeSpent / safeBudget) * 100.0
        val usedRatio = (safeSpent / safeBudget).toFloat().coerceIn(0f, 1f)
        val dailyAllowance = if (remaining > 0.0 && remainingDaysInMonth > 0) {
            remaining / remainingDaysInMonth
        } else {
            0.0
        }
        val level = when {
            remaining < 0.0 -> BudgetLevel.OVER_BUDGET
            usedPercent >= WARNING_THRESHOLD_PERCENT -> BudgetLevel.WARNING
            else -> BudgetLevel.NORMAL
        }
        return BudgetStatus(
            budget = safeBudget,
            spent = safeSpent,
            remaining = remaining,
            usedRatio = usedRatio,
            usedPercent = usedPercent,
            dailyAllowance = dailyAllowance,
            level = level
        )
    }

    /**
     * 计算所选月份剩余可消费天数（含今天）：
     * - 当前月：月末日 - 今日 + 1（至少 1 天）
     * - 历史月：0（已结束月份不再显示日均可花）
     * - 未来月：该月总天数
     */
    @JvmStatic
    @JvmOverloads
    fun remainingDaysInMonth(
        year: Int,
        monthZeroBased: Int,
        today: Calendar = Calendar.getInstance()
    ): Int {
        if (monthZeroBased !in Calendar.JANUARY..Calendar.DECEMBER) {
            return 0
        }
        val currentYear = today.get(Calendar.YEAR)
        val currentMonth = today.get(Calendar.MONTH)
        if (year < currentYear || (year == currentYear && monthZeroBased < currentMonth)) {
            return 0
        }
        if (year == currentYear && monthZeroBased == currentMonth) {
            val maxDay = today.getActualMaximum(Calendar.DAY_OF_MONTH)
            val currentDay = today.get(Calendar.DAY_OF_MONTH)
            return (maxDay - currentDay + 1).coerceAtLeast(1)
        }
        val target = (today.clone() as Calendar).apply {
            clear()
            set(year, monthZeroBased, 1)
        }
        return target.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
}
