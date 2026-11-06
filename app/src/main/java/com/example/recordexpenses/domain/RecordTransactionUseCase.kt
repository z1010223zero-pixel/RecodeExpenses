package com.example.recordexpenses.domain

import com.example.recordexpenses.model.Expense
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface SaveResult {
    data class Success(val expense: Expense) : SaveResult

    data class Invalid(val message: String) : SaveResult
}

class RecordTransactionUseCase(
    private val store: TransactionStore,
    private val now: () -> Date = { Date() }
) {

    fun execute(draft: TransactionDraft, ledgerId: Long): SaveResult {
        val missing = draft.missingFields()
        val rawAmount = draft.amount
        val exactAmount = if (rawAmount != null) MoneyMath.roundToCents(rawAmount) else null
        val category = draft.category?.trim()
        val occurredAt = draft.occurredAt
        if (missing.isNotEmpty()
            || exactAmount == null || exactAmount <= 0
            || category.isNullOrBlank() || occurredAt == null
        ) {
            return SaveResult.Invalid("请补充：" + missing.joinToString("、"))
        }

        val timestamp = formatTimestamp(now())
        val expense = Expense(
            ledgerId,
            category,
            exactAmount,
            draft.type.dbValue,
            occurredAt,
            draft.note.trim(),
            draft.accountName.trim(),
            draft.source.wireValue,
            STATUS_CONFIRMED,
            timestamp,
            timestamp
        )
        expense.setTags(draft.tags.trim())
        store.insert(expense)
        return SaveResult.Success(expense)
    }

    // 存库的机器格式，固定 Locale 避免非拉丁数字 locale 写出解析不回的时间串。
    private fun formatTimestamp(date: Date): String =
        SimpleDateFormat(TIMESTAMP_PATTERN, Locale.US).format(date)

    private companion object {
        const val STATUS_CONFIRMED = "confirmed"
        const val TIMESTAMP_PATTERN = "yyyy-MM-dd HH:mm:ss"
    }
}
