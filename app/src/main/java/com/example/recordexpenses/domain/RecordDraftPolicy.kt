package com.example.recordexpenses.domain

/**
 * 记账页草稿安全与分类型隔离策略（纯领域逻辑，便于 JVM 回归测试与旋转状态持久化）：
 * 1. 同类型重选为严格 no-op，所有草稿字段保持不变；
 * 2. 切换不同类型时按类型（支出/收入/转账）独立保存与恢复草稿，严禁跨类型串联标签或票据附件；
 * 3. 统一判定脏草稿（金额 > 0、备注/标签非空或已选票据），用于退出前确认与支付通知预填保护；
 * 4. 提供无第三方依赖、对换行/特殊字符 100% 无损的序列化编解码，支撑屏幕旋转恢复。
 */
object RecordDraftPolicy {

    const val TYPE_EXPENSE = 0
    const val TYPE_INCOME = 1
    const val TYPE_TRANSFER = 2

    data class TypeDraft(
        val amountText: String = "0",
        val noteText: String = "",
        val tagsText: String = "",
        val receiptUris: List<String> = emptyList(),
        val categoryName: String? = null,
        val categoryLabel: String = "",
        val targetLedgerId: Long = -1L,
        val panelVisible: Boolean = false
    )

    data class SwitchResult(
        val changed: Boolean,
        val activeType: Int,
        val activeDraft: TypeDraft,
        val storedDrafts: Map<Int, TypeDraft>
    )

    fun emptyDraft(type: Int, transferDefaultLabel: String = ""): TypeDraft {
        return if (type == TYPE_TRANSFER) {
            TypeDraft(
                categoryLabel = transferDefaultLabel,
                panelVisible = true
            )
        } else {
            TypeDraft()
        }
    }

    /** 判断金额文本是否代表大于 0 的有效已输入金额（"0" / "0." / "0.00" / "" 均不视为脏输入）。 */
    fun hasPositiveAmount(amountText: String): Boolean {
        val trimmed = amountText.trim()
        if (trimmed.isEmpty() || trimmed == "0" || trimmed == "0.") {
            return false
        }
        val parsed = trimmed.toDoubleOrNull()
        return parsed != null && parsed > 0.0
    }

    /** 判断单个类型草稿是否包含尚未保存的用户输入。 */
    fun isDirty(draft: TypeDraft): Boolean {
        return hasPositiveAmount(draft.amountText) ||
                draft.noteText.isNotBlank() ||
                draft.tagsText.isNotBlank() ||
                draft.receiptUris.isNotEmpty()
    }

    /** 判断当前活动草稿或任意已暂存的其他类型草稿中是否存在未保存内容。 */
    fun hasAnyDirtyDraft(
        currentType: Int,
        currentDraft: TypeDraft,
        storedDrafts: Map<Int, TypeDraft>
    ): Boolean {
        if (isDirty(currentDraft)) {
            return true
        }
        return storedDrafts.any { (type, draft) -> type != currentType && isDirty(draft) }
    }

    /**
     * 执行收支类型切换：
     * - [targetType] == [currentType]：严格 no-op，返回 [SwitchResult.changed] = false，不改动任何字段；
     * - [targetType] != [currentType]：若 [preserveCurrentDraft] 为 true，则把当前草稿存入 [storedDrafts]，
     *   然后恢复目标类型的独立草稿（无记录时返回干净的默认草稿，杜绝跨类型串标签/附件）。
     */
    fun switchType(
        currentType: Int,
        targetType: Int,
        currentDraft: TypeDraft,
        storedDrafts: Map<Int, TypeDraft>,
        transferDefaultLabel: String = "",
        preserveCurrentDraft: Boolean = true,
        restoreTargetDraft: Boolean = true
    ): SwitchResult {
        if (targetType == currentType && preserveCurrentDraft && restoreTargetDraft) {
            return SwitchResult(
                changed = false,
                activeType = currentType,
                activeDraft = currentDraft,
                storedDrafts = storedDrafts
            )
        }
        val nextStore = storedDrafts.toMutableMap()
        if (preserveCurrentDraft && targetType != currentType) {
            nextStore[currentType] = currentDraft
        }
        val nextDraft = if (restoreTargetDraft) {
            nextStore.remove(targetType) ?: emptyDraft(targetType, transferDefaultLabel)
        } else {
            nextStore.remove(targetType)
            emptyDraft(targetType, transferDefaultLabel)
        }
        return SwitchResult(
            changed = true,
            activeType = targetType,
            activeDraft = nextDraft,
            storedDrafts = nextStore
        )
    }

    /**
     * 长度前缀无损编码，用于 onSaveInstanceState 跨旋转保存各类型独立草稿。
     * 格式：<count>;(<type>:<amount>:<note>:<tags>:<catName>:<catLabel>:<ledgerId>:<panel>:<uriCount>:<uri0>...)
     */
    fun encodeDraftStore(storedDrafts: Map<Int, TypeDraft>): String {
        if (storedDrafts.isEmpty()) {
            return ""
        }
        val sb = StringBuilder()
        appendToken(sb, storedDrafts.size.toString())
        for ((type, draft) in storedDrafts.entries.sortedBy { it.key }) {
            appendToken(sb, type.toString())
            appendToken(sb, draft.amountText)
            appendToken(sb, draft.noteText)
            appendToken(sb, draft.tagsText)
            appendToken(sb, draft.categoryName ?: NULL_SENTINEL)
            appendToken(sb, draft.categoryLabel)
            appendToken(sb, draft.targetLedgerId.toString())
            appendToken(sb, if (draft.panelVisible) "1" else "0")
            appendToken(sb, draft.receiptUris.size.toString())
            for (uri in draft.receiptUris) {
                appendToken(sb, uri)
            }
        }
        return sb.toString()
    }

    fun decodeDraftStore(encoded: String?): Map<Int, TypeDraft> {
        if (encoded.isNullOrEmpty()) {
            return emptyMap()
        }
        val reader = TokenReader(encoded)
        val count = reader.next()?.toIntOrNull() ?: return emptyMap()
        if (count <= 0 || count > 16) {
            return emptyMap()
        }
        val result = LinkedHashMap<Int, TypeDraft>()
        repeat(count) {
            val type = reader.next()?.toIntOrNull() ?: return emptyMap()
            val amountText = reader.next() ?: return emptyMap()
            val noteText = reader.next() ?: return emptyMap()
            val tagsText = reader.next() ?: return emptyMap()
            val rawCatName = reader.next() ?: return emptyMap()
            val categoryLabel = reader.next() ?: return emptyMap()
            val targetLedgerId = reader.next()?.toLongOrNull() ?: -1L
            val panelVisible = reader.next() == "1"
            val uriCount = reader.next()?.toIntOrNull() ?: return emptyMap()
            if (uriCount < 0 || uriCount > 32) {
                return emptyMap()
            }
            val uris = ArrayList<String>(uriCount)
            repeat(uriCount) {
                uris.add(reader.next() ?: return emptyMap())
            }
            result[type] = TypeDraft(
                amountText = amountText,
                noteText = noteText,
                tagsText = tagsText,
                receiptUris = uris,
                categoryName = if (rawCatName == NULL_SENTINEL) null else rawCatName,
                categoryLabel = categoryLabel,
                targetLedgerId = targetLedgerId,
                panelVisible = panelVisible
            )
        }
        return result
    }

    private const val NULL_SENTINEL = "\u0000NULL"

    private fun appendToken(sb: StringBuilder, value: String) {
        sb.append(value.length).append(':').append(value)
    }

    private class TokenReader(private val raw: String) {
        private var pos = 0

        fun next(): String? {
            if (pos >= raw.length) {
                return null
            }
            val colon = raw.indexOf(':', pos)
            if (colon < 0) {
                return null
            }
            val len = raw.substring(pos, colon).toIntOrNull() ?: return null
            val start = colon + 1
            val end = start + len
            if (len < 0 || end > raw.length) {
                return null
            }
            pos = end
            return raw.substring(start, end)
        }
    }
}
