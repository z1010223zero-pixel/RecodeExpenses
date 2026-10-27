package com.example.recordexpenses.domain

import java.util.Calendar

/**
 * 每日提醒的时间计算，纯 JVM 逻辑便于单元测试。
 * 时间格式 "HH:mm"，非法输入回退默认 20:00。
 */
object ReminderTimePolicy {

    const val DEFAULT_TIME_OF_DAY = "20:00"

    @JvmStatic
    fun parseTimeOfDay(timeOfDay: String?): Pair<Int, Int> {
        // 任一部分非法即整体回退默认时刻，避免"12:60"被修成 12:00 的半吊子值。
        if (!isValidTimeOfDay(timeOfDay)) {
            return 20 to 0
        }
        val parts = timeOfDay!!.split(":")
        return parts[0].toInt() to parts[1].toInt()
    }

    @JvmStatic
    fun isValidTimeOfDay(timeOfDay: String?): Boolean {
        val parts = (timeOfDay ?: "").split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: -1
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: -1
        return hour in 0..23 && minute in 0..59
    }

    /** 距下一次 timeOfDay 触发的毫秒数；今日该时刻已过（含恰好等于当前时刻）则算明天。 */
    @JvmStatic
    fun nextDelayMillis(now: Calendar, timeOfDay: String): Long {
        val (hour, minute) = parseTimeOfDay(timeOfDay)
        val next = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!next.after(now)) {
            next.add(Calendar.DAY_OF_YEAR, 1)
        }
        return next.timeInMillis - now.timeInMillis
    }
}
