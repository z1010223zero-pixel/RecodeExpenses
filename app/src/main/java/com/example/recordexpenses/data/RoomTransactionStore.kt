package com.example.recordexpenses.data

import com.example.recordexpenses.dao.ExpenseDao
import com.example.recordexpenses.domain.TransactionStore
import com.example.recordexpenses.model.Expense

class RoomTransactionStore(private val expenseDao: ExpenseDao) : TransactionStore {

    override fun insert(expense: Expense) {
        val id = expenseDao.insertExpense(expense)
        if (expense.id == 0L && id > 0L) {
            expense.id = id
        }
    }
}
