package com.example.recordexpenses;

import android.content.Context;

import com.example.recordexpenses.dao.ExpenseDao;
import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Expense;

import java.util.List;

public class TransactionRepository {
    private final ExpenseDao expenseDao;

    public TransactionRepository(Context context) {
        this.expenseDao = DatabaseProvider.getDatabase(context).expenseDao();
    }

    public void insert(Expense expense) {
        expenseDao.insertExpense(expense);
    }

    public void deleteById(long id) {
        expenseDao.deleteExpense(id);
    }

    public List<Expense> getAll() {
        return expenseDao.getAllExpenses();
    }
}
