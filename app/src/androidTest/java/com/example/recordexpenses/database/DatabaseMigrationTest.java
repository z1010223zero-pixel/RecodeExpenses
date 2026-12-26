package com.example.recordexpenses.database;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.Room;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * 迁移测试：手工构造旧版本库，再用 Room 打开当前版本触发真实迁移链路。
 *
 * <p>不使用 MigrationTestHelper，因为它依赖 app/schemas 下每个历史版本的导出 schema，
 * 而仓库从未导出过 v1~v5 的 schema。这里的做法是：先用原生 SQLite 建出旧库并写入样本，
 * 再通过 Room.databaseBuilder 打开，由 Room 依次执行 1→2→…→9 并在打开时校验最终表结构。</p>
 */
@RunWith(AndroidJUnit4.class)
public class DatabaseMigrationTest {

    private static final String[] EXPECTED_TABLES = {
            "ledgers", "journals", "journal_images", "reminders", "deleted_transactions", "asset_openings"
    };

    private static final String[] EXPECTED_V6_INDICES = {
            "index_expenses_ledgerId_date",
            "index_expenses_ledgerId_type_date",
            "index_journals_journalDate_kind",
            "index_journals_kind_updatedAt",
            "index_journal_images_journalId"
    };

    private interface LegacySetup {
        void create(SQLiteDatabase db);
    }

    private Context context;
    private AppDatabase database;
    private String databaseName;

    @After
    public void tearDown() {
        if (database != null) {
            database.close();
            database = null;
        }
        if (databaseName != null) {
            targetContext().deleteDatabase(databaseName);
            databaseName = null;
        }
    }

    @Test
    public void migrate1To6_preservesLegacyRows() {
        SupportSQLiteDatabase migrated = openMigrated("migration-test-v1", 1, db -> {
            db.execSQL("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "category TEXT, amount REAL NOT NULL, type INTEGER NOT NULL, date INTEGER, note TEXT)");
            db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "name TEXT, type INTEGER NOT NULL, iconResId INTEGER NOT NULL)");
            db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('餐饮', 18.5, 0, 1710000000000, '样本')");
            db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('工资', 2500.0, 1, 1710001000000, NULL)");
            db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('交通', 0.5, 0, 1710002000000, '')");
            db.execSQL("INSERT INTO categories(name, type, iconResId) VALUES ('餐饮', 0, 101)");
        });

        Cursor count = migrated.query("SELECT COUNT(*) FROM expenses");
        Assert.assertTrue(count.moveToFirst());
        Assert.assertEquals(3, count.getInt(0));
        count.close();

        Cursor rows = migrated.query(
                "SELECT category, amountCents / 100.0, type, ledgerId, source, status FROM expenses ORDER BY id");
        Assert.assertTrue(rows.moveToFirst());
        Assert.assertEquals("餐饮", rows.getString(0));
        Assert.assertEquals(18.5, rows.getDouble(1), 0.001);
        Assert.assertEquals(1, rows.getInt(3));
        Assert.assertEquals("manual", rows.getString(4));
        Assert.assertEquals("confirmed", rows.getString(5));
        Assert.assertTrue(rows.moveToNext());
        Assert.assertEquals("工资", rows.getString(0));
        Assert.assertEquals(1, rows.getInt(2));
        rows.close();

        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM ledgers WHERE isDefault = 1"));
        assertTablesExist(migrated);
        assertV6IndicesExist(migrated);
        Assert.assertTrue(hasColumn(migrated, "journals", "kind"));
        Assert.assertTrue(hasColumn(migrated, "categories", "sortOrder"));
    }

    @Test
    public void migrate2To6_keepsLegacyExpenseData() {
        SupportSQLiteDatabase migrated = openMigrated("migration-test-v2", 2, db -> {
            db.execSQL("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "category TEXT, amount REAL NOT NULL, type INTEGER NOT NULL, date INTEGER, note TEXT)");
            db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "name TEXT, type INTEGER NOT NULL, iconResId INTEGER NOT NULL, "
                    + "sortOrder INTEGER NOT NULL DEFAULT 0)");
            db.execSQL("INSERT INTO expenses(category, amount, type, date, note) VALUES ('通勤', 12.0, 0, 1710001000000, '地铁')");
        });

        Cursor cursor = migrated.query("SELECT ledgerId, category, amountCents / 100.0, source, status FROM expenses LIMIT 1");
        Assert.assertTrue(cursor.moveToFirst());
        Assert.assertEquals(1, cursor.getInt(0));
        Assert.assertEquals("通勤", cursor.getString(1));
        Assert.assertEquals(12.0, cursor.getDouble(2), 0.01);
        Assert.assertEquals("manual", cursor.getString(3));
        Assert.assertEquals("confirmed", cursor.getString(4));
        cursor.close();

        Assert.assertTrue(countOf(migrated, "SELECT COUNT(*) FROM ledgers") >= 1);
        assertTablesExist(migrated);
        Assert.assertTrue(hasColumn(migrated, "journals", "kind"));
    }

    @Test
    public void migrate3To6_preservesExistingColumnValues() {
        SupportSQLiteDatabase migrated = openMigrated("migration-test-v3", 3, db -> {
            createV3Schema(db);
            db.execSQL("INSERT INTO expenses(ledgerId, category, amount, type, date, note, accountName, source, status, createdAt, updatedAt) "
                    + "VALUES (1, '餐饮', 18.5, 0, 1710000000000, '样本', '支付宝', 'import', 'pending', '2026-01-01 10:00:00', '2026-01-02 10:00:00')");
            db.execSQL("INSERT INTO ledgers(name, isDefault, createdAt, updatedAt) VALUES ('个人账本', 1, '2026-01-01 10:00:00', '2026-01-01 10:00:00')");
            db.execSQL("INSERT INTO journals(journalDate, mood, content, createdAt, updatedAt) VALUES ('2026-04-01', '开心', '日记', '2026-04-01 10:00:00', '2026-04-01 10:00:00')");
            db.execSQL("INSERT INTO journal_images(journalId, uri, sortOrder, createdAt) VALUES (1, 'file:///x.jpg', 0, '2026-04-01 10:00:00')");
            db.execSQL("INSERT INTO reminders(type, timeOfDay, cronExpr, enabled, payload) VALUES ('daily', '09:00', NULL, 1, NULL)");
            db.execSQL("INSERT INTO deleted_transactions(originTransactionId, snapshotJson, deletedAt, expireAt) "
                    + "VALUES (1, '{}', '2026-04-01 10:00:00', '2026-05-01 10:00:00')");
        });

        Cursor expense = migrated.query("SELECT ledgerId, category, amountCents / 100.0, type, date, note, accountName, source, status, createdAt, updatedAt FROM expenses LIMIT 1");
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

        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM journal_images WHERE journalId = 1"));
        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM reminders"));
        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM deleted_transactions"));
        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM ledgers WHERE isDefault = 1"));
        assertTablesExist(migrated);
        assertV6IndicesExist(migrated);
    }

    @Test
    public void migrate4To6_defaultsLegacyJournalKind() {
        SupportSQLiteDatabase migrated = openMigrated("migration-test-v4", 4, db -> {
            createV4Schema(db);
            db.execSQL("INSERT INTO ledgers(name, isDefault, createdAt, updatedAt) VALUES ('个人账本', 1, '2026-01-01 10:00:00', '2026-01-01 10:00:00')");
            db.execSQL("INSERT INTO journals(journalDate, mood, content, createdAt, updatedAt) VALUES ('2026-04-01', '开心', '日记', '2026-04-01 10:00:00', '2026-04-01 10:00:00')");
        });

        Assert.assertTrue(hasColumn(migrated, "journals", "kind"));
        Cursor journal = migrated.query("SELECT kind FROM journals LIMIT 1");
        Assert.assertTrue(journal.moveToFirst());
        Assert.assertEquals("diary", journal.getString(0));
        journal.close();
        assertV6IndicesExist(migrated);
    }

    @Test
    public void migrate3To6_doesNotDuplicateDefaultLedger() {
        SupportSQLiteDatabase migrated = openMigrated("migration-test-v3-ledger", 3, db -> {
            createV3Schema(db);
            db.execSQL("INSERT INTO ledgers(name, isDefault, createdAt, updatedAt) VALUES ('个人账本', 1, '2026-01-01 10:00:00', '2026-01-01 10:00:00')");
        });

        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM ledgers WHERE isDefault = 1"));
    }

    /** v6→v7：expenses 增加 toLedgerId 可空列（转账目标账本）。 */
    @Test
    public void migrate6To8_addsToLedgerIdColumn() {
        SupportSQLiteDatabase migrated = openMigrated("migration-test-v6-tolid", 6, db -> {
            createV6Schema(db);
            db.execSQL("INSERT INTO ledgers(name, isDefault, createdAt, updatedAt) VALUES ('个人账本', 1, '2026-01-01 10:00:00', '2026-01-01 10:00:00')");
            db.execSQL("INSERT INTO expenses(ledgerId, category, amount, type, date, note, accountName, source, status) "
                    + "VALUES (1, '转账', 500.0, 2, 1710000000000, NULL, '', 'manual', 'confirmed')");
        });

        Assert.assertTrue(hasColumn(migrated, "expenses", "toLedgerId"));
        Cursor row = migrated.query("SELECT toLedgerId FROM expenses LIMIT 1");
        Assert.assertTrue(row.moveToFirst());
        Assert.assertTrue(row.isNull(0));
        row.close();
    }

    /** v7→v8：expenses 增加 tags 可空列，并新建 expense_images 表与索引。 */
    @Test
    public void migrate7To8_addsTagsAndExpenseImages() {
        SupportSQLiteDatabase migrated = openMigrated("migration-test-v7-tags", 7, db -> {
            createV6Schema(db);
            db.execSQL("ALTER TABLE expenses ADD COLUMN toLedgerId INTEGER");
            db.execSQL("INSERT INTO ledgers(name, isDefault, createdAt, updatedAt) VALUES ('个人账本', 1, '2026-01-01 10:00:00', '2026-01-01 10:00:00')");
            db.execSQL("INSERT INTO expenses(ledgerId, category, amount, type, date, note, accountName, source, status) "
                    + "VALUES (1, '餐饮', 18.5, 0, 1710000000000, '样本', '', 'manual', 'confirmed')");
        });

        Assert.assertTrue(hasColumn(migrated, "expenses", "tags"));
        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' "
                + "AND name = 'expense_images'"));
        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' "
                + "AND name = 'index_expense_images_expenseId'"));
        Cursor row = migrated.query("SELECT tags FROM expenses LIMIT 1");
        Assert.assertTrue(row.moveToFirst());
        Assert.assertTrue(row.isNull(0));
        row.close();
    }

    /** v6 时点 schema：v3 基础上补 v4→v5 的 kind 列与 v6 的五个索引。 */
    private void createV6Schema(SQLiteDatabase db) {
        createV3Schema(db);
        db.execSQL("ALTER TABLE journals ADD COLUMN kind TEXT NOT NULL DEFAULT 'diary'");
        for (String statement : DatabaseProvider.migration5To6Statements()) {
            db.execSQL(statement);
        }
    }

    @Test
    public void migrate8To9_preservesReceiptsAndRoundsHalfUp() {
        SupportSQLiteDatabase migrated = openMigrated("migration-test-v8", 8, db -> {
            createV6Schema(db);
            for (String sql : DatabaseProvider.migration6To7Statements()) db.execSQL(sql);
            for (String sql : DatabaseProvider.migration7To8Statements()) db.execSQL(sql);
            db.execSQL("INSERT INTO expenses(id,ledgerId,type,amount,toLedgerId,tags) VALUES (48,1,2,1.005,2,'a')");
            db.execSQL("INSERT INTO expense_images(expenseId,sortOrder,uri) VALUES (48,0,'file:///receipt')");
        });
        Assert.assertFalse(hasColumn(migrated, "expenses", "amount"));
        Assert.assertEquals(1, countOf(migrated, "SELECT COUNT(*) FROM expenses e JOIN expense_images i "
                + "ON i.expenseId=e.id WHERE e.amountCents=101 AND typeof(e.amountCents)='integer' "
                + "AND e.id=48 AND e.toLedgerId=2 AND e.tags='a'"));
    }

    private SupportSQLiteDatabase openMigrated(String dbName, int legacyVersion, LegacySetup setup) {
        context = targetContext();
        databaseName = dbName;
        context.deleteDatabase(dbName);

        SQLiteDatabase legacy = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null);
        try {
            setup.create(legacy);
            legacy.setVersion(legacyVersion);
        } finally {
            legacy.close();
        }

        database = Room.databaseBuilder(context.getApplicationContext(), AppDatabase.class, dbName)
                .addMigrations(
                        DatabaseProvider.migration1To2(),
                        DatabaseProvider.migration2To3(),
                        DatabaseProvider.migration3To4(),
                        DatabaseProvider.migration4To5(),
                        DatabaseProvider.migration5To6(),
                        DatabaseProvider.migration6To7(),
                        DatabaseProvider.migration7To8(),
                        DatabaseProvider.migration8To9(), DatabaseProvider.MIGRATION_9_10)
                .allowMainThreadQueries()
                .build();
        // 触发迁移，并由 Room 在打开时校验最终表结构与实体一致
        return database.getOpenHelper().getWritableDatabase();
    }

    private void createV3Schema(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, ledgerId INTEGER NOT NULL, "
                + "category TEXT, amount REAL NOT NULL, type INTEGER NOT NULL, date INTEGER, note TEXT, "
                + "accountName TEXT, source TEXT, status TEXT, createdAt TEXT, updatedAt TEXT)");
        db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT, "
                + "type INTEGER NOT NULL, iconResId INTEGER NOT NULL, sortOrder INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE ledgers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, "
                + "isDefault INTEGER NOT NULL, createdAt TEXT, updatedAt TEXT)");
        db.execSQL("CREATE TABLE journals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, journalDate TEXT NOT NULL, "
                + "mood TEXT, content TEXT, createdAt TEXT, updatedAt TEXT)");
        createV3JournalImagesAndReminders(db);
    }

    private void createV4Schema(SQLiteDatabase db) {
        createV3Schema(db);
        db.execSQL("CREATE TABLE IF NOT EXISTS deleted_transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "originTransactionId INTEGER NOT NULL, snapshotJson TEXT, deletedAt TEXT, expireAt TEXT)");
    }

    private void createV3JournalImagesAndReminders(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE journal_images (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "journalId INTEGER NOT NULL, uri TEXT, sortOrder INTEGER NOT NULL, createdAt TEXT)");
        db.execSQL("CREATE TABLE reminders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL, "
                + "timeOfDay TEXT, cronExpr TEXT, enabled INTEGER NOT NULL, payload TEXT)");
        db.execSQL("CREATE TABLE deleted_transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "originTransactionId INTEGER NOT NULL, snapshotJson TEXT, deletedAt TEXT, expireAt TEXT)");
    }

    private void assertTablesExist(SupportSQLiteDatabase db) {
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < EXPECTED_TABLES.length; i++) {
            if (i > 0) {
                placeholders.append(",");
            }
            placeholders.append("'").append(EXPECTED_TABLES[i]).append("'");
        }
        Assert.assertEquals(EXPECTED_TABLES.length,
                countOf(db, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN (" + placeholders + ")"));
    }

    private void assertV6IndicesExist(SupportSQLiteDatabase db) {
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < EXPECTED_V6_INDICES.length; i++) {
            if (i > 0) {
                placeholders.append(",");
            }
            placeholders.append("'").append(EXPECTED_V6_INDICES[i]).append("'");
        }
        Assert.assertEquals(EXPECTED_V6_INDICES.length,
                countOf(db, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name IN (" + placeholders + ")"));
    }

    private int countOf(SupportSQLiteDatabase db, String sql) {
        Cursor cursor = db.query(sql);
        try {
            Assert.assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        } finally {
            cursor.close();
        }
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

    private Context targetContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }
}
