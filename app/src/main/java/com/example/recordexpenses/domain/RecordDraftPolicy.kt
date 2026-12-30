package com.example.recordexpenses.domain

/**
 * 记账页草稿安全与分类型隔离策略（纯领域逻辑，便于 JVM 回归测试与旋转状态持久化）：
 * 1. 同类型重选为严格 no-op，所有草稿字段（含金额、备注、分类、标签、票据、支付账户、记账日期）保持不变；
 * 2. 切换不同类型时按类型（支出/收入/转账）独立保存与恢复完整草稿，严禁跨类型串联标签、附件、账户或日期；
 * 3. 统一判定脏草稿（金额 > 0、备注/标签非空或已选票据），用于退出前确认、保存并退出时保护其他类型草稿、以及支付通知预填保护；
 * 4. 提供无第三方依赖、对换行/特殊字符 100% 无损的 v2 序列化编解码，支撑屏幕旋转恢复。
 */
object RecordDraftPolicy {

    const val TYPE_EXPENSE = 0
    const val TYPE_INCOME = 1
    const val TYPE_TRANSFER = 2

    private const val STORE_FORMAT_V2 = "v2"

    data class TypeDraft(
        val amountText: String = "0",
        val noteText: String = "",
        val tagsText: String = "",
        val receiptUris: List<String> = emptyList(),
        val categoryName: String? = null,
        val categoryLabel: String = "",
        val targetLedgerId: Long = -1L,
        val panelVisible: Boolean = false,
        val accountIndex: Int = 0,
        val dateMillis: Long = -1L
    )

    data class SwitchResult(
        val changed: Boolean,
        val activeType: Int,
        val activeDraft: TypeDraft,
        val storedDrafts: Map<Int, TypeDraft>
    )

    sealed class SaveExitOutcome {
        object ExitImmediately : SaveExitOutcome()
        data class PromptOtherDirtyDraft(
            val otherType: Int,
            val remainingStoredDrafts: Map<Int, TypeDraft>
        ) : SaveExitOutcome()
    }

    /**
     * 账单已成功入库但票据持久化失败时的重建安全重试状态（仅依赖已落库 expenseId，支持跨旋转/进程重建恢复，绝不重复入账）。
     */
    data class PendingReceiptRetry(
        val expenseId: Long,
        val uris: List<String>,
        val successMessage: String,
        val finishAfterSave: Boolean
    )

    fun emptyDraft(
        type: Int,
        transferDefaultLabel: String = "",
        defaultDateMillis: Long = -1L
    ): TypeDraft {
        return if (type == TYPE_TRANSFER) {
            TypeDraft(
                categoryLabel = transferDefaultLabel,
                panelVisible = true,
                accountIndex = 0,
                dateMillis = defaultDateMillis
            )
        } else {
            TypeDraft(
                accountIndex = 0,
                dateMillis = defaultDateMillis
            )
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
        return hasPositiveAmount(draft.amountText) || AmountExpression.hasOperator(draft.amountText) ||
                draft.noteText.isNotBlank() ||
                draft.tagsText.isNotBlank() ||
                draft.receiptUris.isNotEmpty()
    }

    /** 返回其他收支类型中第一个存在未保存脏草稿的类型编号（按支出→收入→转账顺序），无则返回 null。 */
    fun firstOtherDirtyDraftType(
        currentType: Int,
        storedDrafts: Map<Int, TypeDraft>
    ): Int? {
        return storedDrafts.entries
            .asSequence()
            .filter { (type, draft) -> type != currentType && isDirty(draft) }
            .map { it.key }
            .sorted()
            .firstOrNull()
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
        return firstOtherDirtyDraftType(currentType, storedDrafts) != null
    }

    /**
     * 保存当前类型并准备退出时的草稿保护判定：
     * - 移除当前已保存类型的缓存；
     * - 若其他类型仍存在未保存的脏草稿，禁止静默退出，返回 [SaveExitOutcome.PromptOtherDirtyDraft]；
     * - 否则返回 [SaveExitOutcome.ExitImmediately]。
     */
    fun evaluateSaveAndExit(
        savedType: Int,
        storedDrafts: Map<Int, TypeDraft>
    ): SaveExitOutcome {
        val remaining = storedDrafts - savedType
        val otherDirty = firstOtherDirtyDraftType(savedType, remaining)
        return if (otherDirty != null) {
            SaveExitOutcome.PromptOtherDirtyDraft(otherDirty, remaining)
        } else {
            SaveExitOutcome.ExitImmediately
        }
    }

    /**
     * 执行收支类型切换：
     * - [targetType] == [currentType]：严格 no-op，返回 [SwitchResult.changed] = false，不改动任何字段；
     * - [targetType] != [currentType]：若 [preserveCurrentDraft] 为 true，则把当前草稿存入 [storedDrafts]，
     *   然后恢复目标类型的独立草稿（无记录时返回干净的默认草稿，杜绝跨类型串标签/附件/账户/日期）。
     */
    fun switchType(
        currentType: Int,
        targetType: Int,
        currentDraft: TypeDraft,
        storedDrafts: Map<Int, TypeDraft>,
        transferDefaultLabel: String = "",
        defaultDateMillis: Long = -1L,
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
            nextStore.remove(targetType) ?: emptyDraft(targetType, transferDefaultLabel, defaultDateMillis)
        } else {
            nextStore.remove(targetType)
            emptyDraft(targetType, transferDefaultLabel, defaultDateMillis)
        }
        return SwitchResult(
            changed = true,
            activeType = targetType,
            activeDraft = nextDraft,
            storedDrafts = nextStore
        )
    }

    /**
     * 长度前缀无损编码（v2），用于 onSaveInstanceState 跨旋转保存各类型独立草稿（含账户与日期）。
     */
    fun encodeDraftStore(storedDrafts: Map<Int, TypeDraft>): String {
        if (storedDrafts.isEmpty()) {
            return ""
        }
        val sb = StringBuilder()
        appendToken(sb, STORE_FORMAT_V2)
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
            appendToken(sb, draft.accountIndex.toString())
            appendToken(sb, draft.dateMillis.toString())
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
        val firstToken = reader.next() ?: return emptyMap()
        val isV2 = firstToken == STORE_FORMAT_V2
        val count = if (isV2) {
            reader.next()?.toIntOrNull() ?: return emptyMap()
        } else {
            firstToken.toIntOrNull() ?: return emptyMap()
        }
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
            val accountIndex = if (isV2) {
                reader.next()?.toIntOrNull() ?: return emptyMap()
            } else {
                0
            }
            val dateMillis = if (isV2) {
                reader.next()?.toLongOrNull() ?: return emptyMap()
            } else {
                -1L
            }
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
                panelVisible = panelVisible,
                accountIndex = accountIndex,
                dateMillis = dateMillis
            )
        }
        return result
    }

    /** 分类异步查询代次凭证（Issue #34）：关联请求类型与递增代次，屏蔽乱序迟到回调。 */
    data class CategoryLoadRequest(
        val generation: Long,
        val type: Int
    )

    data class CategoryLoadOutcome<T>(
        val applied: Boolean,
        val categories: List<T>,
        val selectedCategory: T?,
        val selectedCategoryLabel: String,
        val pendingCategoryName: String?
    )

    /**
     * 分类异步加载与恢复协调器：
     * 快速切类型（如 支出→收入→支出）时，仅接受匹配当前类型且代次最新的列表回调；
     * 迟到的旧类型回调直接丢弃，既不覆盖当前列表，也不清除待恢复的分类名。
     */
    class CategoryLoadCoordinator {
        private var generation: Long = 0L

        fun currentGeneration(): Long = generation

        fun nextRequest(type: Int): CategoryLoadRequest {
            generation++
            return CategoryLoadRequest(generation = generation, type = type)
        }

        fun invalidate() {
            generation++
        }

        fun <T> onLoaded(
            request: CategoryLoadRequest,
            activeType: Int,
            loaded: List<T>,
            currentCategories: List<T>,
            currentSelected: T?,
            currentLabel: String,
            pendingCategoryName: String?,
            nameOf: (T) -> String
        ): CategoryLoadOutcome<T> {
            if (request.generation != generation || request.type != activeType) {
                return CategoryLoadOutcome(
                    applied = false,
                    categories = currentCategories,
                    selectedCategory = currentSelected,
                    selectedCategoryLabel = currentLabel,
                    pendingCategoryName = pendingCategoryName
                )
            }
            val matched = if (pendingCategoryName != null) {
                loaded.firstOrNull { nameOf(it) == pendingCategoryName }
            } else if (currentSelected != null) {
                // 校验当前已选分类必须归属于最新到达的活动类型列表，杜绝旧类型残留分类污染
                val currentName = nameOf(currentSelected)
                loaded.firstOrNull { nameOf(it) == currentName }
            } else {
                null
            }
            val nextLabel = when {
                matched != null && currentLabel.isEmpty() -> nameOf(matched)
                matched == null && currentSelected != null -> ""
                else -> currentLabel
            }
            return CategoryLoadOutcome(
                applied = true,
                categories = loaded,
                selectedCategory = matched,
                selectedCategoryLabel = nextLabel,
                pendingCategoryName = null
            )
        }
    }

    /** 旋转保存实例状态时，若异步查询尚未完成则保留 pending 分类名/转入账本 ID，避免重建后丢失待恢复项。 */
    fun effectiveCategoryNameForInstanceState(selectedName: String?, pendingName: String?): String? =
        selectedName ?: pendingName

    fun effectiveTargetLedgerIdForInstanceState(selectedId: Long?, pendingId: Long): Long =
        selectedId ?: pendingId

    /** 校验某分类项严格归属于当前活动类型且存在于当前已加载列表中（用于点击与保存前双层守卫）。 */
    fun isCategoryOwnedByActiveType(
        categoryType: Int,
        categoryName: String,
        activeType: Int,
        loadedNames: Collection<String>
    ): Boolean = activeType != TYPE_TRANSFER && categoryType == activeType && loadedNames.contains(categoryName)

    /**
     * 票据持久化与重试状态机（Issue #35）：
     * 账单入库后立即持有原 expenseId（含首次写入与每次重试进行中窗口），
     * 直到票据写入成功或用户明确跳过前绝不清空，避免旋转/进程重建后误触保存导致重复入账。
     */
    data class ReceiptSaveSession(
        val pending: PendingReceiptRetry? = null,
        val inFlight: Boolean = false
    ) {
        val showRetryDialog: Boolean
            get() = pending != null && !inFlight

        fun canSubmitNewExpense(): Boolean = pending == null

        fun beginFirstWrite(
            expenseId: Long,
            uris: List<String>,
            successMessage: String,
            finishAfterSave: Boolean
        ): ReceiptSaveSession {
            if (expenseId <= 0L || uris.isEmpty()) return this
            return ReceiptSaveSession(
                pending = PendingReceiptRetry(
                    expenseId = expenseId,
                    uris = ArrayList(uris),
                    successMessage = successMessage,
                    finishAfterSave = finishAfterSave
                ),
                inFlight = true
            )
        }

        fun beginRetry(): ReceiptSaveSession {
            val current = pending ?: return this
            return ReceiptSaveSession(pending = current, inFlight = true)
        }

        fun onWriteFailed(): ReceiptSaveSession {
            val current = pending ?: return ReceiptSaveSession()
            return ReceiptSaveSession(pending = current, inFlight = false)
        }

        fun onWriteSucceeded(): ReceiptSaveSession = ReceiptSaveSession()

        fun onSkip(): ReceiptSaveSession = ReceiptSaveSession()

        fun saveToBundleString(): String = encodePendingReceiptRetry(pending)

        companion object {
            fun restoreFromBundleString(encoded: String?): ReceiptSaveSession {
                val restored = decodePendingReceiptRetry(encoded)
                return ReceiptSaveSession(pending = restored, inFlight = false)
            }
        }
    }

    /** 无损编码待重试票据状态，用于 onSaveInstanceState 跨旋转/进程重建恢复原 expenseId 重试。 */
    fun encodePendingReceiptRetry(retry: PendingReceiptRetry?): String {
        if (retry == null || retry.expenseId <= 0L || retry.uris.isEmpty()) {
            return ""
        }
        val sb = StringBuilder()
        appendToken(sb, retry.expenseId.toString())
        appendToken(sb, retry.successMessage)
        appendToken(sb, if (retry.finishAfterSave) "1" else "0")
        appendToken(sb, retry.uris.size.toString())
        for (uri in retry.uris) {
            appendToken(sb, uri)
        }
        return sb.toString()
    }

    fun decodePendingReceiptRetry(encoded: String?): PendingReceiptRetry? {
        if (encoded.isNullOrEmpty()) {
            return null
        }
        val reader = TokenReader(encoded)
        val expenseId = reader.next()?.toLongOrNull() ?: return null
        if (expenseId <= 0L) return null
        val successMessage = reader.next() ?: return null
        val finishAfterSave = reader.next() == "1"
        val uriCount = reader.next()?.toIntOrNull() ?: return null
        if (uriCount <= 0 || uriCount > 32) return null
        val uris = ArrayList<String>(uriCount)
        repeat(uriCount) {
            uris.add(reader.next() ?: return null)
        }
        return PendingReceiptRetry(
            expenseId = expenseId,
            uris = uris,
            successMessage = successMessage,
            finishAfterSave = finishAfterSave
        )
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
