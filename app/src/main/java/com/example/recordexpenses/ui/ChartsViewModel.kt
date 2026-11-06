package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import java.util.function.Consumer

class ChartsViewModel(private val repository: ExpenseRepository) : ViewModel() {

    fun loadChart(
        type: Int,
        period: Int,
        onLoaded: Consumer<ExpenseRepository.ChartData>,
        onError: Consumer<Throwable>
    ) {
        loadChart(type, period, 0, onLoaded, onError)
    }

    fun loadChart(
        type: Int,
        period: Int,
        offset: Int,
        onLoaded: Consumer<ExpenseRepository.ChartData>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.getChartData(type, period, offset) }) { onLoaded.accept(it) }
    }
}
