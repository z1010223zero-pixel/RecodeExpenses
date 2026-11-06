package com.example.recordexpenses.domain

import java.util.Date

enum class DraftSource(val wireValue: String) {
    MANUAL("manual"),
    AI_TEXT("ai_text"),
    VOICE("voice"),
    IMAGE_OCR("image")
}

enum class TransactionType(val dbValue: Int) {
    EXPENSE(0),
    INCOME(1),
    TRANSFER(2);

    companion object {
        @JvmStatic
        fun fromDbValue(value: Int): TransactionType = when (value) {
            1 -> INCOME
            2 -> TRANSFER
            else -> EXPENSE
        }
    }
}

/**
 * 所有记账入口（手动 / AI / 语音 / 票据识别）的统一草稿。
 * 解析阶段允许字段为空，写入前由 RecordTransactionUseCase 统一校验并按「分」定点化规整金额。
 */
data class TransactionDraft(
    val source: DraftSource,
    val type: TransactionType,
    val amount: Double? = null,
    val category: String? = null,
    val occurredAt: Date? = null,
    val note: String = "",
    val tags: String = "",
    val accountName: String = "",
    val rawInput: String = "",
    val confidence: Double? = null
) {

    fun missingFields(): List<String> = buildList {
        if (amount == null || amount <= 0) add("金额")
        if (category.isNullOrBlank()) add("分类")
        if (occurredAt == null) add("时间")
    }

    companion object {
        @JvmStatic
        @JvmOverloads
        fun manual(
            type: Int,
            amount: Double,
            category: String,
            occurredAt: Date,
            note: String?,
            tags: String? = null,
            accountName: String? = null
        ): TransactionDraft = TransactionDraft(
            source = DraftSource.MANUAL,
            type = TransactionType.fromDbValue(type),
            amount = MoneyMath.roundToCents(amount),
            category = category,
            occurredAt = occurredAt,
            note = note.orEmpty(),
            tags = tags.orEmpty(),
            accountName = accountName.orEmpty()
        )
    }
}
