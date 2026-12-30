package com.example.recordexpenses.ui.details

import com.example.recordexpenses.model.Expense
import java.util.GregorianCalendar
import org.junit.Assert.*
import org.junit.Test

class LedgerMonthTest {
    @Test fun mondayStartAndSixWeekMonth() {
        assertEquals(0, LedgerMonth(2024, 0, emptyList()).offset)
        val august = LedgerMonth(2021, 7, emptyList())
        assertEquals(6, august.offset)
        assertEquals(31, august.length)
    }

    @Test fun leapDayDraftKeepsLocalTimeAndRejectsImpossibleDates() {
        val feb = LedgerMonth(2024, 1, emptyList())
        val now = GregorianCalendar(2026, 11, 31, 9, 5)
        assertEquals(GregorianCalendar(2024, 1, 29, 9, 5).timeInMillis, feb.timestamp(29, now))
        assertThrows(IllegalArgumentException::class.java) { feb.timestamp(30, now) }
        assertEquals(28, LedgerMonth(2025, 1, emptyList()).length)
    }

    @Test fun excludesStaleMonthsAndSeparatesTransfers() {
        fun row(year: Int, month: Int, type: Int) =
            Expense("test", 0.15, type, GregorianCalendar(year, month, 1).time, "")
        val grid = LedgerMonth(2026, 0, listOf(row(2025, 0, 0), row(2026, 1, 0),
            row(2026, 0, 0), row(2026, 0, 1), row(2026, 0, 2)))
        val rows = grid.records.getValue(1)
        assertEquals(3, rows.size)
        val totals = groupDetailsRows(rows).first() as DetailsRow.GroupHeader
        assertEquals(0.15, totals.incomeTotal, 0.0)
        assertEquals(0.15, totals.expenseTotal, 0.0)
    }
}
