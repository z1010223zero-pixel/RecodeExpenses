package com.example.recordexpenses.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 金额「分（Cents）」级定点化运算工具（阶段七数据精度治理）：
 * 消除 double 浮点数累加时的二进制尾数误差（如 19.9 + 0.1 = 19.999999999999996 或 0.1 + 0.2 = 0.30000000000000004）。
 */
object MoneyMath {

    /** 将元（Double）四舍五入转换为分（Long）。非有限数返回 0L。 */
    @JvmStatic
    fun toCents(yuan: Double): Long {
        if (!yuan.isFinite()) {
            return 0L
        }
        return BigDecimal.valueOf(yuan).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /** 将分（Long）还原为两位小数的元（Double）。 */
    @JvmStatic
    fun fromCents(cents: Long): Double {
        return cents / 100.0
    }

    /** 将任意元（Double）规整为精确到分的 Double。 */
    @JvmStatic
    fun roundToCents(yuan: Double): Double {
        return fromCents(toCents(yuan))
    }

    /** 对一组金额按「分（Long）」定点累加后再转回元，彻底避免多笔浮点数累加漂移。 */
    @JvmStatic
    fun sumExact(amounts: Iterable<Double>): Double {
        var totalCents = 0L
        for (amount in amounts) {
            totalCents = Math.addExact(totalCents, toCents(amount))
        }
        return fromCents(totalCents)
    }

    /** 定点减法（a - b），当绝对值小于半分（0.005 元）时严格归零，防止出现 -0.00。 */
    @JvmStatic
    fun subtractExact(a: Double, b: Double): Double {
        val diffCents = Math.subtractExact(toCents(a), toCents(b))
        return if (diffCents == 0L) 0.0 else fromCents(diffCents)
    }
}
