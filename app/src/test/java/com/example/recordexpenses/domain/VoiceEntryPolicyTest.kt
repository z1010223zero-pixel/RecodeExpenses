package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceEntryPolicyTest {

    private val categories = listOf("餐饮", "交通", "购物", "住房")

    @Test
    fun parsesChineseNumbers() {
        assertEquals(35L, VoiceEntryPolicy.parseChineseNumber("三十五"))
        assertEquals(123L, VoiceEntryPolicy.parseChineseNumber("一百二十三"))
        assertEquals(15L, VoiceEntryPolicy.parseChineseNumber("十五"))
        assertEquals(8L, VoiceEntryPolicy.parseChineseNumber("八"))
        assertEquals(200L, VoiceEntryPolicy.parseChineseNumber("两百"))
        assertNull(VoiceEntryPolicy.parseChineseNumber("午饭"))
    }

    @Test
    fun extractsArabicAmountWithUnit() {
        val parsed = VoiceEntryPolicy.parse("打车 12.5 元", categories)
        assertEquals(12.5, parsed.amount!!, 0.001)
        // 「打车」不是已知分类名，分类留空由用户手选
        assertNull(parsed.category)
        assertEquals("打车", parsed.cleanedNote)
    }

    @Test
    fun extractsChineseAmountWithUnit() {
        val parsed = VoiceEntryPolicy.parse("午饭 三十五块", categories)
        // 「午饭」不在已知分类里，分类留空由用户手选
        assertEquals(35.0, parsed.amount!!, 0.001)
        assertNull(parsed.category)
        assertEquals("午饭", parsed.cleanedNote)
    }

    @Test
    fun longestCategoryWins() {
        val wideCategories = listOf("交通", "交通工具", "餐饮")
        assertEquals("交通工具", VoiceEntryPolicy.matchCategory("买交通工具配件", wideCategories))
    }

    @Test
    fun amountWithoutUnitIsIgnored() {
        // 无单位裸数字不提取，避免误匹配电话号/日期等
        val parsed = VoiceEntryPolicy.parse("记一笔 35", categories)
        assertNull(parsed.amount)
        assertEquals("记一笔 35", parsed.cleanedNote)
    }

    @Test
    fun emptyTranscriptGivesEmptyResult() {
        val parsed = VoiceEntryPolicy.parse("  ", categories)
        assertNull(parsed.amount)
        assertNull(parsed.category)
        assertEquals("", parsed.cleanedNote)
    }

    @Test
    fun arabicPreferredOverChinese() {
        // 阿拉伯金额优先；清洗只移除被采用的那段，未采用的中文候选保留在备注里
        val parsed = VoiceEntryPolicy.parse("买菜 20 元 二十块", categories)
        assertEquals(20.0, parsed.amount!!, 0.001)
        assertEquals("买菜 二十块", parsed.cleanedNote)
    }

    @Test
    fun parsesChineseNumberWithTenThousandUnit() {
        // 「二十一万」应得 210000，而不是静默截断成 21
        assertEquals(210000L, VoiceEntryPolicy.parseChineseNumber("二十一万"))
        assertEquals(125000L, VoiceEntryPolicy.parseChineseNumber("十二万五千"))
        assertEquals(1200000000L, VoiceEntryPolicy.parseChineseNumber("十二亿"))
    }

    @Test
    fun bareBigUnitFailsInsteadOfZero() {
        // 裸「万块」解析失败返回 null，交给用户确认，而不是给 0
        assertNull(VoiceEntryPolicy.parseChineseNumber("万"))
    }
}
