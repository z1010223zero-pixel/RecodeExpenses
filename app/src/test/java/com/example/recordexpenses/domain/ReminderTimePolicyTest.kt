package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class ReminderTimePolicyTest {

    private fun calendar(year: Int, month: Int, day: Int, hour: Int, minute: Int): Calendar =
        GregorianCalendar(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            clear()
            set(year, month, day, hour, minute, 0)
        }

    @Test
    fun parsesValidTimeOfDay() {
        assertEquals(8 to 30, ReminderTimePolicy.parseTimeOfDay("08:30"))
        assertEquals(0 to 0, ReminderTimePolicy.parseTimeOfDay("00:00"))
        assertEquals(23 to 59, ReminderTimePolicy.parseTimeOfDay("23:59"))
    }

    @Test
    fun fallsBackToDefaultOnInvalidInput() {
        assertEquals(20 to 0, ReminderTimePolicy.parseTimeOfDay(null))
        assertEquals(20 to 0, ReminderTimePolicy.parseTimeOfDay(""))
        assertEquals(20 to 0, ReminderTimePolicy.parseTimeOfDay("abc"))
        assertEquals(20 to 0, ReminderTimePolicy.parseTimeOfDay("24:00"))
        assertEquals(20 to 0, ReminderTimePolicy.parseTimeOfDay("12:60"))
        assertEquals(20 to 0, ReminderTimePolicy.parseTimeOfDay("xx:yy"))
    }

    @Test
    fun validatesTimeOfDay() {
        assertTrue(ReminderTimePolicy.isValidTimeOfDay("07:05"))
        assertFalse(ReminderTimePolicy.isValidTimeOfDay("24:00"))
        assertFalse(ReminderTimePolicy.isValidTimeOfDay("12:60"))
        assertFalse(ReminderTimePolicy.isValidTimeOfDay(null))
    }

    @Test
    fun delayIsPositiveWithinSameDay() {
        val now = calendar(2026, Calendar.OCTOBER, 28, 8, 0)
        val delay = ReminderTimePolicy.nextDelayMillis(now, "20:00")
        // 今天 20:00 距 08:00 恰 12 小时
        assertEquals(12 * 60 * 60 * 1000L, delay)
    }

    @Test
    fun rollsToTomorrowWhenTimePassed() {
        val now = calendar(2026, Calendar.OCTOBER, 28, 21, 0)
        val delay = ReminderTimePolicy.nextDelayMillis(now, "20:00")
        // 21:00 之后，下一次是明天 20:00，即 23 小时
        assertEquals(23 * 60 * 60 * 1000L, delay)
    }

    @Test
    fun exactSameMomentCountsAsTomorrow() {
        val now = calendar(2026, Calendar.OCTOBER, 28, 20, 0)
        val delay = ReminderTimePolicy.nextDelayMillis(now, "20:00")
        assertEquals(24 * 60 * 60 * 1000L, delay)
    }

    @Test
    fun crossesMonthBoundaryCorrectly() {
        val now = calendar(2026, Calendar.OCTOBER, 31, 21, 0)
        val delay = ReminderTimePolicy.nextDelayMillis(now, "20:00")
        // 10月31日 21:00 → 11月1日 20:00，仍是 23 小时
        assertEquals(23 * 60 * 60 * 1000L, delay)
    }

    @Test
    fun invalidTimeFallsBackToDefaultSchedule() {
        val now = calendar(2026, Calendar.OCTOBER, 28, 8, 0)
        val delay = ReminderTimePolicy.nextDelayMillis(now, "not-a-time")
        // 非法输入回退 20:00 → 今天 20:00，12 小时
        assertEquals(12 * 60 * 60 * 1000L, delay)
    }
}
