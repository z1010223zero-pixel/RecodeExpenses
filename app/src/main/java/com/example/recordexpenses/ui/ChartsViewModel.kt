package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recordexpenses.ExpenseRepository
import java.util.function.Consumer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChartsViewModel(private val repository: ExpenseRepository) : ViewModel() {

    fun loadChart(type: Int, period: Int, onLoaded: Consumer<ExpenseRepository.ChartData>) {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { repository.getChartData(type, period) }
            onLoaded.accept(data)
        }
    }
}
