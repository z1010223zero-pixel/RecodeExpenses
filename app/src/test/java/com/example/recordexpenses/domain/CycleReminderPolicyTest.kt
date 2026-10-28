package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class CycleReminderPolicyTest {

    private fun calendar(year: Int, month: Int, day: Int): Calendar =
        GregorianCalendar(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            clear()
            set(year, month - 1, day, 10, 0, 0)
        }

    @Test
    fun encodeDecodeRoundTripForDayOfMonth() {
        val payload = CycleReminderPolicy.encode(
            CycleReminderPolicy.Kind.DAY_OF_MONTH, 15, "房租", "每月交房租", null
        )
        val spec = CycleReminderPolicy.decode(payload)!!
        assertEquals(CycleReminderPolicy.Kind.DAY_OF_MONTH, spec.kind)
        assertEquals(15, spec.value)
        assertEquals("房租", spec.name)
        assertEquals("每月交房租", spec.note)
    }

    @Test
    fun encodeDecodeRoundTripForIntervalDays() {
        val payload = CycleReminderPolicy.encode(
            CycleReminderPolicy.Kind.INTERVAL_DAYS, 10, "会员", "每 10 天", "2026-10-28"
        )
        val spec = CycleReminderPolicy.decode(payload)!!
        assertEquals(CycleReminderPolicy.Kind.INTERVAL_DAYS, spec.kind)
        assertEquals(10, spec.value)
        assertEquals("2026-10-28", spec.anchorDate)
    }

    @Test
    fun decodeRejectsInvalidPayloads() {
        assertNull(CycleReminderPolicy.decode(null))
        assertNull(CycleReminderPolicy.decode(""))
        assertNull(CycleReminderPolicy.decode("unknown|15|a|b"))
        assertNull(CycleReminderPolicy.decode("dayOfMonth|15"))
        assertNull(CycleReminderPolicy.decode("dayOfMonth|abc|a|b"))
        // dayOfMonth 29 在 2 月会缺失，拒绝
        assertNull(CycleReminderPolicy.decode("dayOfMonth|29|a|b"))
        assertNull(CycleReminderPolicy.decode("intervalDays|366|a|b|2026-01-01"))
        assertNull(CycleReminderPolicy.decode("intervalDays|10|a|b"))
    }

    @Test
    fun dayOfMonthFiresOnMatchingDay() {
        val spec = CycleReminderPolicy.decode("dayOfMonth|15|房租|备注")!!
        assertTrue(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 15)))
        assertTrue(CycleReminderPolicy.shouldFire(spec, calendar(2026, 2, 15)))
        assertFalse(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 14)))
    }

    @Test
    fun intervalDaysFiresOnAnchorMultiples() {
        val spec = CycleReminderPolicy.decode("intervalDays|10|会员|备注|2026-10-20")!!
        assertTrue(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 20)))
        assertTrue(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 30)))
        // 跨月：10-20 起每 10 天，11-9 是第 20 天
        assertTrue(CycleReminderPolicy.shouldFire(spec, calendar(2026, 11, 9)))
        assertFalse(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 25)))
        // 锚点之前不触发
        assertFalse(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 10)))
    }

    @Test
    fun dayOfMonthCatchesUpAfterMissedScan() {
        val spec = CycleReminderPolicy.decode("dayOfMonth|15|房租|备注")!!
        // 上次触发是 9-15，10 月扫描被拖到 10-17 才跑：区间内 10-15 已到期 → 补发
        assertTrue(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 17), "2026-09-15"))
        // 当天已触发过则不重复
        assertFalse(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 17), "2026-10-15"))
        // 未到期的日子不触发
        assertFalse(CycleReminderPolicy.shouldFire(spec, calendar(2026, 11, 3), "2026-10-15"))
    }

    @Test
    fun intervalDaysCatchesUpAfterMissedScan() {
        val spec = CycleReminderPolicy.decode("intervalDays|10|会员|备注|2026-10-20")!!
        // 到期日 10-30 被拖到 10-31 扫描：补发
        assertTrue(CycleReminderPolicy.shouldFire(spec, calendar(2026, 10, 31), "2026-10-20"))
        // 已在 10-31 触发过，下个到期日 11-9 之前不重复
        assertFalse(CycleReminderPolicy.shouldFire(spec, calendar(2026, 11, 5), "2026-10-31"))
        // 11-9 到期 → 补发
        assertTrue(CycleReminderPolicy.shouldFire(spec, calendar(2026, 11, 9), "2026-10-31"))
    }

    @Test
    fun encodeStripsPipeFromNameAndNote() {
        val payload = CycleReminderPolicy.encode(
                CycleReminderPolicy.Kind.DAY_OF_MONTH, 5, "房|租", "交|租", null)
        val spec = CycleReminderPolicy.decode(payload)!!
        assertEquals("房/租", spec.name)
        assertEquals("交/租", spec.note)
    }
}
