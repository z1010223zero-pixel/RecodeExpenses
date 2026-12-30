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

    @Test
    fun marketingSuffixDoesNotFlipExpenseToIncome() {
        val points = PaymentNotificationPolicy.parse(
            "微信支付", "支付成功 ¥38.00，积分已入账", "微信支付"
        )
        assertEquals(0, points?.type)
        assertEquals(38.0, points?.amount ?: 0.0, 0.001)
        assertEquals("微信支付", points?.note)

        val coupon = PaymentNotificationPolicy.parse(
            "支付宝", "消费 ¥50.00，优惠券到账", "支付宝"
        )
        assertEquals(0, coupon?.type)
        assertEquals(50.0, coupon?.amount ?: 0.0, 0.001)
    }

    @Test
    fun refundAlwaysResolvesToIncomeEvenWithExpenseWord() {
        val refund = PaymentNotificationPolicy.parse(
            "支付宝", "消费退款到账 ¥12.50", "支付宝"
        )
        assertEquals(1, refund?.type)
        assertEquals(12.5, refund?.amount ?: 0.0, 0.001)

        val returned = PaymentNotificationPolicy.parse(
            "微信支付", "原支付已退回 ¥18.00", "微信支付"
        )
        assertEquals(1, returned?.type)
        assertEquals(18.0, returned?.amount ?: 0.0, 0.001)
    }

    @Test
    fun conflictingKeywordsOrMultipleDistinctAmountsReturnNull() {
        assertNull(
            PaymentNotificationPolicy.parse("微信支付", "支出 ¥30.00，收款成功 ¥30.00", "微信支付")
        )
        assertNull(
            PaymentNotificationPolicy.parse("微信支付", "支付成功 ¥38.00，满减立减 ¥5.00", "微信支付")
        )
        assertNull(
            PaymentNotificationPolicy.parse("支付宝", "付款 ¥20.00 返现 ¥2.00", "支付宝")
        )
        // 相同金额在标题与正文重复出现仍可唯一提取
        val repeated = PaymentNotificationPolicy.parse("支付 ¥25.00", "付款金额 ¥25.00", "微信支付")
        assertEquals(0, repeated?.type)
        assertEquals(25.0, repeated?.amount ?: 0.0, 0.001)
    }

    @Test
    fun dedupeCacheHandlesInterleavedUpdatesExpiryClockRollbackAndCapacity() {
        val cache = PaymentNotificationPolicy.DedupeCache(windowMillis = 60_000L, maxEntries = 2)
        val rawText = "支付成功 ¥38.00 商户ABC"
        val keyA = PaymentNotificationPolicy.buildDedupeKey("com.tencent.mm", "k1", "微信支付", rawText)
        val keyB = PaymentNotificationPolicy.buildDedupeKey("com.eg.android.AlipayGphone", "k2", "支付宝", "付款 ¥10.00")
        val keyC = PaymentNotificationPolicy.buildDedupeKey("com.tencent.mm", "k3", "微信支付", rawText)

        // 去重键为 SHA-256 摘要，不包含原文，且不同 notificationKey 必须区分
        assertEquals(64, keyA.length)
        assertFalse(keyA.contains("商户ABC"))
        assertFalse(keyA == keyC)

        // AA 与交错 ABA 去重
        assertFalse(cache.shouldSuppress(keyA, 1_000L))
        assertTrue(cache.shouldSuppress(keyA, 2_000L))
        assertFalse(cache.shouldSuppress(keyB, 3_000L))
        assertTrue(cache.shouldSuppress(keyA, 4_000L))

        // 容量上限 2：插入 keyC 后最老的 keyA 被淘汰
        assertFalse(cache.shouldSuppress(keyC, 5_000L))
        assertFalse(cache.shouldSuppress(keyA, 6_000L))

        // 过期后允许重新提示；时钟回拨也放行
        assertFalse(cache.shouldSuppress(keyA, 66_000L))
        assertFalse(cache.shouldSuppress(keyA, 1_000L))
    }
}
