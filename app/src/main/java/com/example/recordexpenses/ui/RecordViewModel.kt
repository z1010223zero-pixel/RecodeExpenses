package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.domain.RecordTransactionUseCase
import com.example.recordexpenses.domain.SaveResult
import com.example.recordexpenses.domain.TransactionDraft
import com.example.recordexpenses.model.Category
import java.util.Date
import java.util.function.Consumer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RecordViewModel(
    private val repository: ExpenseRepository,
    private val recordTransaction: RecordTransactionUseCase
) : ViewModel() {

    fun loadCategories(type: Int, onLoaded: Consumer<List<Category>>) {
        viewModelScope.launch {
            val categories = withContext(Dispatchers.IO) { repository.getCategoriesByType(type) }
            onLoaded.accept(categories)
        }
    }

    fun save(
        type: Int,
        amount: Double,
        categoryName: String,
        note: String,
        onResult: Consumer<SaveResult>,
        onError: Consumer<Throwable>
    ) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val ledgerId = repository.resolveActiveLedgerId()
                    val draft = TransactionDraft.manual(type, amount, categoryName, Date(), note)
                    recordTransaction.execute(draft, ledgerId)
                }
                onResult.accept(result)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                onError.accept(error)
            }
        }
    }
}
