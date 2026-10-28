package com.example.recordexpenses

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.ui.CycleReminderViewModel
import com.example.recordexpenses.ui.cyclereminder.CycleReminderScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 周期提醒管理页：Compose 迁移版。 */
class CycleReminderActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RecordExpensesApp).container
        val viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(CycleReminderViewModel::class.java)
        setContent {
            RecordExpensesTheme {
                CycleReminderScreen(viewModel = viewModel, onBack = { finish() })
            }
        }
    }
}
