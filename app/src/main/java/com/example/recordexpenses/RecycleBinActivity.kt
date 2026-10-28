package com.example.recordexpenses

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.ui.RecycleBinViewModel
import com.example.recordexpenses.ui.recyclebin.RecycleBinScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/**
 * 回收站页：Compose + Material 3 迁移试点。
 * 数据链路保持不变（RecycleBinViewModel + ExpenseRepository）。
 */
class RecycleBinActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RecordExpensesApp).container
        val viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(RecycleBinViewModel::class.java)
        setContent {
            RecordExpensesTheme {
                RecycleBinScreen(viewModel = viewModel, onBack = { finish() })
            }
        }
    }
}
