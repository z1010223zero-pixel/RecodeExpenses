package com.example.recordexpenses

import android.os.Bundle
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.ui.BillViewModel
import com.example.recordexpenses.ui.bill.BillScreen
import com.example.recordexpenses.ui.common.YearPickerSheet
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import java.util.Calendar

class BillActivity : AppCompatActivity() {
    companion object {
        const val YEAR = "bill.year"
        const val MONTH = "bill.month"
        private const val MONTHLY = "bill.monthly"
    }

    private var generation = 0
    private var failed by mutableStateOf(false)

    private var viewModel: BillViewModel? = null

    private var selectedYear by mutableStateOf(Calendar.getInstance().get(Calendar.YEAR))
    private var isMonthBill by mutableStateOf(true)
    private var hidden by mutableStateOf(false)
    private var rows by mutableStateOf<List<ExpenseRepository.BillRow>>(emptyList())
    private var summary by mutableStateOf<ExpenseRepository.BillSummary?>(null)
    private var yearPickerVisible by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedYear = savedInstanceState?.getInt(YEAR) ?: intent.getIntExtra(YEAR, selectedYear)
        isMonthBill = savedInstanceState?.getBoolean(MONTHLY) ?: true
        hidden = ProfileStore(this).isDetailsAmountHidden()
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
                            hidden = hidden,
                            failed = failed,
                            retry = ::loadBillData,
                            onSelect = ::openPeriod,
                            onBack = ::finish,
                            onPickYear = { yearPickerVisible = true },
                            onSwitchMode = { mode ->
                                if (isMonthBill != mode) {
                                    isMonthBill = mode
                                    loadBillData()
                                }
                            }
                    )
                    if (yearPickerVisible) {
                        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                        YearPickerSheet(
                            initialYear = selectedYear,
                            minYear = minOf(selectedYear, 2020),
                            maxYear = maxOf(selectedYear, currentYear),
                            currentYear = currentYear,
                            onDismiss = { yearPickerVisible = false },
                            onSelect = { year ->
                                selectedYear = year
                                yearPickerVisible = false
                                loadBillData()
                            }
                        )
                    }
                }
            }
        }
        setContentView(composeView)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(YEAR, selectedYear)
        outState.putBoolean(MONTHLY, isMonthBill)
        super.onSaveInstanceState(outState)
    }

    private fun openPeriod(row: ExpenseRepository.BillRow) {
        if (row.month < 0) {
            selectedYear = row.year
            isMonthBill = true
            loadBillData()
        } else {
            setResult(RESULT_OK, Intent().putExtra(YEAR, row.year).putExtra(MONTH, row.month))
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        hidden = ProfileStore(this).isDetailsAmountHidden()
        loadBillData()
    }

    private fun loadBillData() {
        val request = ++generation
        failed = false
        summary = null
        rows = emptyList()
        viewModel?.loadBill(isMonthBill, selectedYear, { bundle ->
            if (request != generation) return@loadBill
            rows = bundle.rows
            summary = bundle.summary
        }, {
            if (request == generation) failed = true
        })
    }
}
