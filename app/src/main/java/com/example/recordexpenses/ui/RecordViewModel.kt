package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.domain.RecordTransactionUseCase
import com.example.recordexpenses.domain.SaveResult
import com.example.recordexpenses.domain.TransactionDraft
import com.example.recordexpenses.model.Category
import java.util.Date
import java.util.function.Consumer

class RecordViewModel(
    private val repository: ExpenseRepository,
    private val recordTransaction: RecordTransactionUseCase
) : ViewModel() {

    fun loadCategories(
        type: Int,
        onLoaded: Consumer<List<Category>>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.getCategoriesByType(type) }) { onLoaded.accept(it) }
    }

    fun save(
        type: Int,
        amount: Double,
        categoryName: String,
        note: String,
        onResult: Consumer<SaveResult>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val ledgerId = repository.resolveActiveLedgerId()
            val draft = TransactionDraft.manual(type, amount, categoryName, Date(), note)
            recordTransaction.execute(draft, ledgerId)
        }) { onResult.accept(it) }
    }
}
