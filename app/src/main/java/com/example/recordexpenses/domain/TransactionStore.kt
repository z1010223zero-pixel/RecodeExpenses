package com.example.recordexpenses.domain

import com.example.recordexpenses.model.Expense

interface TransactionStore {
    fun insert(expense: Expense)
}
