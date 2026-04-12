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
}
