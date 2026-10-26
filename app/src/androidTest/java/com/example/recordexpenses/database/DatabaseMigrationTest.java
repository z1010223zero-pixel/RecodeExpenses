package com.example.recordexpenses.database;

import android.database.Cursor;

import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;

@RunWith(AndroidJUnit4.class)
public class DatabaseMigrationTest {

    private static final String TEST_DB = "migration-test";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase.class.getCanonicalName()
    );

    @Test
    public void migrate1To2And3_keepsSchemaValid() throws IOException {
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 1);
        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, category TEXT, amount REAL NOT NULL, type INTEGER NOT NULL, date INTEGER, note TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT, type INTEGER NOT NULL, iconResId INTEGER NOT NULL)");
        db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('餐饮', 18.5, 0, 1710000000000, '样本')");
        db.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                TEST_DB,
                3,
                true,
                DatabaseProvider.migration1To2(),
                DatabaseProvider.migration2To3()
        );

        Cursor expenseCursor = migrated.query("SELECT ledgerId, source, status FROM expenses LIMIT 1");
        Assert.assertTrue(expenseCursor.moveToFirst());
        Assert.assertEquals(1, expenseCursor.getInt(0));
        Assert.assertEquals("manual", expenseCursor.getString(1));
        Assert.assertEquals("confirmed", expenseCursor.getString(2));
        expenseCursor.close();

        Cursor ledgerCursor = migrated.query("SELECT name, isDefault FROM ledgers WHERE isDefault = 1 LIMIT 1");
        Assert.assertTrue(ledgerCursor.moveToFirst());
        Assert.assertEquals("个人账本", ledgerCursor.getString(0));
        Assert.assertEquals(1, ledgerCursor.getInt(1));
        ledgerCursor.close();

        Cursor tables = migrated.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('journals','journal_images','reminders','deleted_transactions')");
        Assert.assertEquals(4, tables.getCount());
        tables.close();
    }

    @Test
    public void migrate2To5_keepsLegacyExpenseData() throws IOException {
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB + "-v2", 2);
        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, category TEXT, amount REAL NOT NULL, type INTEGER NOT NULL, date INTEGER, note TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT, type INTEGER NOT NULL, iconResId INTEGER NOT NULL, sortOrder INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('通勤', 12.0, 0, 1710001000000, '地铁')");
        db.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                TEST_DB + "-v2",
                5,
                true,
                DatabaseProvider.migration2To3(),
                DatabaseProvider.migration3To4(),
                DatabaseProvider.migration4To5()
        );

        Cursor cursor = migrated.query("SELECT ledgerId, category, amount, source, status FROM expenses LIMIT 1");
        Assert.assertTrue(cursor.moveToFirst());
        Assert.assertEquals(1, cursor.getInt(0));
        Assert.assertEquals("通勤", cursor.getString(1));
        Assert.assertEquals(12.0, cursor.getDouble(2), 0.01);
        Assert.assertEquals("manual", cursor.getString(3));
        Assert.assertEquals("confirmed", cursor.getString(4));
        cursor.close();

        Cursor ledgerCursor = migrated.query("SELECT COUNT(*) FROM ledgers");
        Assert.assertTrue(ledgerCursor.moveToFirst());
        Assert.assertTrue(ledgerCursor.getInt(0) >= 1);
        ledgerCursor.close();

        Cursor journalCursor = migrated.query("PRAGMA table_info(journals)");
        boolean hasKind = false;
        while (journalCursor.moveToNext()) {
            if ("kind".equals(journalCursor.getString(journalCursor.getColumnIndexOrThrow("name")))) {
                hasKind = true;
                break;
            }
        }
        Assert.assertTrue(hasKind);
        journalCursor.close();
    }

    @Test
    public void migrate1To5_preservesLegacyRows() throws IOException {
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB + "-v1-to-5", 1);
        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, category TEXT, amount REAL NOT NULL, type INTEGER NOT NULL, date INTEGER, note TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT, type INTEGER NOT NULL, iconResId INTEGER NOT NULL)");
        db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('餐饮', 18.5, 0, 1710000000000, '样本')");
        db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('工资', 2500.0, 1, 1710001000000, NULL)");
        db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('交通', 0.5, 0, 1710002000000, '')");
        db.execSQL("INSERT INTO categories(name, type, iconResId) VALUES ('餐饮', 0, 101)");
        db.execSQL("INSERT INTO categories(name, type, iconResId) VALUES ('工资', 1, 102)");
        db.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                TEST_DB + "-v1-to-5",
                5,
                true,
                DatabaseProvider.migration1To2(),
                DatabaseProvider.migration2To3(),
                DatabaseProvider.migration3To4(),
                DatabaseProvider.migration4To5()
        );

        Cursor count = migrated.query("SELECT COUNT(*) FROM expenses");
        Assert.assertTrue(count.moveToFirst());
        Assert.assertEquals(3, count.getInt(0));
        count.close();

        Cursor rows = migrated.query("SELECT category, amount, type, date, note, ledgerId, source, status FROM expenses ORDER BY id");
        Assert.assertTrue(rows.moveToFirst());
        Assert.assertEquals("餐饮", rows.getString(0));
        Assert.assertEquals(18.5, rows.getDouble(1), 0.001);
        Assert.assertEquals(0, rows.getInt(2));
        Assert.assertEquals(1710000000000L, rows.getLong(3));
        Assert.assertEquals("样本", rows.getString(4));
        Assert.assertEquals(1, rows.getInt(5));
        Assert.assertEquals("manual", rows.getString(6));
        Assert.assertEquals("confirmed", rows.getString(7));
        Assert.assertTrue(rows.moveToNext());
        Assert.assertEquals("工资", rows.getString(0));
        Assert.assertEquals(2500.0, rows.getDouble(1), 0.001);
        Assert.assertEquals(1, rows.getInt(2));
        Assert.assertTrue(rows.isNull(4));
        Assert.assertEquals(1, rows.getInt(5));
        Assert.assertEquals("manual", rows.getString(6));
        Assert.assertEquals("confirmed", rows.getString(7));
        Assert.assertTrue(rows.moveToNext());
        Assert.assertEquals("交通", rows.getString(0));
        Assert.assertEquals(0.5, rows.getDouble(1), 0.001);
        rows.close();

        Cursor sortOrder = migrated.query("SELECT sortOrder FROM categories ORDER BY id");
        Assert.assertTrue(sortOrder.moveToFirst());
        Assert.assertEquals(0, sortOrder.getInt(0));
        Assert.assertTrue(sortOrder.moveToNext());
        Assert.assertEquals(0, sortOrder.getInt(0));
        sortOrder.close();

        Cursor ledger = migrated.query("SELECT COUNT(*) FROM ledgers WHERE isDefault = 1");
        Assert.assertTrue(ledger.moveToFirst());
        Assert.assertEquals(1, ledger.getInt(0));
        ledger.close();

        Cursor tables = migrated.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('ledgers','journals','journal_images','reminders','deleted_transactions')");
        Assert.assertEquals(5, tables.getCount());
        tables.close();

        Assert.assertTrue(hasColumn(migrated, "journals", "kind"));
    }

    @Test
    public void migrate3To5_preservesExistingColumnValues() throws IOException {
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB + "-v3-to-5", 3);
        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, ledgerId INTEGER NOT NULL, category TEXT, amount REAL NOT NULL, type INTEGER NOT NULL, date INTEGER, note TEXT, accountName TEXT, source TEXT, status TEXT, createdAt TEXT, updatedAt TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT, type INTEGER NOT NULL, iconResId INTEGER NOT NULL, sortOrder INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS ledgers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, isDefault INTEGER NOT NULL, createdAt TEXT, updatedAt TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS journals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, journalDate TEXT NOT NULL, mood TEXT, content TEXT, createdAt TEXT, updatedAt TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS journal_images (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, journalId INTEGER NOT NULL, uri TEXT, sortOrder INTEGER NOT NULL, createdAt TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS reminders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL, timeOfDay TEXT, cronExpr TEXT, enabled INTEGER NOT NULL, payload TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS deleted_transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, originTransactionId INTEGER NOT NULL, snapshotJson TEXT, deletedAt TEXT, expireAt TEXT)");
        db.execSQL("INSERT INTO expenses(ledgerId, category, amount, type, date, note, accountName, source, status, createdAt, updatedAt) VALUES (1, '餐饮', 18.5, 0, 1710000000000, '样本', '支付宝', 'import', 'pending', '2026-01-01 10:00:00', '2026-01-02 10:00:00')");
        db.execSQL("INSERT INTO ledgers(name, isDefault, createdAt, updatedAt) VALUES ('个人账本', 1, '2026-01-01 10:00:00', '2026-01-01 10:00:00')");
        db.execSQL("INSERT INTO journals(journalDate, mood, content, createdAt, updatedAt) VALUES ('2026-04-01', '开心', '日记', '2026-04-01 10:00:00', '2026-04-01 10:00:00')");
        db.execSQL("INSERT INTO journal_images(journalId, uri, sortOrder, createdAt) VALUES (1, 'file:///x.jpg', 0, '2026-04-01 10:00:00')");
        db.execSQL("INSERT INTO reminders(type, timeOfDay, cronExpr, enabled, payload) VALUES ('daily', '09:00', NULL, 1, NULL)");
        db.execSQL("INSERT INTO deleted_transactions(originTransactionId, snapshotJson, deletedAt, expireAt) VALUES (1, '{}', '2026-04-01 10:00:00', '2026-05-01 10:00:00')");
        db.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                TEST_DB + "-v3-to-5",
                5,
                true,
                DatabaseProvider.migration3To4(),
                DatabaseProvider.migration4To5()
        );

        Cursor expense = migrated.query("SELECT ledgerId, category, amount, type, date, note, accountName, source, status, createdAt, updatedAt FROM expenses LIMIT 1");
        Assert.assertTrue(expense.moveToFirst());
        Assert.assertEquals(1, expense.getInt(0));
        Assert.assertEquals("餐饮", expense.getString(1));
        Assert.assertEquals(18.5, expense.getDouble(2), 0.001);
        Assert.assertEquals(0, expense.getInt(3));
        Assert.assertEquals(1710000000000L, expense.getLong(4));
        Assert.assertEquals("样本", expense.getString(5));
        Assert.assertEquals("支付宝", expense.getString(6));
        Assert.assertEquals("import", expense.getString(7));
        Assert.assertEquals("pending", expense.getString(8));
        Assert.assertEquals("2026-01-01 10:00:00", expense.getString(9));
        Assert.assertEquals("2026-01-02 10:00:00", expense.getString(10));
        expense.close();

        Cursor journal = migrated.query("SELECT journalDate, mood, content, kind FROM journals LIMIT 1");
        Assert.assertTrue(journal.moveToFirst());
        Assert.assertEquals("2026-04-01", journal.getString(0));
        Assert.assertEquals("开心", journal.getString(1));
        Assert.assertEquals("日记", journal.getString(2));
        Assert.assertEquals("diary", journal.getString(3));
        journal.close();

        Cursor image = migrated.query("SELECT COUNT(*) FROM journal_images WHERE journalId = 1");
        Assert.assertTrue(image.moveToFirst());
        Assert.assertEquals(1, image.getInt(0));
        image.close();

        Cursor reminder = migrated.query("SELECT COUNT(*) FROM reminders");
        Assert.assertTrue(reminder.moveToFirst());
        Assert.assertEquals(1, reminder.getInt(0));
        reminder.close();

        Cursor deleted = migrated.query("SELECT COUNT(*) FROM deleted_transactions");
        Assert.assertTrue(deleted.moveToFirst());
        Assert.assertEquals(1, deleted.getInt(0));
        deleted.close();
    }

    @Test
    public void migrate4To5_defaultsLegacyJournalKind() throws IOException {
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB + "-v4-to-5", 4);
        db.execSQL("CREATE TABLE IF NOT EXISTS journals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, journalDate TEXT NOT NULL, mood TEXT, content TEXT, createdAt TEXT, updatedAt TEXT)");
        db.execSQL("INSERT INTO journals(journalDate, mood, content, createdAt, updatedAt) VALUES ('2026-04-01', '开心', '日记', '2026-04-01 10:00:00', '2026-04-01 10:00:00')");
        db.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                TEST_DB + "-v4-to-5",
                5,
                true,
                DatabaseProvider.migration4To5()
        );

        Assert.assertTrue(hasColumn(migrated, "journals", "kind"));
        Cursor journal = migrated.query("SELECT kind FROM journals LIMIT 1");
        Assert.assertTrue(journal.moveToFirst());
        Assert.assertEquals("diary", journal.getString(0));
        journal.close();
    }

    @Test
    public void migrate3To4_doesNotDuplicateDefaultLedger() throws IOException {
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB + "-v3-to-4", 3);
        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, ledgerId INTEGER NOT NULL, category TEXT, amount REAL NOT NULL, type INTEGER NOT NULL, date INTEGER, note TEXT, accountName TEXT, source TEXT, status TEXT, createdAt TEXT, updatedAt TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT, type INTEGER NOT NULL, iconResId INTEGER NOT NULL, sortOrder INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS ledgers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, isDefault INTEGER NOT NULL, createdAt TEXT, updatedAt TEXT)");
        db.execSQL("INSERT INTO ledgers(name, isDefault, createdAt, updatedAt) VALUES ('个人账本', 1, '2026-01-01 10:00:00', '2026-01-01 10:00:00')");
        db.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                TEST_DB + "-v3-to-4",
                4,
                true,
                DatabaseProvider.migration3To4()
        );

        Cursor ledger = migrated.query("SELECT COUNT(*) FROM ledgers WHERE isDefault = 1");
        Assert.assertTrue(ledger.moveToFirst());
        Assert.assertEquals(1, ledger.getInt(0));
        ledger.close();
    }

    private boolean hasColumn(SupportSQLiteDatabase db, String table, String column) {
        Cursor cursor = db.query("PRAGMA table_info(" + table + ")");
        try {
            int nameIndex = cursor.getColumnIndexOrThrow("name");
            while (cursor.moveToNext()) {
                if (column.equals(cursor.getString(nameIndex))) {
                    return true;
                }
            }
            return false;
        } finally {
            cursor.close();
        }
    }
}
