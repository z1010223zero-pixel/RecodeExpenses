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
    const val DEFAULT_DEDUPE_MAX_ENTRIES = 64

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
    private val REFUND_KEYWORDS = listOf("退款", "退回")
    private val INCOME_KEYWORDS = listOf("退款", "到账", "入账", "收款成功")
    private val NON_CASH_INCOME_PHRASES = listOf(
        "积分已入账", "积分入账", "积分到账",
        "金币已入账", "金币入账", "金币到账",
        "能量到账", "优惠券到账", "成长值到账", "立减金到账"
    )

    /** 金额必须带货币符号、「人民币」或「元」，避免把尾号/验证码当金额。 */
    private val AMOUNT_PATTERNS = listOf(
        Regex("""[¥￥]\s*([0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?:人民币|RMB)\s*([0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""([0-9]+(?:\.[0-9]{1,2})?)\s*元""")
    )

    data class PaymentNotice(val type: Int, val amount: Double, val note: String)

    /** 有界、多槽、线程安全的通知去重缓存（仅保存 SHA-256 摘要，不持有原文）。 */
    class DedupeCache(
        private val windowMillis: Long = DEDUPE_WINDOW_MILLIS,
        private val maxEntries: Int = DEFAULT_DEDUPE_MAX_ENTRIES
    ) {
        init {
            require(windowMillis > 0L) { "windowMillis must be positive" }
            require(maxEntries > 0) { "maxEntries must be positive" }
        }

        private val lock = Any()
        private val seenAtByKey = LinkedHashMap<String, Long>()

        fun shouldSuppress(key: String, now: Long): Boolean = synchronized(lock) {
            val iterator = seenAtByKey.entries.iterator()
            while (iterator.hasNext()) {
                val ts = iterator.next().value
                if (now < ts || now - ts >= windowMillis) {
                    iterator.remove()
                }
            }
            val previous = seenAtByKey[key]
            if (previous != null && now - previous in 0 until windowMillis) {
                return@synchronized true
            }
            seenAtByKey[key] = now
            while (seenAtByKey.size > maxEntries) {
                val oldestKey = seenAtByKey.entries.firstOrNull()?.key ?: break
                seenAtByKey.remove(oldestKey)
            }
            false
        }
    }

    /** 命中监听范围时返回展示名，否则 null。 */
    @JvmStatic
    fun sourceLabel(packageName: String?): String? = SOURCE_LABELS[packageName]

    /** 生成不可逆 SHA-256 去重键，避免在内存中保留支付原文。 */
    @JvmStatic
    fun buildDedupeKey(
        packageName: String?,
        notificationKey: String?,
        title: String?,
        text: String?
    ): String {
        val raw = listOf(
            packageName.orEmpty(),
            notificationKey.orEmpty(),
            title.orEmpty(),
            text.orEmpty()
        ).joinToString("\u0000")
        return CloudSyncPolicy.sha256Hex(raw.toByteArray(Charsets.UTF_8))
    }

    /**
     * 解析一条通知：
     * 1. 先剔除非现金营销附言（如「积分已入账」「优惠券到账」），避免污染收支方向；
     * 2. 「退款/退回」明确判收入；同时命中其他收入与支出关键词视为歧义返回 null；
     * 3. 金额必须且仅有一个唯一正值（忽略跨标题/正文重复出现的相同金额），多金额歧义返回 null；
     * 4. 仅返回标题/来源名作为备注，不持久化支付通知原文。
     */
    @JvmStatic
    fun parse(title: String?, text: String?, sourceLabel: String): PaymentNotice? {
        val body = listOfNotNull(title, text).filter { it.isNotBlank() }.joinToString(" ")
        if (body.isBlank()) {
            return null
        }
        val sanitized = NON_CASH_INCOME_PHRASES.fold(body) { acc, phrase ->
            acc.replace(phrase, " ")
        }
        val hasRefund = REFUND_KEYWORDS.any { sanitized.contains(it) }
        val hasIncome = INCOME_KEYWORDS.any { sanitized.contains(it) }
        val hasExpense = EXPENSE_KEYWORDS.any { sanitized.contains(it) }

        val type = when {
            hasRefund -> 1
            hasIncome && hasExpense -> return null
            hasIncome -> 1
            hasExpense -> 0
            else -> return null
        }
        val amount = extractAmount(body) ?: return null
        if (amount <= 0.0) {
            return null
        }
        val note = title?.trim().orEmpty().ifEmpty { sourceLabel }
        return PaymentNotice(type, amount, note)
    }

    /** 按货币符号/单位提取唯一正金额（单位：元）；0 个或多个不同金额均返回 null。 */
    @JvmStatic
    fun extractAmount(text: String): Double? {
        val distinct = extractDistinctAmountCents(text)
        return if (distinct.size == 1) MoneyMath.fromCents(distinct[0]) else null
    }

    internal fun extractDistinctAmountCents(text: String): List<Long> {
        var normalized = text
        repeat(2) {
            normalized = normalized.replace(Regex("""(\d),(\d{3})"""), "$1$2")
        }
        val usedRanges = mutableListOf<IntRange>()
        val amounts = LinkedHashSet<Long>()
        for (pattern in AMOUNT_PATTERNS) {
            for (match in pattern.findAll(normalized)) {
                val range = match.range
                if (usedRanges.any { existing -> range.first <= existing.last && existing.first <= range.last }) {
                    continue
                }
                val value = match.groupValues[1].toDoubleOrNull() ?: continue
                if (!value.isFinite()) continue
                val cents = MoneyMath.toCents(value)
                if (cents > 0L) {
                    usedRanges.add(range)
                    amounts.add(cents)
                }
            }
        }
        return amounts.toList()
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
