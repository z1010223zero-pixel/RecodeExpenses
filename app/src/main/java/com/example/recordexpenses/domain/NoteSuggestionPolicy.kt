package com.example.recordexpenses.domain

/** 纯领域策略：基于历史账单备注频率与最近使用时间生成常用备注建议（零数据库迁移）。 */
object NoteSuggestionPolicy {
    const val DEFAULT_LIMIT = 5
    const val MAX_NOTE_LENGTH = 24

    data class NoteStat(
        val note: String,
        val category: String,
        val useCount: Int,
        val lastUsedAt: Long
    )

    private class AggregatedNote(var useCount: Int, var lastUsedAt: Long)

    fun suggest(
        stats: List<NoteStat>,
        selectedCategory: String?,
        query: String = "",
        hiddenNotes: Set<String> = emptySet(),
        limit: Int = DEFAULT_LIMIT
    ): List<String> {
        if (limit <= 0 || stats.isEmpty()) return emptyList()
        val normalizedHidden = hiddenNotes.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val targetCategory = selectedCategory?.trim().orEmpty()

        val categoryAgg = linkedMapOf<String, AggregatedNote>()
        val globalAgg = linkedMapOf<String, AggregatedNote>()

        for (raw in stats) {
            val clean = raw.note.trim()
            if (clean.isEmpty() || clean.length > MAX_NOTE_LENGTH || clean in normalizedHidden) continue
            val count = raw.useCount.coerceAtLeast(1)
            merge(globalAgg, clean, count, raw.lastUsedAt)
            if (targetCategory.isNotEmpty() && raw.category.trim() == targetCategory) {
                merge(categoryAgg, clean, count, raw.lastUsedAt)
            }
        }

        val comparator = compareByDescending<Map.Entry<String, AggregatedNote>> { it.value.useCount }
            .thenByDescending { it.value.lastUsedAt }
            .thenBy { it.key }

        val ordered = LinkedHashSet<String>()
        categoryAgg.entries.sortedWith(comparator).forEach { ordered.add(it.key) }
        globalAgg.entries.sortedWith(comparator).forEach { ordered.add(it.key) }

        val trimmedQuery = query.trim()
        val candidates = if (trimmedQuery.isEmpty()) {
            ordered.toList()
        } else {
            val prefixMatches = mutableListOf<String>()
            val substringMatches = mutableListOf<String>()
            for (note in ordered) {
                if (note.equals(trimmedQuery, ignoreCase = true)) continue
                if (note.startsWith(trimmedQuery, ignoreCase = true)) {
                    prefixMatches.add(note)
                } else if (note.contains(trimmedQuery, ignoreCase = true)) {
                    substringMatches.add(note)
                }
            }
            prefixMatches + substringMatches
        }

        return candidates.take(limit)
    }

    private fun merge(target: MutableMap<String, AggregatedNote>, note: String, count: Int, lastUsedAt: Long) {
        val existing = target[note]
        if (existing == null) {
            target[note] = AggregatedNote(count, lastUsedAt)
        } else {
            existing.useCount += count
            if (lastUsedAt > existing.lastUsedAt) {
                existing.lastUsedAt = lastUsedAt
            }
        }
    }
}
