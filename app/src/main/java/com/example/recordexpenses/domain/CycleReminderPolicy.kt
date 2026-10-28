package com.example.recordexpenses.domain

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * 周期提醒的编码与到期判定，纯 JVM 逻辑。
 *
 * payloads 存储格式（竖线分隔，避开 JSON 依赖以便 JVM 单测）：
 *   "dayOfMonth|15|房租|每月交房租"
 *   "intervalDays|10|会员|每 10 天提醒|2026-10-28"（末段为锚点日期，intervalDays 必填）
 */
object CycleReminderPolicy {

    enum class Kind { DAY_OF_MONTH, INTERVAL_DAYS }

    const val KIND_DAY_OF_MONTH = "dayOfMonth"
    const val KIND_INTERVAL_DAYS = "intervalDays"

    data class CycleSpec(
        val kind: Kind,
        val value: Int,
        val name: String,
        val note: String,
        val anchorDate: String?
    )

    @JvmStatic
    fun encode(kind: Kind, value: Int, name: String, note: String, anchorDate: String?): String =
        buildList {
            add(if (kind == Kind.DAY_OF_MONTH) KIND_DAY_OF_MONTH else KIND_INTERVAL_DAYS)
            add(value.toString())
            // 竖线是字段分隔符，内容里带竖线会让 decode 错位，写入前统一替换
            add(name.replace("|", "/"))
            add(note.replace("|", "/"))
            if (kind == Kind.INTERVAL_DAYS) add(anchorDate ?: "")
        }.joinToString("|")

    @JvmStatic
    fun decode(payload: String?): CycleSpec? {
        if (payload.isNullOrBlank()) {
            return null
        }
        val parts = payload.split("|")
        if (parts.size < 4) {
            return null
        }
        val kind = when (parts[0]) {
            KIND_DAY_OF_MONTH -> Kind.DAY_OF_MONTH
            KIND_INTERVAL_DAYS -> Kind.INTERVAL_DAYS
            else -> return null
        }
        val value = parts[1].toIntOrNull() ?: return null
        if (kind == Kind.DAY_OF_MONTH && value !in 1..28) {
            return null
        }
        if (kind == Kind.INTERVAL_DAYS && value !in 1..365) {
            return null
        }
        // intervalDays 必须带锚点日期，否则无从计算周期起点。
        val anchorDate = if (kind == Kind.INTERVAL_DAYS) {
            parts.getOrNull(4)?.takeIf { it.isNotEmpty() } ?: return null
        } else {
            null
        }
        return CycleSpec(kind, value, parts[2], parts[3], anchorDate)
    }

    /**
     * 今天是否应触发该周期提醒。
     *
     * [lastFiredDateText] 为该提醒上次实际发通知的日期（yyyy-MM-dd），由 Worker 持久化；
     * 传入后按「上次触发之后是否存在到期日」判定，扫描日错过（关机/Doze 延迟）也能补发。
     * 传 null 时保持原语义：只在恰好到期日当天触发，避免新装用户收到陈旧补发。
     */
    @JvmStatic
    fun shouldFire(spec: CycleSpec, today: Calendar, lastFiredDateText: String? = null): Boolean {
        return when (spec.kind) {
            Kind.DAY_OF_MONTH -> {
                if (lastFiredDateText == null) {
                    today.get(Calendar.DAY_OF_MONTH) == spec.value
                } else {
                    val lastFiredOrd = parseUtcDay(lastFiredDateText)
                            ?: return today.get(Calendar.DAY_OF_MONTH) == spec.value
                    latestDayOfMonthDue(spec.value, today) > lastFiredOrd
                }
            }
            Kind.INTERVAL_DAYS -> {
                val anchor = spec.anchorDate ?: return false
                val anchorOrd = parseUtcDay(anchor) ?: return false
                val todayOrd = utcDay(today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1,
                        today.get(Calendar.DAY_OF_MONTH))
                val diff = todayOrd - anchorOrd
                if (diff < 0) {
                    return false
                }
                val latestDue = anchorOrd + (diff / spec.value) * spec.value
                if (lastFiredDateText == null) {
                    latestDue == todayOrd
                } else {
                    val lastFiredOrd = parseUtcDay(lastFiredDateText)
                    lastFiredOrd == null || latestDue > lastFiredOrd
                }
            }
        }
    }

    /** 今天（含）之前最近的一个「每月 value 日」的 UTC 日序号。 */
    private fun latestDayOfMonthDue(value: Int, today: Calendar): Long {
        val year = today.get(Calendar.YEAR)
        val month = today.get(Calendar.MONTH) + 1
        val day = today.get(Calendar.DAY_OF_MONTH)
        return if (day >= value) {
            utcDay(year, month, value)
        } else {
            var dueYear = year
            var dueMonth = month - 1
            if (dueMonth == 0) {
                dueMonth = 12
                dueYear -= 1
            }
            utcDay(dueYear, dueMonth, value)
        }
    }

    /** 解析 yyyy-MM-dd 为 UTC 日序号；格式非法返回 null。 */
    private fun parseUtcDay(dateText: String): Long? {
        val parts = dateText.split("-")
        if (parts.size != 3) {
            return null
        }
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        return utcDay(year, month, day)
    }

    /** UTC 日的整数序号（UTC 无夏令时，日期差计算稳定）。 */
    private fun utcDay(year: Int, month: Int, day: Int): Long {
        val calendar = GregorianCalendar(TimeZone.getTimeZone("UTC"))
        calendar.clear()
        calendar.set(year, month - 1, day, 0, 0, 0)
        return calendar.timeInMillis / 86_400_000L
    }
}
