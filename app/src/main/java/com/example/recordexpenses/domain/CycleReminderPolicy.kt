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
            add(name)
            add(note)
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

    /** 今天是否应触发该周期提醒。 */
    @JvmStatic
    fun shouldFire(spec: CycleSpec, today: Calendar): Boolean {
        return when (spec.kind) {
            Kind.DAY_OF_MONTH -> today.get(Calendar.DAY_OF_MONTH) == spec.value
            Kind.INTERVAL_DAYS -> {
                val anchor = spec.anchorDate ?: return false
                val anchorParts = anchor.split("-")
                if (anchorParts.size != 3) {
                    return false
                }
                val anchorYear = anchorParts[0].toIntOrNull() ?: return false
                val anchorMonth = anchorParts[1].toIntOrNull() ?: return false
                val anchorDay = anchorParts[2].toIntOrNull() ?: return false
                val diff = utcDay(today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1,
                        today.get(Calendar.DAY_OF_MONTH)) -
                        utcDay(anchorYear, anchorMonth, anchorDay)
                diff >= 0 && diff % spec.value == 0L
            }
        }
    }

    /** UTC 日的整数序号（UTC 无夏令时，日期差计算稳定）。 */
    private fun utcDay(year: Int, month: Int, day: Int): Long {
        val calendar = GregorianCalendar(TimeZone.getTimeZone("UTC"))
        calendar.clear()
        calendar.set(year, month - 1, day, 0, 0, 0)
        return calendar.timeInMillis / 86_400_000L
    }
}
