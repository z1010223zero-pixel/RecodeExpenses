package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.AppContainer

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val viewModel: ViewModel = when {
            modelClass.isAssignableFrom(RecordViewModel::class.java) ->
                RecordViewModel(container.expenseRepository, container.recordTransactionUseCase)

            modelClass.isAssignableFrom(DetailsViewModel::class.java) ->
                DetailsViewModel(container.expenseRepository)

            modelClass.isAssignableFrom(ChartsViewModel::class.java) ->
                ChartsViewModel(container.expenseRepository)

            modelClass.isAssignableFrom(DiscoverViewModel::class.java) ->
                DiscoverViewModel(container.journalRepository)

            else -> throw IllegalArgumentException("Unknown ViewModel class: " + modelClass.name)
        }
        @Suppress("UNCHECKED_CAST")
        return viewModel as T
    }
}
