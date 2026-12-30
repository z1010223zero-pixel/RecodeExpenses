package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.StatsRepository
import java.util.Calendar
import java.util.function.Consumer

/** 账单页一次加载的数据集合：月/年行数据 + 年度汇总。 */
class BillBundle(
    val rows: List<ExpenseRepository.BillRow>,
    val summary: ExpenseRepository.BillSummary
)

class BillViewModel(private val repository: ExpenseRepository) : ViewModel() {

    fun loadBill(
        isMonthBill: Boolean,
        selectedYear: Int,
        onResult: Consumer<BillBundle>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val rows = if (isMonthBill) {
                val calendar = Calendar.getInstance()
                val endMonth = if (selectedYear == calendar.get(Calendar.YEAR)) {
                    calendar.get(Calendar.MONTH)
                } else {
                    11
                }
                repository.getMonthBillRows(selectedYear, endMonth)
            } else {
                repository.getYearBillRows()
            }
            BillBundle(rows, StatsRepository.billSummary(rows))
        }) { onResult.accept(it) }
    }
}
