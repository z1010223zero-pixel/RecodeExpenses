package com.example.recordexpenses.domain

/**
 * 自动分类推荐（PRD V1.5「自动分类学习」的轻量规则版，无 ML 依赖）：
 * 基于当前账本与类型下的历史「备注 → 分类」记录，给出备注对应的推荐分类。
 * 纯 JVM 逻辑便于单元测试。
 */
object CategoryLearningPolicy {

    /** 参与包含匹配的最短历史备注长度，避免单字误匹配。 */
    private const val MIN_KEYWORD_LENGTH = 2

    data class HistoryEntry(val note: String, val category: String)

    /**
     * @param history 历史记录，须按时间倒序（最近优先）；可含空备注，内部忽略
     * @return 推荐分类名；无依据时返回 null
     */
    fun recommendCategory(note: String?, history: List<HistoryEntry>): String? {
        val trimmed = note?.trim().orEmpty()
        if (trimmed.isEmpty() || history.isEmpty()) {
            return null
        }
        // 规则一：备注完全相同的历史里，最常用的分类
        val exactWinner = history.asSequence()
            .filter { it.note.trim() == trimmed }
            .filter { it.category.isNotBlank() }
            .groupingBy { it.category }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        if (exactWinner != null) {
            return exactWinner
        }
        // 规则二：双向包含（输入含历史关键词，或历史含输入），最近优先
        for (entry in history) {
            val keyword = entry.note.trim()
            if (keyword.length < MIN_KEYWORD_LENGTH || entry.category.isBlank()) {
                continue
            }
            if (trimmed.contains(keyword) || keyword.contains(trimmed)) {
                return entry.category
            }
        }
        return null
    }
}
