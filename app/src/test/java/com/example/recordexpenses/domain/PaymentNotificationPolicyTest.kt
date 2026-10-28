package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentNotificationPolicyTest {

    @Test
    fun parseWechatPaymentAsExpense() {
        val notice = PaymentNotificationPolicy.parse(
            "微信支付", "微信支付凭证 付款金额 ¥25.00", "微信支付"
        )
        assertEquals(0, notice?.type)
        assertEquals(25.0, notice?.amount ?: 0.0, 0.001)
        assertEquals("微信支付", notice?.note)
    }

    @Test
    fun parseAlipayRefundAsIncome() {
        val notice = PaymentNotificationPolicy.parse(
            "支付宝", "退款到账 12.50元", "支付宝"
        )
        assertEquals(1, notice?.type)
        assertEquals(12.5, notice?.amount ?: 0.0, 0.001)
    }

    @Test
    fun parseBankExpenseWithThousandsSeparator() {
        val notice = PaymentNotificationPolicy.parse(
            "云闪付", "您尾号1234的储蓄卡消费人民币1,234.00元", "云闪付"
        )
        assertEquals(0, notice?.type)
        assertEquals(1234.0, notice?.amount ?: 0.0, 0.001)
    }

    @Test
    fun ignoreNotificationWithoutPaymentKeyword() {
        assertNull(PaymentNotificationPolicy.parse("微信", "您有一条新消息 ¥12.00", "微信支付"))
    }

    @Test
    fun ignoreAmountWithoutCurrencyUnit() {
        assertNull(PaymentNotificationPolicy.parse("支付宝", "退款到账 88", "支付宝"))
    }

    @Test
    fun ignoreZeroAmount() {
        assertNull(PaymentNotificationPolicy.parse("微信支付", "支付成功 ¥0.00", "微信支付"))
    }

    @Test
    fun onlyKnownPackagesHaveSourceLabel() {
        assertEquals("微信支付", PaymentNotificationPolicy.sourceLabel("com.tencent.mm"))
        assertEquals("支付宝", PaymentNotificationPolicy.sourceLabel("com.eg.android.AlipayGphone"))
        assertEquals("云闪付", PaymentNotificationPolicy.sourceLabel("com.unionpay"))
        assertNull(PaymentNotificationPolicy.sourceLabel("com.example.other"))
        assertNull(PaymentNotificationPolicy.sourceLabel(null))
    }

    @Test
    fun duplicateDetectionUsesWindow() {
        assertTrue(PaymentNotificationPolicy.isDuplicate("k", 1_000L, "k", 1_000L + 59_999L))
        assertFalse(PaymentNotificationPolicy.isDuplicate("k", 1_000L, "k", 1_000L + 60_000L))
        assertFalse(PaymentNotificationPolicy.isDuplicate("a", 1_000L, "b", 1_001L))
    }

    @Test
    fun amountPrefersCurrencyOverCardTail() {
        assertEquals(45.0, PaymentNotificationPolicy.extractAmount("尾号1234 支付 ¥45.00") ?: 0.0, 0.001)
    }
}
