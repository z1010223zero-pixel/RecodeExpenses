package com.example.recordexpenses

import android.app.Application
import com.example.recordexpenses.notify.CycleReminderWorker
import com.example.recordexpenses.notify.ReminderNotifier

class RecordExpensesApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotifier.ensureChannel(this)
        CycleReminderWorker.ensureScheduled(this)
    }
}
