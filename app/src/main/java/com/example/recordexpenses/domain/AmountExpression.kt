package com.example.recordexpenses.domain

import java.math.BigDecimal

internal object AmountExpression {
    private val term = Regex("""([+-]?)([0-9]{1,12}(?:\.[0-9]{0,2})?)""")

    fun hasOperator(input: String) = input.any { it == '+' || it == '-' }

    fun prefill(value: Double): String = if (value.isFinite() && value > 0) {
        BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    } else "0"

    fun result(input: String): BigDecimal? {
        var total = BigDecimal.ZERO
        var offset = 0
        for (match in term.findAll(input)) {
            if (match.range.first != offset || (offset == 0) != match.groupValues[1].isEmpty()) return null
            total += match.value.toBigDecimal()
            offset = match.range.last + 1
        }
        return total.takeIf { offset > 0 && offset == input.length && it.abs() < LIMIT }
    }

    private val LIMIT = BigDecimal("1000000000000")
}
