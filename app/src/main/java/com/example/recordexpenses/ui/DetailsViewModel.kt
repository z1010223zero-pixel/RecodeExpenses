package com.example.recordexpenses.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import java.util.function.Consumer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DetailsViewModel(private val repository: ExpenseRepository) : ViewModel() {

    fun loadMonth(
        year: Int,
        month: Int,
        onLoaded: Consumer<ExpenseRepository.MonthOverview>,
        onError: Consumer<Throwable>
    ) {
        viewModelScope.launch {
            try {
                val overview = withContext(Dispatchers.IO) {
                    val result = repository.getMonthOverview(year, month)
                    Log.d(TAG, "loadMonth: year=" + year
                            + ", month=" + month
                            + ", count=" + result.expenses.size
                            + ", income=" + result.income
                            + ", expense=" + result.expense
                            + ", start=" + result.range.start.time
                            + ", end=" + result.range.end.time)
                    result
                }
                onLoaded.accept(overview)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                onError.accept(error)
            }
        }
    }

    fun loadCategories(type: Int, onLoaded: Consumer<List<Category>>) {
        viewModelScope.launch {
            val categories = withContext(Dispatchers.IO) { repository.getCategoriesByType(type) }
            onLoaded.accept(categories)
        }
    }

    fun updateExpense(expense: Expense, onDone: Runnable) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.updateExpense(expense) }
            onDone.run()
        }
    }

    fun deleteExpense(expense: Expense, onDone: Runnable) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.deleteExpense(expense) }
            onDone.run()
        }
    }

    private companion object {
        const val TAG = "DetailsViewModel"
    }
}
