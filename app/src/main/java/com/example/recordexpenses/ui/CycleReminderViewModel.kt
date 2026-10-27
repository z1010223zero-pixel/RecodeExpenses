package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ReminderRepository
import com.example.recordexpenses.domain.CycleReminderPolicy
import com.example.recordexpenses.model.Reminder
import java.util.function.Consumer

class CycleReminderViewModel(private val repository: ReminderRepository) : ViewModel() {

    fun loadReminders(onResult: Consumer<List<Reminder>>, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.listAll() }) { onResult.accept(it) }
    }

    fun addReminder(
        name: String,
        kind: CycleReminderPolicy.Kind,
        value: Int,
        note: String,
        anchorDate: String?,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val payload = CycleReminderPolicy.encode(kind, value, name, note, anchorDate)
            val reminder = Reminder("cycle", "09:00", null, 1, payload)
            repository.insert(reminder)
        }) { onDone.run() }
    }

    fun toggleReminder(id: Long, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.toggle(id) }) { onDone.run() }
    }

    fun deleteReminder(id: Long, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.delete(id) }) { onDone.run() }
    }
}
