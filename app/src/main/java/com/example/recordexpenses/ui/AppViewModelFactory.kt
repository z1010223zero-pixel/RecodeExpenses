package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.recordexpenses.AppContainer

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        if (modelClass == SettingsViewModel::class.java) {
            return modelClass.cast(SettingsViewModel(container.appContext, container.dataTransferManager,
                container.expenseRepository, extras.createSavedStateHandle()))!!
        }
        return create(modelClass)
    }

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val viewModel: ViewModel = when {
            modelClass.isAssignableFrom(RecordViewModel::class.java) ->
                RecordViewModel(container.expenseRepository, container.recordTransactionUseCase)

            modelClass.isAssignableFrom(DetailsViewModel::class.java) ->
                DetailsViewModel(container.expenseRepository)

            modelClass.isAssignableFrom(ChartsViewModel::class.java) ->
                ChartsViewModel(container.expenseRepository)

            modelClass.isAssignableFrom(DiscoverViewModel::class.java) ->
                DiscoverViewModel(container.journalRepository, container.expenseRepository)

            modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                SettingsViewModel(container.appContext, container.dataTransferManager,
                        container.expenseRepository)

            modelClass.isAssignableFrom(BillViewModel::class.java) ->
                BillViewModel(container.expenseRepository)

            modelClass.isAssignableFrom(MyViewModel::class.java) ->
                MyViewModel(container.expenseRepository)

            modelClass.isAssignableFrom(LedgerManagementViewModel::class.java) ->
                LedgerManagementViewModel(container.expenseRepository.ledgerRepository)

            modelClass.isAssignableFrom(CategoryManagementViewModel::class.java) ->
                CategoryManagementViewModel(container.expenseRepository.categoryRepository)

            modelClass.isAssignableFrom(CycleReminderViewModel::class.java) ->
                CycleReminderViewModel(container.reminderRepository)

            modelClass.isAssignableFrom(AccountViewModel::class.java) ->
                AccountViewModel(container.appContext, container.profileStore)

            modelClass.isAssignableFrom(RecycleBinViewModel::class.java) ->
                RecycleBinViewModel(container.expenseRepository.recycleBinRepository)

            else -> throw IllegalArgumentException("Unknown ViewModel class: " + modelClass.name)
        }
        @Suppress("UNCHECKED_CAST")
        return viewModel as T
    }
}
