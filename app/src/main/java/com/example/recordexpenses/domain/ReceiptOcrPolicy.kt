package com.example.recordexpenses.domain

/**
 * 票据小票 OCR 文本解析策略（PRD V1.5 图片票据记账）：
 * 从小票 OCR 文本或电子凭证文字中提取「实付/合计金额」「支付方式（微信/支付宝/银行卡/现金）」「商户名称」并匹配分类。
 */
object ReceiptOcrPolicy {

    data class ReceiptDraft(
        val amount: Double?,
        val category: String?,
        val accountName: String,
        val note: String
    )

    private const val PRICE = """([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(\.[0-9]{1,2})?(?![0-9.,])"""
    private const val SEPARATOR = """\s*(?:金额)?\s*[:：]?\s*(?:¥|￥|RMB|CNY)?\s*"""
    private val PAID = Regex("""(?:实\s*付|实际支付|付款金额|支付金额|交易金额|到账金额|AMOUNT PAID)""" + SEPARATOR + PRICE, RegexOption.IGNORE_CASE)
    private val TOTAL = Regex("""(?:应付|合计|总计|消费|(?<!优惠)金额|\bTOTAL\b|\bAmount\b)""" + SEPARATOR + PRICE, RegexOption.IGNORE_CASE)
    private val CURRENCY = Regex("""[¥￥]\s*""" + PRICE)
    private val MERCHANT_REGEX = Regex(
        """(?:商户(?:名称)?|店名|收款方|门店)\s*[：:]\s*([^\n\r，,。]{2,24})"""
    )

    @JvmStatic
    fun parse(rawText: String?, availableCategories: List<String>): ReceiptDraft {
        val text = rawText?.trim().orEmpty()
        if (text.isEmpty()) {
            return ReceiptDraft(null, null, "", "")
        }

        val amount = extractAmount(text)
        val account = detectAccount(text)
        val merchant = extractMerchant(text)
        val category = matchCategory(text, availableCategories)
        val note = when {
            merchant.isNotEmpty() -> merchant
            else -> text.lines()
                .map { it.trim() }
                .firstOrNull { it.length in 2..28 && !it.all { ch -> ch.isDigit() || ch == '.' } }
                .orEmpty()
        }
        return ReceiptDraft(
            amount = amount,
            category = category,
            accountName = account,
            note = note
        )
    }

    private fun extractAmount(text: String): Double? {
        val normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
        for (pattern in listOf(PAID, TOTAL, CURRENCY)) {
            val matches = pattern.findAll(normalized).map {
                (it.groupValues[1].replace(",", "") + it.groupValues[2]).toDoubleOrNull()
            }.distinct().take(2).toList()
            if (matches.isNotEmpty()) {
                return matches.singleOrNull()?.takeIf { it > 0 && it <= 999999999999.99 }
            }
        }
        return null
    }

    private fun detectAccount(text: String): String {
        return when {
            text.contains("支付宝") || text.contains("花呗") || text.contains("Alipay", ignoreCase = true) -> "支付宝"
            text.contains("微信") || text.contains("WeChat", ignoreCase = true) -> "微信"
            text.contains("银行") || text.contains("信用卡") || text.contains("储蓄卡") || text.contains("云闪付") -> "银行卡"
            text.contains("现金") || text.contains("Cash", ignoreCase = true) -> "现金"
            else -> ""
        }
    }

    private fun extractMerchant(text: String): String {
        MERCHANT_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.let {
            if (it.isNotEmpty()) return it
        }
        return ""
    }

    private fun matchCategory(text: String, categories: List<String>): String? {
        for (cat in categories) {
            if (cat.isNotBlank() && text.contains(cat)) {
                return cat
            }
        }
        val keywordMap = listOf(
            listOf("餐饮", "饭", "咖啡", "奶茶", "瑞幸", "星巴克", "美团", "饿了么", "火锅", "面", "早餐", "午餐", "晚餐") to "餐饮",
            listOf("打车", "滴滴", "地铁", "公交", "高铁", "火车", "机票", "加油", "停车", "出行", "交通") to "交通",
            listOf("超市", "便利店", "全家", "罗森", "盒马", "山姆", "淘宝", "京东", "拼多多", "商城") to "购物",
            listOf("电影", "游戏", "KTV", "演出", "会员", "门票") to "娱乐",
            listOf("医院", "药店", "门诊", "体检", "挂号", "药房") to "医疗",
            listOf("房租", "水电", "燃气", "物业", "宽带", "话费") to "居住"
        )
        for ((keywords, targetName) in keywordMap) {
            if (keywords.any { text.contains(it, ignoreCase = true) }) {
                val candidate = categories.firstOrNull { it == targetName || it.contains(targetName) }
                if (candidate != null) return candidate
            }
        }
        return null
    }
}
