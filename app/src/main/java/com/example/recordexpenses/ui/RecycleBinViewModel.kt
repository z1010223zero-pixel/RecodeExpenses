package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.RecycleBinRepository
import com.example.recordexpenses.model.DeletedTransaction
import java.util.function.Consumer

class RecycleBinViewModel(private val repository: RecycleBinRepository) : ViewModel() {

    fun loadRecords(onResult: Consumer<List<DeletedTransaction>>, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.listRecycleBin() }) { onResult.accept(it) }
    }

    fun restore(recycleBinId: Long, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.restoreExpense(recycleBinId) }) { onDone.run() }
    }

    fun purge(recycleBinId: Long, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.purgeExpense(recycleBinId) }) { onDone.run() }
    }
}
