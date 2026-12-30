package com.example.recordexpenses.domain

import com.example.recordexpenses.model.Expense
import java.math.BigDecimal

internal data class RepeatEntry(
    val ledgerId: Long,
    val type: Int,
    val amount: String,
    val category: String,
    val account: String,
    val note: String,
    val tags: String
) {
    companion object {
        fun from(row: Expense, activeLedger: Long): RepeatEntry? {
            if (activeLedger <= 0 || row.ledgerId != activeLedger || row.amountCents <= 0) return null
            if (row.type != RecordDraftPolicy.TYPE_EXPENSE && row.type != RecordDraftPolicy.TYPE_INCOME) return null
            return RepeatEntry(activeLedger, row.type,
                BigDecimal.valueOf(row.amountCents, 2).stripTrailingZeros().toPlainString(),
                row.category.orEmpty(), row.accountName.orEmpty(), row.note.orEmpty(), row.tags.orEmpty())
        }
    }
}
