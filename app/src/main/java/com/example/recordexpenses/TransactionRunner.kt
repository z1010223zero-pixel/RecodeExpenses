package com.example.recordexpenses

internal fun interface TransactionRunner {
    fun runInTransaction(action: Runnable)
}
