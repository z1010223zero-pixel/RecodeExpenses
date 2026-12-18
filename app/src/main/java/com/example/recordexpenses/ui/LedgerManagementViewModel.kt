package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.model.Ledger
import java.util.function.Consumer

/** 账本列表 + 当前激活账本 id；「当前账本」的文案后缀由界面根据 id 拼装。 */
class LedgerBundle(val ledgers: List<Ledger>, val activeLedgerId: Long)

class LedgerManagementViewModel(
    private val repository: ExpenseRepository,
    private val profileStore: ProfileStore
) : ViewModel() {

    fun loadLedgers(onResult: Consumer<LedgerBundle>, onError: Consumer<Throwable>) {
        launchIo(onError, {
            val ledgers = repository.getAllLedgers()
            LedgerBundle(ledgers, repository.resolveActiveLedgerId())
        }) { onResult.accept(it) }
    }

    fun addLedger(name: String, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, {
            val createdId = repository.createLedger(name)
            profileStore.setActiveLedgerId(createdId)
        }) { onDone.run() }
    }

    fun switchLedger(ledgerId: Long, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.setActiveLedger(ledgerId) }) { onDone.run() }
    }

    fun renameLedger(
        ledgerId: Long,
        newName: String,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.renameLedger(ledgerId, newName) }) { onDone.run() }
    }

    fun deleteLedger(
        ledgerId: Long,
        targetLedgerId: Long,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.deleteLedger(ledgerId, targetLedgerId) }) { onDone.run() }
    }
}
