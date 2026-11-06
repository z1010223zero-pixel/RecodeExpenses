package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyMathTest {

    @Test
    fun toCents_and_fromCents_roundTripWithoutDrift() {
        assertEquals(1999L, MoneyMath.toCents(19.99))
        assertEquals(19.99, MoneyMath.fromCents(1999L), 0.0)
        assertEquals(0L, MoneyMath.toCents(Double.NaN))
        assertEquals(0L, MoneyMath.toCents(Double.POSITIVE_INFINITY))
    }

    @Test
    fun sumExact_eliminatesFloatingPointAccumulationError() {
        // 经典 IEEE 754 误差：0.1 + 0.2 + 0.3 + 19.99
        val values = listOf(0.1, 0.2, 0.3, 19.99, 100.05)
        assertEquals(120.64, MoneyMath.sumExact(values), 0.0)
    }

    @Test
    fun subtractExact_avoidsNegativeZero() {
        assertEquals(0.0, MoneyMath.subtractExact(10.001, 10.004), 0.0)
        assertEquals(25.50, MoneyMath.subtractExact(100.00, 74.50), 0.0)
    }
}
