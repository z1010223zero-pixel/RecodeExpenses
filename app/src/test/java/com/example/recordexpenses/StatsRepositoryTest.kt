package com.example.recordexpenses

import com.example.recordexpenses.model.Expense
import java.util.GregorianCalendar
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class StatsRepositoryTest {
    @Test fun rankingBreakdownMatchesVisibleRecordsInNewestFirstOrder() {
        val meal = row(3, 10).apply { category = "餐饮" }
        val older = row(1, 20).apply { category = "餐饮" }
        val records = listOf(meal, row(2, 8).apply { category = " " }, older, row(1, 2))
        val items = StatsRepository.rankings(records, StatsRepository.totalCents(records), emptyList())
        assertEquals(listOf("餐饮", "未分类"), items.map { it.category })
        assertEquals(listOf(meal, older), items.first().records)
        assertEquals(0.30, items.first().amount, 0.0)
        assertEquals(75.0, items.first().percentage, 0.0)
        assertEquals(100.0, items.sumOf { it.percentage }, 0.0)
        assertEquals(4, items.sumOf { it.records.size })
    }

    @Test fun emptyAndZeroRankingsNeverYieldInvalidShares() {
        assertTrue(StatsRepository.rankings(emptyList(), 0L, emptyList()).isEmpty())
        val item = StatsRepository.rankings(listOf(row(1, 0)), 0L, emptyList()).single()
        assertEquals(0.0, item.percentage, 0.0)
    }

    @Test fun annualBillIncludesAllListedYearsWithoutTransfers() {
        val years = StatsRepository.yearRows(listOf(row(31, 10), row(32, 20), row(32, 45, 1), row(31, 99, 2)))
        assertEquals(listOf(2025, 2024), years.map { it.year })
        assertTrue(years.all { it.month == -1 })
        val total = StatsRepository.billSummary(years)
        assertEquals(0.30, total.expense, 0.0)
        assertEquals(0.15, total.balance, 0.0)
    }

    @Test fun monthlyRowsKeepZeroBasedNavigationAndVisibleRange() {
        val jan = ExpenseRepository.BillRow(2025, 0, 0.10, 0.35)
        val dec = ExpenseRepository.BillRow(2025, 11, 0.20, 0.0)
        assertEquals("1月", jan.label)
        assertEquals("12月", dec.label)
        assertEquals(-0.05, StatsRepository.billSummary(listOf(dec, jan)).balance, 0.0)
        assertEquals(0.0, StatsRepository.billSummary(emptyList()).balance, 0.0)
    }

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
            assertEquals(listOf(0, 0, 2, 1, 0, 0, 0), points.map { it.count })
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun rankingSortOrdersByTimeAndAmountWithDeterministicTieBreakers() {
        val smallNew = row(5, 100).apply { id = 10L }
        val bigOld = row(1, 900).apply { id = 1L }
        val bigNewA = row(3, 900).apply { id = 2L }
        val bigNewB = row(3, 900).apply { id = 5L }
        val records = listOf(smallNew, bigOld, bigNewA, bigNewB)

        assertEquals(
            listOf(10L, 5L, 2L, 1L),
            StatsRepository.sortRecords(records, StatsRepository.RankingSort.TIME).map { it.id }
        )
        assertEquals(
            listOf(5L, 2L, 1L, 10L),
            StatsRepository.sortRecords(records, StatsRepository.RankingSort.AMOUNT).map { it.id }
        )
    }

    @Test fun overflowNeverWrapsIntoNegativeSpending() {
        assertThrows(ArithmeticException::class.java) {
            StatsRepository.totalCents(listOf(row(1, Long.MAX_VALUE), row(1, 1)))
        }
    }

    @Test fun comparisonHelpersHandleLocalesFractionsAndDeltas() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val yearRange = ExpenseRepository.DateRange(
                GregorianCalendar(2026, 0, 1).time,
                GregorianCalendar(2026, 11, 31).time
            )
            assertEquals("2026", StatsRepository.comparisonPeriodLabel(ExpenseRepository.PERIOD_YEAR, yearRange))
            val monthRange = ExpenseRepository.DateRange(
                GregorianCalendar(2026, 11, 1).time,
                GregorianCalendar(2026, 11, 31).time
            )
            assertEquals("12月", StatsRepository.comparisonPeriodLabel(ExpenseRepository.PERIOD_MONTH, monthRange))
            val weekRange = ExpenseRepository.DateRange(
                GregorianCalendar(2026, 11, 25).time,
                GregorianCalendar(2026, 11, 31).time
            )
            assertEquals("12.31", StatsRepository.comparisonPeriodLabel(ExpenseRepository.PERIOD_WEEK, weekRange))

            assertEquals(0f, StatsRepository.comparisonBarFraction(0.0, 100.0), 0.0001f)
            assertEquals(0f, StatsRepository.comparisonBarFraction(50.0, 0.0), 0.0001f)
            assertEquals(0.08f, StatsRepository.comparisonBarFraction(1.0, 1000.0), 0.0001f)
            assertEquals(1.0f, StatsRepository.comparisonBarFraction(100.0, 100.0), 0.0001f)

            assertNull(StatsRepository.comparisonDeltaPercent(50.0, 0.0))
            assertEquals(25.0, StatsRepository.comparisonDeltaPercent(125.0, 100.0)!!, 0.0001)
            assertEquals(-20.0, StatsRepository.comparisonDeltaPercent(80.0, 100.0)!!, 0.0001)

            assertEquals("", StatsRepository.formatCompactBarAmount(0.0))
            assertEquals("3.5", StatsRepository.formatCompactBarAmount(3.5))
            assertEquals("235", StatsRepository.formatCompactBarAmount(235.4))
            assertEquals("1.2k", StatsRepository.formatCompactBarAmount(1200.0))
            assertEquals("2.3万", StatsRepository.formatCompactBarAmount(23000.0))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
