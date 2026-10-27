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
        if (missing.isNotEmpty()) {
            return SaveResult.Invalid("请补充：" + missing.joinToString("、"))
        }

        val timestamp = formatTimestamp(now())
        val expense = Expense(
            ledgerId,
            draft.category!!.trim(),
            draft.amount!!,
            draft.type.dbValue,
            draft.occurredAt!!,
            draft.note.trim(),
            "",
            draft.source.wireValue,
            STATUS_CONFIRMED,
            timestamp,
            timestamp
        )
        store.insert(expense)
        return SaveResult.Success(expense)
    }

    private fun formatTimestamp(date: Date): String =
        SimpleDateFormat(TIMESTAMP_PATTERN, Locale.getDefault()).format(date)

    private companion object {
        const val STATUS_CONFIRMED = "confirmed"
        const val TIMESTAMP_PATTERN = "yyyy-MM-dd HH:mm:ss"
    }
}
