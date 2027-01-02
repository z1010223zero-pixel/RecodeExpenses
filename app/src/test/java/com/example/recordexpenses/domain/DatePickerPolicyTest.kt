package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar

class DatePickerPolicyTest {
    @Test fun computesFutureAndClampedMonths() {
        assertTrue(DatePickerPolicy.isFutureMonth(2027, 0, 2026, 11))
        assertTrue(DatePickerPolicy.isFutureMonth(2026, 11, 2026, 10))
        assertFalse(DatePickerPolicy.isFutureMonth(2026, 11, 2026, 11))
        assertFalse(DatePickerPolicy.isFutureMonth(2025, 11, 2026, 0))
        assertEquals(2026 to 11, DatePickerPolicy.clampMonth(2027, 3, 2026, 11))
        assertEquals(2025 to 5, DatePickerPolicy.clampMonth(2025, 5, 2026, 11))
    }

    @Test fun buildsMondayStartGridWithLeapYears() {
        val leapFeb = DatePickerPolicy.buildMonthGrid(2024, Calendar.FEBRUARY)
        assertEquals(29, leapFeb.daysInMonth)
        assertEquals(3, leapFeb.leadingBlanks) // 2024-02-01 is Thursday

        val commonFeb = DatePickerPolicy.buildMonthGrid(2026, Calendar.FEBRUARY)
        assertEquals(28, commonFeb.daysInMonth)
        assertEquals(6, commonFeb.leadingBlanks) // 2026-02-01 is Sunday
    }

    @Test fun appliesQuickDateOffsetWhilePreservingHourAndMinute() {
        val current = GregorianCalendar(2026, Calendar.JANUARY, 10, 14, 35, 22).timeInMillis
        val now = GregorianCalendar(2026, Calendar.DECEMBER, 31, 9, 5, 11).timeInMillis
        val yesterday = DatePickerPolicy.applyQuickDateOffset(current, -1, now)
        val cal = Calendar.getInstance().apply { timeInMillis = yesterday }
        assertEquals(2026, cal[Calendar.YEAR])
        assertEquals(Calendar.DECEMBER, cal[Calendar.MONTH])
        assertEquals(30, cal[Calendar.DAY_OF_MONTH])
        assertEquals(14, cal[Calendar.HOUR_OF_DAY])
        assertEquals(35, cal[Calendar.MINUTE])
        assertEquals(0, cal[Calendar.SECOND])
    }

    @Test fun wrapsHourAndMinuteAndOrdersYearsDescending() {
        assertEquals(23, DatePickerPolicy.adjustHour(0, -1))
        assertEquals(0, DatePickerPolicy.adjustHour(23, 1))
        assertEquals(59, DatePickerPolicy.adjustMinute(0, -1))
        assertEquals(4, DatePickerPolicy.adjustMinute(59, 5))
        assertEquals(listOf(2027, 2026, 2025), DatePickerPolicy.yearsDescending(2025, 2027))
    }
}
