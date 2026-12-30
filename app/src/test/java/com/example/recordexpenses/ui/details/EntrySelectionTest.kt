package com.example.recordexpenses.ui.details

import com.example.recordexpenses.model.Expense
import java.util.GregorianCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntrySelectionTest {
    private val today = GregorianCalendar(2026, 0, 1).time
    private val entries = listOf(
        Expense("A", 0.10, 0, today, ""),
        Expense("B", 0.20, 0, today, ""),
        Expense("C", 1.00, 1, today, ""),
        Expense("D", 2.00, 1, GregorianCalendar(2025, 0, 1).time, ""),
        Expense("E", 8.00, 2, today, "")
    )

    @Test fun sameDayAcrossYearsStaysSeparateAndTransfersAreNeutral() {
        val all = selectEntries(entries, EntryFilter.ALL)
        assertEquals(5, all.count)
        assertEquals(2, all.rows.filterIsInstance<DetailsRow.GroupHeader>().size)
        assertEquals(2.70, all.net, 0.0)
    }

    @Test fun filtersRecomputeDayTotalsAndOmitEmptyDays() {
        val spending = selectEntries(entries, EntryFilter.EXPENSE)
        val day = spending.rows.filterIsInstance<DetailsRow.GroupHeader>().single()
        assertEquals(0.30, day.expenseTotal, 0.0)
        assertEquals(0.0, day.incomeTotal, 0.0)
        assertEquals(-0.30, spending.net, 0.0)
        assertEquals(2, spending.count)
        assertEquals(3.0, selectEntries(entries, EntryFilter.INCOME).net, 0.0)
        assertTrue(selectEntries(entries.take(2), EntryFilter.INCOME).rows.isEmpty())
    }
}
