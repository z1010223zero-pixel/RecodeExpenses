package com.example.recordexpenses.domain

/**
 * 语音记账解析（PRD V2「语音记账」，DraftSource.VOICE）：
 * 从识别文本中提取金额（阿拉伯或中文数字 + 块/元）与分类（已知分类名最长匹配）。
 * 纯 JVM 逻辑便于单元测试，识别本身交给系统 SpeechRecognizer。
 */
object VoiceEntryPolicy {

    data class ParsedVoiceEntry(
        val amount: Double?,
        val category: String?,
        val cleanedNote: String
    )

    private val digitMap = mapOf(
        '零' to 0L, '一' to 1L, '二' to 2L, '三' to 3L, '四' to 4L,
        '五' to 5L, '六' to 6L, '七' to 7L, '八' to 8L, '九' to 9L, '两' to 2L
    )
    private val unitMap = mapOf('十' to 10L, '百' to 100L, '千' to 1000L)
    // 万/亿是节单位：前面累计段整体乘以基数，与十/百/千的逐位乘法不同
    private val bigUnitMap = mapOf('万' to 10_000L, '亿' to 100_000_000L)

    private val arabicAmountPattern = Regex("""(\d+(?:\.\d{1,2})?)\s*(?:块钱|块|元)""")
    private val chineseAmountPattern = Regex("""([零一二三四五六七八九十百千两万亿]+)\s*(?:块钱|块|元)""")

    /** 中文数字转数值，支持 零~九千九百九十九 与「两/万/亿」；无有效数字返回 null。 */
    @JvmStatic
    fun parseChineseNumber(text: String): Long? {
        var total = 0L
        var section = 0L
        var current = 0L
        var hasValue = false
        for (c in text) {
            when {
                digitMap.containsKey(c) -> {
                    current = digitMap.getValue(c)
                    hasValue = true
                }
                unitMap.containsKey(c) -> {
                    if (current == 0L) current = 1L // 「十五」的十按 1 处理
                    section += current * unitMap.getValue(c)
                    current = 0L
                    hasValue = true
                }
                bigUnitMap.containsKey(c) -> {
                    // 「二十一万」= 21 * 10000；前面没有数字的裸「万」按解析失败处理，
                    // 静默给 0 会让金额错一个数量级
                    if (!hasValue) {
                        return null
                    }
                    total += (section + current) * bigUnitMap.getValue(c)
                    section = 0L
                    current = 0L
                }
                else -> {
                    // 遇到非中文数字字符即结束
                    return if (hasValue) total + section + current else null
                }
            }
        }
        return if (hasValue) total + section + current else null
    }

    /** 分类名最长匹配（避免「交通」被「交」类短名抢先）。 */
    @JvmStatic
    fun matchCategory(transcript: String, knownCategories: List<String>): String? {
        var best: String? = null
        for (name in knownCategories) {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) {
                continue
            }
            if (transcript.contains(trimmed) && (best == null || trimmed.length > best.length)) {
                best = trimmed
            }
        }
        return best
    }

    @JvmStatic
    fun parse(transcript: String, knownCategories: List<String>): ParsedVoiceEntry {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) {
            return ParsedVoiceEntry(null, null, "")
        }
        val arabicMatch = arabicAmountPattern.find(trimmed)
        val chineseMatch = if (arabicMatch == null) chineseAmountPattern.find(trimmed) else null
        val amount = when {
            arabicMatch != null -> arabicMatch.groupValues[1].toDoubleOrNull()
            chineseMatch != null -> parseChineseNumber(chineseMatch.groupValues[1])?.toDouble()
            else -> null
        }
        val amountSegment = arabicMatch?.value ?: chineseMatch?.value
        val cleanedNote = if (amountSegment == null) {
            trimmed
        } else {
            trimmed.replace(amountSegment, " ").replace(Regex("""\s+"""), " ").trim()
        }
        return ParsedVoiceEntry(amount, matchCategory(trimmed, knownCategories), cleanedNote)
    }
}
