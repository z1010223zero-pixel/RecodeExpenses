package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptOcrPolicyTest {

    private val categories = listOf("餐饮", "交通", "购物", "娱乐", "医疗", "居住")

    @Test
    fun paidPriceWinsOverSubtotalAndDiscount() {
        val draft = ReceiptOcrPolicy.parse("合计 ￥1,280.00\n优惠金额 30.50\n实 付 金额：\n￥１,２４９.５０", categories)
        assertEquals(1249.5, draft.amount!!, 0.001)
        assertEquals("", draft.accountName)
    }

    @Test
    fun ambiguousOrMalformedPriceDoesNotOverwriteDraft() {
        for (text in listOf("¥20.00 ¥25.00", "实付 2.333", "实付 100\n实付 30", "实付 0 合计 13")) {
            assertEquals(null, ReceiptOcrPolicy.parse(text, categories).amount)
        }
    }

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
