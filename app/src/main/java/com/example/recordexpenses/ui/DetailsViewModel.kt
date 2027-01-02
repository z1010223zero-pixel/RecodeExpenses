package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import java.util.function.Consumer

class DetailsViewModel(private val repository: ExpenseRepository) : ViewModel() {
    fun loadAccountNames(ledgerId: Long, loaded: (List<String>) -> Unit) {
        launchIo(Consumer { android.util.Log.w("Details", "Account choices unavailable", it) },
            { repository.getAccountNames(ledgerId) }) { loaded(it) }
    }

    fun loadFrequentNotes(
        ledgerId: Long,
        type: Int,
        loaded: (List<com.example.recordexpenses.domain.NoteSuggestionPolicy.NoteStat>) -> Unit
    ) {
        launchIo(Consumer { android.util.Log.w("Details", "Frequent notes unavailable", it) }, {
            repository.frequentNotes(ledgerId, type, 120).map {
                com.example.recordexpenses.domain.NoteSuggestionPolicy.NoteStat(
                    it.note.orEmpty(),
                    it.category.orEmpty(),
                    it.useCount,
                    it.lastUsedAt
                )
            }
        }) { loaded(it) }
    }

    fun loadMonth(
        year: Int,
        month: Int,
        onLoaded: Consumer<ExpenseRepository.MonthOverview>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.getMonthOverview(year, month) }) { onLoaded.accept(it) }
    }

    fun switchLedger(ledgerId: Long, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.setActiveLedger(ledgerId) }) { onDone.run() }
    }

    fun saveMonthlyBudget(ledgerId: Long, budget: Double, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.setMonthlyBudget(ledgerId, budget) }) { onDone.run() }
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

    /** 账单票据图片（P5-4）：明细详情弹窗展示。 */
    fun loadReceipts(expenseId: Long, onLoaded: Consumer<List<com.example.recordexpenses.model.ExpenseImage>>,
                     onError: Consumer<Throwable>) {
        launchIo(onError, { repository.listExpenseImages(expenseId) }) { onLoaded.accept(it) }
    }

    /** 首页全局跨月搜索：按当前账本加载全部账单（按时间倒序）。 */
    fun loadAllExpenses(
        ledgerId: Long,
        onLoaded: Consumer<List<Expense>>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            repository.getExpensesForLedger(ledgerId)
                .sortedByDescending { e -> e.date?.time ?: 0L }
        }) { onLoaded.accept(it) }
    }
}
