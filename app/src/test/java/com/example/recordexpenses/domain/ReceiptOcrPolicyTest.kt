package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptOcrPolicyTest {

    private val categories = listOf("餐饮", "交通", "购物", "娱乐", "医疗", "居住")

    @Test
    fun parse_extractsMerchantAmountAccountAndCategory() {
        val sample = """
            商户名称：瑞幸咖啡（科技园店）
            商品：生椰拿铁 x1
            实付：¥18.50
            支付方式：支付宝
        """.trimIndent()

        val draft = ReceiptOcrPolicy.parse(sample, categories)
        assertEquals(18.50, draft.amount!!, 0.001)
        assertEquals("餐饮", draft.category)
        assertEquals("支付宝", draft.accountName)
        assertEquals("瑞幸咖啡（科技园店）", draft.note)
    }

    @Test
    fun parse_fallsBackToLargestCurrencyToken() {
        val sample = "盒马鲜生 优惠 ¥5.00 应付 ¥68.80 微信支付"
        val draft = ReceiptOcrPolicy.parse(sample, categories)
        assertEquals(68.80, draft.amount!!, 0.001)
        assertEquals("购物", draft.category)
        assertEquals("微信", draft.accountName)
    }
}
