package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteSuggestionPolicyTest {
    private fun stat(note: String, category: String, count: Int, ts: Long) =
        NoteSuggestionPolicy.NoteStat(note, category, count, ts)

    @Test fun prioritizesSelectedCategoryThenBackfillsGlobalUpToFive() {
        val stats = listOf(
            stat("打车", "交通", 10, 500L),
            stat("地铁", "交通", 9, 450L),
            stat("拿铁", "餐饮", 3, 200L),
            stat("午饭", "餐饮", 5, 100L),
            stat("电费", "居家", 8, 400L),
            stat("电影", "娱乐", 7, 300L),
            stat("理发", "生活", 6, 250L)
        )
        assertEquals(
            listOf("午饭", "拿铁", "打车", "地铁", "电费"),
            NoteSuggestionPolicy.suggest(stats, selectedCategory = "餐饮")
        )
    }

    @Test fun breaksFrequencyTiesByMostRecentTimestamp() {
        val stats = listOf(
            stat("早饭", "餐饮", 4, 100L),
            stat("晚饭", "餐饮", 4, 500L),
            stat("下午茶", "餐饮", 4, 300L)
        )
        assertEquals(
            listOf("晚饭", "下午茶", "早饭"),
            NoteSuggestionPolicy.suggest(stats, selectedCategory = "餐饮")
        )
    }

    @Test fun filtersBlankLongAndHiddenNotesAndMergesAcrossCategories() {
        val stats = listOf(
            stat("   ", "餐饮", 99, 900L),
            stat("这是一个超过二十四个字符的超级超级超级超级长的小票识别备注内容", "餐饮", 50, 800L),
            stat("咖啡", "餐饮", 2, 100L),
            stat("咖啡", "社交", 5, 400L),
            stat("屏蔽项", "餐饮", 10, 700L)
        )
        val result = NoteSuggestionPolicy.suggest(
            stats = stats,
            selectedCategory = null,
            hiddenNotes = setOf(" 屏蔽项 ")
        )
        assertEquals(listOf("咖啡"), result)
    }

    @Test fun filtersLiveQueryWithPrefixBeforeSubstringAndHidesExactMatch() {
        val stats = listOf(
            stat("美式咖啡", "餐饮", 10, 500L),
            stat("咖啡豆", "购物", 2, 200L),
            stat("咖啡", "餐饮", 9, 400L),
            stat("冰咖啡", "餐饮", 8, 300L),
            stat("拿铁", "餐饮", 7, 250L)
        )
        assertEquals(
            listOf("咖啡豆", "美式咖啡", "冰咖啡"),
            NoteSuggestionPolicy.suggest(stats, selectedCategory = "餐饮", query = "咖啡")
        )
        assertTrue(
            NoteSuggestionPolicy.suggest(stats, selectedCategory = "餐饮", query = "xyz").isEmpty()
        )
    }
}
