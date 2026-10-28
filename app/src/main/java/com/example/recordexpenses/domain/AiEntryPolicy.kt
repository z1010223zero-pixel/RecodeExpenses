package com.example.recordexpenses.domain

import org.json.JSONArray
import org.json.JSONObject

/**
 * 大模型自动记账（PRD V2，DraftSource.AI_TEXT）：把任意账单文本交给
 * OpenAI 兼容的 chat/completions 解析成记账草稿。
 * prompt 构造与草稿规整是纯逻辑（JVM 可测）；HTTP 与 JSON 提取涉及
 * org.json（Android 框架类），在运行时执行。
 */
object AiEntryPolicy {

    const val DEFAULT_TIMEOUT_MILLIS = 30_000

    data class AiDraft(
        val type: Int,
        val amount: Double,
        val category: String,
        val note: String
    )

    @JvmStatic
    fun buildPrompt(userText: String, knownCategories: List<String>): String {
        val categoryList = knownCategories.joinToString("、") { it.trim() }
        return "请从下面这段文字中解析出一笔记账，只输出一个 JSON 对象，" +
                "字段：type（支出用 expense、收入用 income）、amount（数字，大于 0）、" +
                "category（从这些分类中选最贴近的一个：" + categoryList +
                "，都不贴切就用空字符串）、note（简短备注，原文关键词）。不要输出其他内容。\n" +
                "文字：" + userText.trim()
    }

    /**
     * 把模型返回的 content 规整为记账草稿：
     * 类型文本映射到 0/1，金额必须 > 0，分类不在已知列表时留空由用户补。
     * 无法规整返回 null。
     */
    @JvmStatic
    fun normalizeDraft(
        typeText: String?,
        amount: Double?,
        categoryText: String?,
        note: String?,
        knownCategories: List<String>
    ): AiDraft? {
        if (amount == null || amount <= 0) {
            return null
        }
        val normalizedType = when (typeText?.trim()?.lowercase()) {
            "income", "收入", "收" -> 1
            "expense", "支出", "支" -> 0
            // 类型无法识别时不默认记支出：收入单据会被记错方向，
            // 返回 null 让调用方提示解析失败，由用户确认后手动记
            else -> return null
        }
        val category = categoryText?.trim().orEmpty()
        val matchedCategory = if (category.isEmpty()) "" else {
            knownCategories.firstOrNull { it.trim() == category }
                ?: knownCategories.firstOrNull { it.trim().contains(category) || category.contains(it.trim()) }
                ?: ""
        }
        return AiDraft(normalizedType, amount, matchedCategory, note?.trim().orEmpty())
    }

    /** 从 chat/completions 响应体提取 choices[0].message.content；结构不符返回 null。 */
    @JvmStatic
    fun extractContent(responseBody: String): String? {
        return try {
            val choices = JSONObject(responseBody).optJSONArray("choices") ?: return null
            val first = choices.optJSONObject(0) ?: return null
            val message = first.optJSONObject("message") ?: return null
            val content = message.optString("content", "").trim()
            content.isEmpty().let { empty -> if (empty) null else content }
        } catch (exception: Exception) {
            null
        }
    }

    /** 从模型 content 中剥出 JSON 草稿（容忍 ```json 围栏与前后说明文字）。 */
    @JvmStatic
    fun extractDraftFromContent(content: String, knownCategories: List<String>): AiDraft? {
        return try {
            val jsonText = findJsonObject(content) ?: return null
            val json = JSONObject(jsonText)
            normalizeDraft(
                json.optString("type", ""),
                if (json.has("amount")) json.optDouble("amount") else null,
                json.optString("category", ""),
                json.optString("note", ""),
                knownCategories
            )
        } catch (exception: Exception) {
            null
        }
    }

    /** 截取第一段平衡的花括号 JSON 文本。 */
    private fun findJsonObject(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) {
            return null
        }
        var depth = 0
        for (i in start until text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return text.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }
}
