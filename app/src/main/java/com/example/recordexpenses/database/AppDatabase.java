package com.example.recordexpenses.database;

import androidx.room.Database;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;

import com.example.recordexpenses.dao.CategoryDao;
import com.example.recordexpenses.dao.ExpenseDao;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.Expense;

@Database(entities = {Expense.class, Category.class}, version = 2, exportSchema = false)
@TypeConverters(Converters.class)
public abstract class AppDatabase extends RoomDatabase {
    public abstract ExpenseDao expenseDao();
    public abstract CategoryDao categoryDao();
}
