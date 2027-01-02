package com.example.recordexpenses.domain

import java.util.Calendar
import java.util.GregorianCalendar

/** 纯领域策略：月份/年份/日期时间选择器的日历计算与边界约束。 */
object DatePickerPolicy {
    data class CalendarGrid(
        val year: Int,
        val month: Int,
        val leadingBlanks: Int,
        val daysInMonth: Int
    )

    fun isFutureMonth(year: Int, month: Int, nowYear: Int, nowMonth: Int): Boolean =
        year > nowYear || (year == nowYear && month > nowMonth)

    fun clampMonth(year: Int, month: Int, nowYear: Int, nowMonth: Int): Pair<Int, Int> {
        val normalized = month.coerceIn(0, 11)
        return if (isFutureMonth(year, normalized, nowYear, nowMonth)) nowYear to nowMonth
        else year to normalized
    }

    fun buildMonthGrid(year: Int, month: Int): CalendarGrid {
        val normalizedMonth = month.coerceIn(0, 11)
        val cal = GregorianCalendar(year, normalizedMonth, 1)
        val leadingBlanks = (cal[Calendar.DAY_OF_WEEK] + 5) % 7 // 周一为第 0 列
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return CalendarGrid(year, normalizedMonth, leadingBlanks, daysInMonth)
    }

    fun applyQuickDateOffset(currentMillis: Long, daysOffset: Int, nowMillis: Long): Long {
        val current = Calendar.getInstance().apply { timeInMillis = currentMillis }
        val target = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_MONTH, daysOffset)
            set(Calendar.HOUR_OF_DAY, current[Calendar.HOUR_OF_DAY])
            set(Calendar.MINUTE, current[Calendar.MINUTE])
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return target.timeInMillis
    }

    fun adjustHour(hour: Int, delta: Int): Int = ((hour + delta) % 24 + 24) % 24

    fun adjustMinute(minute: Int, delta: Int): Int = ((minute + delta) % 60 + 60) % 60

    fun yearsDescending(minYear: Int, maxYear: Int): List<Int> {
        if (maxYear < minYear) return listOf(maxYear)
        return (maxYear downTo minYear).toList()
    }
}
