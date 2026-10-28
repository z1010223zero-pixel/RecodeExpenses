package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEntryPolicyTest {

    private val categories = listOf("餐饮", "交通", "购物", "工资")

    @Test
    fun normalizeDraftMapsTypeAndCategory() {
        val draft = AiEntryPolicy.normalizeDraft("expense", 35.0, "餐饮", "午饭", categories)!!
        assertEquals(0, draft.type)
        assertEquals(35.0, draft.amount, 0.001)
        assertEquals("餐饮", draft.category)
        assertEquals("午饭", draft.note)
    }

    @Test
    fun normalizeDraftRejectsUnrecognizedType() {
        // 类型文本无法识别时返回 null 交给用户确认，而不是默认记支出
        assertNull(AiEntryPolicy.normalizeDraft("transfer", 12.0, "餐饮", "", categories))
        assertNull(AiEntryPolicy.normalizeDraft("", 12.0, "餐饮", "", categories))
        assertNull(AiEntryPolicy.normalizeDraft(null, 12.0, "餐饮", "", categories))
    }

    @Test
    fun normalizeDraftRejectsNonPositiveAmount() {
        assertNull(AiEntryPolicy.normalizeDraft("expense", 0.0, "餐饮", "", categories))
        assertNull(AiEntryPolicy.normalizeDraft("expense", null, "餐饮", "", categories))
        assertNull(AiEntryPolicy.normalizeDraft("expense", -5.0, "餐饮", "", categories))
    }

    @Test
    fun unknownCategoryBecomesEmptyForUserToFill() {
        val draft = AiEntryPolicy.normalizeDraft("支出", 42.0, "宠物", "猫粮", categories)!!
        assertEquals(0, draft.type)
        assertEquals("", draft.category)
        assertEquals("猫粮", draft.note)
    }

    @Test
    fun categoryFuzzyMatching() {
        assertEquals("餐饮", AiEntryPolicy.normalizeDraft("expense", 10.0, "餐饮", "", categories)!!.category)
        assertEquals("餐饮", AiEntryPolicy.normalizeDraft("expense", 10.0, "餐饮美食", "", categories)!!.category)
        assertEquals("工资", AiEntryPolicy.normalizeDraft("income", 5000.0, "工资", "发薪", categories)!!.category)
    }

    @Test
    fun incomeTypeTextVariants() {
        assertEquals(1, AiEntryPolicy.normalizeDraft("income", 1.0, "", "", categories)!!.type)
        assertEquals(1, AiEntryPolicy.normalizeDraft("收入", 1.0, "", "", categories)!!.type)
        assertEquals(0, AiEntryPolicy.normalizeDraft("expense", 1.0, "", "", categories)!!.type)
        assertEquals(0, AiEntryPolicy.normalizeDraft("支出", 1.0, "", "", categories)!!.type)
        // 类型缺失不再是默认支出，而是整体解析失败交给用户确认（见 normalizeDraftRejectsUnrecognizedType）
        assertNull(AiEntryPolicy.normalizeDraft(null, 1.0, "", "", categories))
    }

    @Test
    fun promptContainsCategoryListAndUserText() {
        val prompt = AiEntryPolicy.buildPrompt("午饭 35 元", categories)
        assertTrue(prompt.contains("餐饮"))
        assertTrue(prompt.contains("工资"))
        assertTrue(prompt.contains("午饭 35 元"))
        assertTrue(prompt.contains("expense"))
    }

    @Test
    fun extractsContentFromChatResponse() {
        val response = "{\"choices\":[{\"message\":{\"role\":\"assistant\"," +
                "\"content\":\"{\\\"type\\\":\\\"expense\\\",\\\"amount\\\":35.5," +
                "\\\"category\\\":\\\"餐饮\\\",\\\"note\\\":\\\"午饭\\\"}\"}}]}"
        val content = AiEntryPolicy.extractContent(response)!!
        val draft = AiEntryPolicy.extractDraftFromContent(content, categories)!!
        assertEquals(0, draft.type)
        assertEquals(35.5, draft.amount, 0.001)
        assertEquals("餐饮", draft.category)
        assertEquals("午饭", draft.note)
    }

    @Test
    fun extractsDraftFromFencedContent() {
        val content = "解析结果：\n```json\n{\"type\":\"income\",\"amount\":3000,\"category\":\"工资\",\"note\":\"月薪\"}\n```\n请确认"
        val draft = AiEntryPolicy.extractDraftFromContent(content, categories)!!
        assertEquals(1, draft.type)
        assertEquals(3000.0, draft.amount, 0.001)
    }

    @Test
    fun malformedResponseReturnsNull() {
        assertNull(AiEntryPolicy.extractContent("not json"))
        assertNull(AiEntryPolicy.extractDraftFromContent("没有 JSON", categories))
        assertNull(AiEntryPolicy.extractDraftFromContent("{\"type\":\"expense\",\"amount\":0}", categories))
    }
}
