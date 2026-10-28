package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryLearningPolicyTest {

    private fun entry(note: String, category: String) =
        CategoryLearningPolicy.HistoryEntry(note, category)

    @Test
    fun exactNoteRecommendsMostFrequentCategory() {
        val history = listOf(
            entry("打车回家", "交通"),
            entry("打车回家", "交通"),
            entry("打车回家", "购物"),
            entry("", "餐饮")
        )
        assertEquals("交通", CategoryLearningPolicy.recommendCategory("打车回家", history))
    }

    @Test
    fun containmentRecommendsMostRecentMatch() {
        val history = listOf(
            entry("打车", "交通"),
            entry("午饭", "餐饮")
        )
        assertEquals("交通", CategoryLearningPolicy.recommendCategory("打车回家", history))
    }

    @Test
    fun reverseContainmentMatchesShortInput() {
        val history = listOf(entry("午饭在公司", "餐饮"))
        assertEquals("餐饮", CategoryLearningPolicy.recommendCategory("午饭", history))
    }

    @Test
    fun shortHistoryKeywordIsIgnored() {
        val history = listOf(entry("饭", "餐饮"))
        assertNull(CategoryLearningPolicy.recommendCategory("吃饭", history))
    }

    @Test
    fun emptyNoteOrHistoryReturnsNull() {
        assertNull(CategoryLearningPolicy.recommendCategory("  ", listOf(entry("午饭", "餐饮"))))
        assertNull(CategoryLearningPolicy.recommendCategory("午饭", emptyList()))
        assertNull(CategoryLearningPolicy.recommendCategory(null, listOf(entry("午饭", "餐饮"))))
    }

    @Test
    fun recentEntryWinsWhenBothContain() {
        // 两条历史都包含匹配输入时，最近一条优先
        val history = listOf(
            entry("打车", "购物"),
            entry("打车回家", "交通")
        )
        assertEquals("购物", CategoryLearningPolicy.recommendCategory("打车上班", history))
    }
}
