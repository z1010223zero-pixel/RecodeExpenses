package com.example.recordexpenses

import com.example.recordexpenses.model.Expense
import java.util.GregorianCalendar
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class StatsRepositoryTest {
    private fun row(day: Int, cents: Long, kind: Int = 0) = Expense().apply {
        date = GregorianCalendar(2024, 11, day).time
        type = kind
        amountCents = cents
    }

    @Test fun exactAggregationAndTransferExclusion() {
        val rows = List(1000) { row(31, 1) }
        assertEquals(1000L, StatsRepository.totalCents(rows))
        val years = StatsRepository.yearRows(rows + row(31, 9, 1) + row(32, 45) + row(31, 800, 2))
        assertEquals(listOf("2025年", "2024年"), years.map { it.label })
        assertEquals(10.0, years.last().expense, 0.0)
        assertEquals(0.09, years.last().income, 0.0)
        assertEquals(10.0, StatsRepository.topDays(rows).single().amount, 0.0)
    }

    @Test fun weeklyBucketsCrossYearInNonLatinLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val range = ExpenseRepository.DateRange(row(29, 0).date, row(35, 0).date)
            val points = StatsRepository.trendPoints(listOf(row(31, 10), row(31, 20), row(32, 1)),
                ExpenseRepository.PERIOD_WEEK, range)
            assertEquals(listOf(0.0, 0.0, 0.3, 0.01, 0.0, 0.0, 0.0), points.map { it.amount })
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun overflowNeverWrapsIntoNegativeSpending() {
        assertThrows(ArithmeticException::class.java) {
            StatsRepository.totalCents(listOf(row(1, Long.MAX_VALUE), row(1, 1)))
        }
    }
}
