package com.example.recordexpenses

import android.app.Application

class RecordExpensesApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
