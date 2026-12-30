package com.example.recordexpenses.ui.details

import com.example.recordexpenses.model.Expense
import java.util.GregorianCalendar
import org.junit.Assert.*
import org.junit.Test

class SpendingReportTest {
    private fun entry(day: Int, name: String, value: Double, type: Int = 0) =
        Expense(name, value, type, GregorianCalendar(2026, 0, day).time, "")

    @Test fun exactTotalsAndEarliestPeakExcludeIncomeTransfersAndAdjacentMonths() {
        val report = SpendingReport(LedgerMonth(2026, 0, listOf(
            entry(31, "B", 0.3), entry(2, "A", 0.1), entry(2, "A", 0.2),
            entry(2, "salary", 50.0, 1), entry(2, "transfer", 100.0, 2), entry(32, "next", 9.0)
        )))
        assertEquals(60L, report.total)
        assertEquals(3, report.count)
        assertEquals(1, report.peak)
        assertEquals(listOf("A", "B"), report.top.map { it.key })
    }

    @Test fun topFiveNeverTruncatesTotal() {
        val report = SpendingReport(LedgerMonth(2026, 0, (1..6).map { entry(it, "c$it", it.toDouble()) }))
        assertEquals(5, report.top.size)
        assertEquals(2100L, report.total)
        assertEquals(0L, SpendingReport(LedgerMonth(2026, 0, emptyList())).total)
    }
}
