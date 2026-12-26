package com.example.recordexpenses.database;

import android.content.Context;

import androidx.room.Room;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SimpleSQLiteQuery;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.recordexpenses.CategoryCatalog;
import com.example.recordexpenses.dao.CategoryDao;
import com.example.recordexpenses.dao.LedgerDao;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.Ledger;

import java.text.SimpleDateFormat;
import java.util.HashSet;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DatabaseProvider {
    private static AppDatabase database;
    // 首建库的默认数据种子只跑一次，用单线程执行器避免裸线程且保证顺序。
    private static final ExecutorService SEED_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE categories ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0");
        }
    };

    private static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            rebuildExpensesTable(db);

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

    private static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            addColumnIfMissing(db, "categories", "sortOrder", "INTEGER NOT NULL DEFAULT 0");

            rebuildExpensesTable(db);

            db.execSQL("CREATE TABLE IF NOT EXISTS ledgers ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "name TEXT NOT NULL, "
                    + "isDefault INTEGER NOT NULL, "
                    + "createdAt TEXT, "
                    + "updatedAt TEXT)");

            db.execSQL("CREATE TABLE IF NOT EXISTS journals ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "journalDate TEXT NOT NULL, "
                    + "kind TEXT NOT NULL DEFAULT 'diary', "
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

    private static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            addColumnIfMissing(db, "journals", "kind", "TEXT NOT NULL DEFAULT 'diary'");
        }
    };

    static final String[] MIGRATION_5_6_STATEMENTS = {
            "CREATE INDEX IF NOT EXISTS index_expenses_ledgerId_date ON expenses(ledgerId, date)",
            "CREATE INDEX IF NOT EXISTS index_expenses_ledgerId_type_date ON expenses(ledgerId, type, date)",
            "CREATE INDEX IF NOT EXISTS index_journals_journalDate_kind ON journals(journalDate, kind)",
            "CREATE INDEX IF NOT EXISTS index_journals_kind_updatedAt ON journals(kind, updatedAt)",
            "CREATE INDEX IF NOT EXISTS index_journal_images_journalId ON journal_images(journalId)"
    };

    private static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            for (String statement : MIGRATION_5_6_STATEMENTS) {
                db.execSQL(statement);
            }
        }
    };


    public static Migration migration1To2() {
        return MIGRATION_1_2;
    }

    public static Migration migration2To3() {
        return MIGRATION_2_3;
    }

    public static Migration migration3To4() {
        return MIGRATION_3_4;
    }

    public static Migration migration4To5() {
        return MIGRATION_4_5;
    }

    public static Migration migration5To6() {
        return MIGRATION_5_6;
    }

    public static String[] migration5To6Statements() {
        return MIGRATION_5_6_STATEMENTS.clone();
    }

    static final String[] MIGRATION_6_7_STATEMENTS = {
            "ALTER TABLE expenses ADD COLUMN toLedgerId INTEGER"
    };

    private static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            for (String statement : MIGRATION_6_7_STATEMENTS) {
                db.execSQL(statement);
            }
        }
    };

    public static Migration migration6To7() {
        return MIGRATION_6_7;
    }

    public static String[] migration6To7Statements() {
        return MIGRATION_6_7_STATEMENTS.clone();
    }

    static final String[] MIGRATION_7_8_STATEMENTS = {
            "ALTER TABLE expenses ADD COLUMN tags TEXT",
            "CREATE TABLE IF NOT EXISTS `expense_images` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`expenseId` INTEGER NOT NULL, `uri` TEXT, `sortOrder` INTEGER NOT NULL, "
                    + "`createdAt` TEXT)",
            "CREATE INDEX IF NOT EXISTS `index_expense_images_expenseId` ON `expense_images` (`expenseId`)"
    };

    private static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            for (String statement : MIGRATION_7_8_STATEMENTS) {
                db.execSQL(statement);
            }
        }
    };

    public static Migration migration7To8() {
        return MIGRATION_7_8;
    }

    public static String[] migration7To8Statements() {
        return MIGRATION_7_8_STATEMENTS.clone();
    }

    static final String[] MIGRATION_8_9_STATEMENTS = {
            "CREATE TABLE expenses_v9 (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "ledgerId INTEGER NOT NULL, category TEXT, amountCents INTEGER NOT NULL, type INTEGER NOT NULL, "
                    + "date INTEGER, note TEXT, accountName TEXT, source TEXT, status TEXT, createdAt TEXT, "
                    + "updatedAt TEXT, toLedgerId INTEGER, tags TEXT)",
            "DROP TABLE expenses",
            "ALTER TABLE expenses_v9 RENAME TO expenses",
            "CREATE INDEX index_expenses_ledgerId_date ON expenses(ledgerId, date)",
            "CREATE INDEX index_expenses_ledgerId_type_date ON expenses(ledgerId, type, date)",
            "CREATE TABLE sync_checkpoint (scope TEXT NOT NULL PRIMARY KEY, state TEXT NOT NULL)"
    };

    private static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            db.execSQL(MIGRATION_8_9_STATEMENTS[0]);
            // 逐笔使用与新写入相同的十进制舍入，避免 SQLite 的 1.005 * 100 二进制误差。
            try (android.database.Cursor rows = db.query("SELECT id, amount FROM expenses");
                 androidx.sqlite.db.SupportSQLiteStatement insert = db.compileStatement(
                         "INSERT INTO expenses_v9 SELECT id, ledgerId, category, ?, type, date, note, "
                         + "accountName, source, status, createdAt, updatedAt, toLedgerId, tags FROM expenses WHERE id=?")) {
                while (rows.moveToNext()) {
                    double amount = rows.getDouble(1);
                    if (!Double.isFinite(amount)) throw new IllegalStateException("无法迁移无效金额");
                    insert.bindLong(1, com.example.recordexpenses.domain.MoneyMath.toCents(amount));
                    insert.bindLong(2, rows.getLong(0));
                    insert.executeInsert();
                }
            } catch (java.io.IOException error) {
                throw new IllegalStateException("迁移金额失败", error);
            }
            for (int i = 1; i < MIGRATION_8_9_STATEMENTS.length; i++) {
                db.execSQL(MIGRATION_8_9_STATEMENTS[i]);
            }
        }
    };

    public static Migration migration8To9() { return MIGRATION_8_9; }

    private static final String[] MIGRATION_9_10_STATEMENTS = new String[] {
            "CREATE TABLE IF NOT EXISTS `asset_openings` (`ledgerId` INTEGER NOT NULL, `name` TEXT NOT NULL, `cents` INTEGER NOT NULL, `fallback` INTEGER NOT NULL, PRIMARY KEY(`ledgerId`, `name`))"
    };

    public static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            for (String statement : MIGRATION_9_10_STATEMENTS) {
                db.execSQL(statement);
            }
        }
    };

    public static String[] migration9To10Statements() {
        return MIGRATION_9_10_STATEMENTS.clone();
    }
    public static String[] migration8To9Statements() {
        return MIGRATION_8_9_STATEMENTS.clone();
    }

    public static synchronized AppDatabase getDatabase(Context context) {
        if (database == null) {
            Context appContext = context.getApplicationContext();
            database = Room.databaseBuilder(appContext,
                            AppDatabase.class, "expenses_database")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                    .build();
            seedDefaultsIfNeeded(database, appContext);
            purgeExpiredRecycleBin(appContext);
        }
        return database;
    }

    /** 数据库首用时清理回收站过期快照（复用种子线程，避免裸线程）。 */
    private static void purgeExpiredRecycleBin(Context context) {
        SEED_EXECUTOR.execute(() -> {
            try {
                new com.example.recordexpenses.ExpenseRepository(context).purgeExpired();
            } catch (Exception e) {
                android.util.Log.w("DatabaseProvider", "Failed to purge expired recycle bin items", e);
            }
        });
    }

    private static void addColumnIfMissing(SupportSQLiteDatabase db, String tableName, String columnName,
                                           String columnDefinition) {
        SupportSQLiteQuery query = new SimpleSQLiteQuery("PRAGMA table_info(" + tableName + ")");
        try (android.database.Cursor cursor = db.query(query)) {
            int nameIndex = cursor.getColumnIndex("name");
            while (cursor.moveToNext()) {
                if (columnName.equals(cursor.getString(nameIndex))) {
                    return;
                }
            }
        }
        db.execSQL("ALTER TABLE " + tableName + " ADD COLUMN " + columnName + " " + columnDefinition);
    }

    private static void rebuildExpensesTable(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS expenses_new ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "ledgerId INTEGER NOT NULL, "
                + "category TEXT, "
                + "amount REAL NOT NULL, "
                + "type INTEGER NOT NULL, "
                + "date INTEGER, "
                + "note TEXT, "
                + "accountName TEXT, "
                + "source TEXT, "
                + "status TEXT, "
                + "createdAt TEXT, "
                + "updatedAt TEXT)");

        Set<String> columns = getColumnNames(db, "expenses");
        String ledgerIdExpr = columns.contains("ledgerId") ? "COALESCE(ledgerId, 1)" : "1";
        String accountNameExpr = columns.contains("accountName") ? "accountName" : "NULL";
        // 旧行没有来源/状态列时，沿用实体对新行的默认值（与现有迁移测试断言一致），
        // 而不是置 NULL；已存在的列值原样保留。
        String sourceExpr = columns.contains("source") ? "source" : "'manual'";
        String statusExpr = columns.contains("status") ? "status" : "'confirmed'";
        String createdAtExpr = columns.contains("createdAt") ? "createdAt" : "NULL";
        String updatedAtExpr = columns.contains("updatedAt") ? "updatedAt" : "NULL";

        db.execSQL("INSERT INTO expenses_new("
                + "id, ledgerId, category, amount, type, date, note, "
                + "accountName, source, status, createdAt, updatedAt"
                + ") SELECT "
                + "id, "
                + ledgerIdExpr + ", "
                + "category, "
                + "amount, "
                + "type, "
                + "date, "
                + "note, "
                + accountNameExpr + ", "
                + sourceExpr + ", "
                + statusExpr + ", "
                + createdAtExpr + ", "
                + updatedAtExpr + " "
                + "FROM expenses");

        db.execSQL("DROP TABLE expenses");
        db.execSQL("ALTER TABLE expenses_new RENAME TO expenses");
    }

    private static Set<String> getColumnNames(SupportSQLiteDatabase db, String tableName) {
        Set<String> columns = new HashSet<>();
        SupportSQLiteQuery query = new SimpleSQLiteQuery("PRAGMA table_info(" + tableName + ")");
        try (android.database.Cursor cursor = db.query(query)) {
            int nameIndex = cursor.getColumnIndex("name");
            while (cursor.moveToNext()) {
                columns.add(cursor.getString(nameIndex));
            }
        }
        return columns;
    }

    private static void seedDefaultsIfNeeded(AppDatabase database, Context context) {
        SEED_EXECUTOR.execute(() -> {
            seedDefaultCategoriesIfNeeded(database.categoryDao(), database);
            seedDefaultLedgerIfNeeded(database);
            resyncDriftedCategoryIcons(database, context);
        });
    }

    private static final String MAINTENANCE_PREFS = "database_maintenance";
    private static final String KEY_RESYNCED_ICON_IDS = "resynced_icon_ids";

    /**
     * 库内持久化的 iconResId 是写入时的资源 ID 数值，自定义资源（餐饮/购物/交通图标）
     * 的 ID 会随构建漂移，导致老数据显示成错误图标甚至空白。这里在启动时比对当前
     * 构建的自定义图标 ID 签名：签名变化（或首次运行）才把默认分类按名称重映射为
     * 当前构建的图标，避免覆盖用户在正常使用中自行选择的图标。
     */
    private static void resyncDriftedCategoryIcons(AppDatabase database, Context context) {
        String currentSignature = CategoryCatalog.customIconIdsSignature();
        android.content.SharedPreferences prefs =
                context.getSharedPreferences(MAINTENANCE_PREFS, Context.MODE_PRIVATE);
        if (currentSignature.equals(prefs.getString(KEY_RESYNCED_ICON_IDS, null))) {
            return;
        }
        try {
            database.runInTransaction(() -> {
                for (Category category : database.categoryDao().getAllCategories()) {
                    Integer canonical = CategoryCatalog.findDefaultIconId(category.getName(), category.getType());
                    if (canonical != null && canonical.intValue() != category.getIconResId()) {
                        category.setIconResId(canonical);
                        database.categoryDao().updateCategory(category);
                    }
                }
            });
            prefs.edit().putString(KEY_RESYNCED_ICON_IDS, currentSignature).apply();
        } catch (Exception e) {
            android.util.Log.w("DatabaseProvider", "Failed to resync drifted category icons", e);
        }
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

    private static void seedDefaultLedgerIfNeeded(AppDatabase database) {
        // 事务内原子「检查-插入」：与 resolveActiveLedgerId 的兜底创建互斥，
        // 首启时两个线程同时看到空表也不会插出两条默认账本
        database.runInTransaction(() -> {
            if (database.ledgerDao().countLedgers() > 0) {
                return;
            }
            String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            database.ledgerDao().insertLedger(new Ledger("个人账本", 1, now, now));
        });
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
