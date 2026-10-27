package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import java.util.function.Consumer

class MyViewModel(private val repository: ExpenseRepository) : ViewModel() {

    fun loadStats(
        onResult: Consumer<ExpenseRepository.UserStats>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.getUserStats() }) { onResult.accept(it) }
    }
}
