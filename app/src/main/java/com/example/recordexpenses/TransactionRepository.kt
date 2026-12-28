package com.example.recordexpenses

import com.example.recordexpenses.dao.ExpenseDao
import com.example.recordexpenses.dao.ExpenseImageDao
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun databaseTime(date: Date = Date()): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(date)

class TransactionRepository internal constructor(
    private val runner: TransactionRunner,
    private val expenses: ExpenseDao,
    private val images: ExpenseImageDao
) {
    fun insertExpense(row: Expense) {
        val id = expenses.insertExpense(row)
        if (row.id == 0L && id > 0L) row.id = id
    }

    fun updateExpense(row: Expense) = expenses.updateExpense(row)
    fun listExpenseImages(id: Long): List<ExpenseImage> = images.getByExpenseId(id)

    fun saveExpenseImages(id: Long, uris: List<String>?) {
        if (!uris.isNullOrEmpty()) runner.runInTransaction {
            images.deleteByExpenseId(id)
            attach(id, uris)
        }
    }

    internal fun attach(id: Long, uris: List<String>) {
        if (uris.isEmpty()) return
        val now = databaseTime()
        images.insertExpenseImages(uris.mapIndexed { order, uri -> ExpenseImage(id, uri, order, now) })
    }

    internal fun remove(id: Long) {
        images.deleteByExpenseId(id)
        expenses.deleteExpense(id)
    }
}
