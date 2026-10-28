package com.example.recordexpenses

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.ui.BillViewModel
import com.example.recordexpenses.ui.bill.BillScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import java.util.Calendar

/** 账单页（Compose 迁移版）：Ivy 风格结余卡 + 月/年收支列表。 */
class BillActivity : AppCompatActivity() {

    private var viewModel: BillViewModel? = null

    private var selectedYear by mutableStateOf(Calendar.getInstance().get(Calendar.YEAR))
    private var isMonthBill by mutableStateOf(true)
    private var rows by mutableStateOf<List<ExpenseRepository.BillRow>>(emptyList())
    private var summary by mutableStateOf<ExpenseRepository.BillSummary?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(BillViewModel::class.java)

        val composeView = ComposeView(this).apply {
            setContent {
                RecordExpensesTheme {
                    BillScreen(
                            selectedYear = selectedYear,
                            isMonthBill = isMonthBill,
                            rows = rows,
                            summary = summary,
                            onPickYear = ::showYearPicker,
                            onSwitchMode = { mode ->
                                if (isMonthBill != mode) {
                                    isMonthBill = mode
                                    loadBillData()
                                }
                            }
                    )
                }
            }
        }
        setContentView(composeView)
        loadBillData()
    }

    override fun onResume() {
        super.onResume()
        loadBillData()
    }

    private fun showYearPicker() {
        DatePickerDialogs.showYearPicker(
                this,
                selectedYear,
                2020,
                Calendar.getInstance().get(Calendar.YEAR),
                { year ->
                    selectedYear = year
                    loadBillData()
                }
        )
    }

    private fun loadBillData() {
        viewModel?.loadBill(isMonthBill, selectedYear, { bundle ->
            rows = bundle.rows
            summary = bundle.summary
        }, {
            Toast.makeText(this, "账单加载失败，请重试", Toast.LENGTH_SHORT).show()
        })
    }
}
