package com.example.recordexpenses.database;

import androidx.room.Database;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import com.example.recordexpenses.dao.SyncCheckpointDao;
import com.example.recordexpenses.model.SyncCheckpoint;

import com.example.recordexpenses.dao.CategoryDao;
import com.example.recordexpenses.dao.DeletedTransactionDao;
import com.example.recordexpenses.dao.ExpenseDao;
import com.example.recordexpenses.dao.ExpenseImageDao;
import com.example.recordexpenses.dao.JournalDao;
import com.example.recordexpenses.dao.JournalImageDao;
import com.example.recordexpenses.dao.LedgerDao;
import com.example.recordexpenses.dao.ReminderDao;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.DeletedTransaction;
import com.example.recordexpenses.model.Expense;
import com.example.recordexpenses.model.Journal;
import com.example.recordexpenses.model.JournalImage;
import com.example.recordexpenses.model.Ledger;
import com.example.recordexpenses.model.ExpenseImage;
import com.example.recordexpenses.model.Reminder;

@Database(entities = {
        SyncCheckpoint.class,
        com.example.recordexpenses.model.AssetOpening.class,
        Expense.class,
        Category.class,
        Ledger.class,
        Journal.class,
        JournalImage.class,
        Reminder.class,
        DeletedTransaction.class,
        ExpenseImage.class
}, version = 10, exportSchema = true)
@TypeConverters(Converters.class)
public abstract class AppDatabase extends RoomDatabase {
    public abstract SyncCheckpointDao syncCheckpointDao();
    public abstract ExpenseDao expenseDao();

    public abstract CategoryDao categoryDao();

    public abstract LedgerDao ledgerDao();

    public abstract JournalDao journalDao();

    public abstract JournalImageDao journalImageDao();

    public abstract ReminderDao reminderDao();

    public abstract DeletedTransactionDao deletedTransactionDao();

    public abstract ExpenseImageDao expenseImageDao();
}
