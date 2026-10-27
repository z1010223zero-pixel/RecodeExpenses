package com.example.recordexpenses

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.data.RoomTransactionStore
import com.example.recordexpenses.database.DatabaseProvider
import com.example.recordexpenses.domain.RecordTransactionUseCase
import com.example.recordexpenses.domain.TransactionStore
import com.example.recordexpenses.ui.AppViewModelFactory

class AppContainer(context: Context) {

    val appContext = context.applicationContext

    val transactionStore: TransactionStore by lazy {
        RoomTransactionStore(DatabaseProvider.getDatabase(appContext).expenseDao())
    }

    val recordTransactionUseCase: RecordTransactionUseCase by lazy {
        RecordTransactionUseCase(transactionStore)
    }

    val expenseRepository: ExpenseRepository by lazy { ExpenseRepository(appContext) }

    val journalRepository: JournalRepository by lazy { JournalRepository(appContext) }

    val profileStore: ProfileStore by lazy { ProfileStore(appContext) }

    val dataTransferManager: DataTransferManager by lazy { DataTransferManager(appContext) }

    val reminderRepository: ReminderRepository by lazy { ReminderRepository(appContext) }

    val viewModelFactory: ViewModelProvider.Factory by lazy { AppViewModelFactory(this) }
}
