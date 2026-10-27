package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import java.util.function.Consumer

class DetailsViewModel(private val repository: ExpenseRepository) : ViewModel() {

    fun loadMonth(
        year: Int,
        month: Int,
        onLoaded: Consumer<ExpenseRepository.MonthOverview>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.getMonthOverview(year, month) }) { onLoaded.accept(it) }
    }

    fun loadCategories(
        type: Int,
        onLoaded: Consumer<List<Category>>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.getCategoriesByType(type) }) { onLoaded.accept(it) }
    }

    fun updateExpense(expense: Expense, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.updateExpense(expense) }) { onDone.run() }
    }

    fun deleteExpense(expense: Expense, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.deleteExpense(expense) }) { onDone.run() }
    }
}
