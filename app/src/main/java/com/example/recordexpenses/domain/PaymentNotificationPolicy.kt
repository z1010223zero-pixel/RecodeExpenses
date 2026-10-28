package com.example.recordexpenses.domain

/**
 * 支付通知监听（P6-3，实验性）：从微信/支付宝/云闪付的支付通知中
 * 提取金额与收支方向。纯逻辑不依赖 Android，便于 JVM 单测；
 * 通知读取与本地提醒在 notify 包实现。
 */
object PaymentNotificationPolicy {

    /** 通知点击后带入记账页的预填参数。 */
    const val EXTRA_FROM_PAYMENT = "extra_from_payment_notice"
    const val EXTRA_AMOUNT = "extra_payment_amount"
    const val EXTRA_TYPE = "extra_payment_type"
    const val EXTRA_NOTE = "extra_payment_note"

    /** 同一段文案在窗口期内重复回调（通知更新）只提示一次。 */
    const val DEDUPE_WINDOW_MILLIS = 60_000L

    /** 监听范围：包名 → 展示名；范围外的通知直接忽略。 */
    @JvmField
    val SOURCE_LABELS: Map<String, String> = mapOf(
        "com.tencent.mm" to "微信支付",
        "com.eg.android.AlipayGphone" to "支付宝",
        "com.unionpay" to "云闪付"
    )

    private val EXPENSE_KEYWORDS = listOf(
        "支付成功", "付款成功", "已支付", "已付款", "付款金额", "支付金额", "消费", "扣款", "支出"
    )
    private val INCOME_KEYWORDS = listOf("退款", "到账", "入账", "收款成功")

    /** 金额必须带货币符号、「人民币」或「元」，避免把尾号/验证码当金额。 */
    private val AMOUNT_PATTERNS = listOf(
        Regex("""[¥￥]\s*([0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?:人民币|RMB)\s*([0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""([0-9]+(?:\.[0-9]{1,2})?)\s*元""")
    )

    data class PaymentNotice(val type: Int, val amount: Double, val note: String)

    /** 命中监听范围时返回展示名，否则 null。 */
    @JvmStatic
    fun sourceLabel(packageName: String?): String? = SOURCE_LABELS[packageName]

    /**
     * 解析一条通知：命中收入/支出关键词且能提取 >0 金额时返回草稿。
     * 方向优先判收入（退款/到账），避免「收款方」等字样误判为收入。
     */
    @JvmStatic
    fun parse(title: String?, text: String?, sourceLabel: String): PaymentNotice? {
        val body = listOfNotNull(title, text).filter { it.isNotBlank() }.joinToString(" ")
        if (body.isBlank()) {
            return null
        }
        val isIncome = INCOME_KEYWORDS.any { body.contains(it) }
        if (!isIncome && EXPENSE_KEYWORDS.none { body.contains(it) }) {
            return null
        }
        val amount = extractAmount(body) ?: return null
        if (amount <= 0.0) {
            return null
        }
        val note = title?.trim().orEmpty().ifEmpty { sourceLabel }
        return PaymentNotice(if (isIncome) 1 else 0, amount, note)
    }

    /** 按货币符号/单位提取金额；先去掉千分位逗号。 */
    @JvmStatic
    fun extractAmount(text: String): Double? {
        var normalized = text
        repeat(2) {
            normalized = normalized.replace(Regex("""(\d),(\d{3})"""), "$1$2")
        }
        for (pattern in AMOUNT_PATTERNS) {
            val match = pattern.find(normalized) ?: continue
            val value = match.groupValues[1].toDoubleOrNull() ?: continue
            if (value > 0.0) {
                return value
            }
        }
        return null
    }

    /** 同一 key 在窗口期内视为重复；窗口外或 key 不同都允许再次提示。 */
    @JvmStatic
    @JvmOverloads
    fun isDuplicate(
        previousKey: String?,
        previousAt: Long,
        key: String,
        now: Long,
        windowMillis: Long = DEDUPE_WINDOW_MILLIS
    ): Boolean = previousKey == key && now - previousAt in 0 until windowMillis
}
