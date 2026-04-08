package com.example.recordexpenses.database;

import android.content.Context;

import androidx.room.Room;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.recordexpenses.CategoryCatalog;
import com.example.recordexpenses.dao.CategoryDao;
import com.example.recordexpenses.dao.LedgerDao;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.Ledger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DatabaseProvider {
    private static AppDatabase database;
    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE categories ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0");
        }
    };

    private static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE expenses ADD COLUMN ledgerId INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE expenses ADD COLUMN accountName TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE expenses ADD COLUMN source TEXT NOT NULL DEFAULT 'manual'");
            db.execSQL("ALTER TABLE expenses ADD COLUMN status TEXT NOT NULL DEFAULT 'confirmed'");
            db.execSQL("ALTER TABLE expenses ADD COLUMN createdAt TEXT");
            db.execSQL("ALTER TABLE expenses ADD COLUMN updatedAt TEXT");

            db.execSQL("CREATE TABLE IF NOT EXISTS ledgers ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "name TEXT NOT NULL, "
                    + "isDefault INTEGER NOT NULL, "
                    + "createdAt TEXT, "
                    + "updatedAt TEXT)");

            db.execSQL("CREATE TABLE IF NOT EXISTS journals ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "journalDate TEXT NOT NULL, "
                    + "mood TEXT, "
                    + "content TEXT, "
                    + "createdAt TEXT, "
                    + "updatedAt TEXT)");

            db.execSQL("CREATE TABLE IF NOT EXISTS journal_images ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "journalId INTEGER NOT NULL, "
                    + "uri TEXT, "
                    + "sortOrder INTEGER NOT NULL, "
                    + "createdAt TEXT)");

            db.execSQL("CREATE TABLE IF NOT EXISTS reminders ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "type TEXT NOT NULL, "
                    + "timeOfDay TEXT, "
                    + "cronExpr TEXT, "
                    + "enabled INTEGER NOT NULL, "
                    + "payload TEXT)");

            db.execSQL("CREATE TABLE IF NOT EXISTS deleted_transactions ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "originTransactionId INTEGER NOT NULL, "
                    + "snapshotJson TEXT, "
                    + "deletedAt TEXT, "
                    + "expireAt TEXT)");

            db.execSQL("INSERT INTO ledgers(name, isDefault, createdAt, updatedAt) "
                    + "SELECT '个人账本', 1, datetime('now'), datetime('now') "
                    + "WHERE NOT EXISTS (SELECT 1 FROM ledgers WHERE isDefault = 1)");
        }
    };


    public static Migration migration1To2() {
        return MIGRATION_1_2;
    }

    public static Migration migration2To3() {
        return MIGRATION_2_3;
    }

    public static synchronized AppDatabase getDatabase(Context context) {
        if (database == null) {
            database = Room.databaseBuilder(context.getApplicationContext(),
                            AppDatabase.class, "expenses_database")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build();
            seedDefaultsIfNeeded(database);
        }
        return database;
    }

    private static void seedDefaultsIfNeeded(AppDatabase database) {
        new Thread(() -> {
            seedDefaultCategoriesIfNeeded(database.categoryDao(), database);
            seedDefaultLedgerIfNeeded(database.ledgerDao());
        }).start();
    }

    private static void seedDefaultCategoriesIfNeeded(CategoryDao categoryDao, AppDatabase database) {
        if (categoryDao.countCategories() > 0) {
            return;
        }
        database.runInTransaction(() -> {
            if (categoryDao.countCategories() > 0) {
                return;
            }
            insertDefaults(categoryDao, CategoryCatalog.getCategoriesForType(0));
            insertDefaults(categoryDao, CategoryCatalog.getCategoriesForType(1));
        });
    }

    private static void seedDefaultLedgerIfNeeded(LedgerDao ledgerDao) {
        if (ledgerDao.countLedgers() > 0) {
            return;
        }
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
        ledgerDao.insertLedger(new Ledger("个人账本", 1, now, now));
    }

    private static void insertDefaults(CategoryDao categoryDao, List<Category> categories) {
        for (Category category : categories) {
            categoryDao.insertCategory(new Category(
                    category.getName(),
                    category.getType(),
                    category.getIconResId(),
                    category.getSortOrder()
            ));
        }
    }
}
