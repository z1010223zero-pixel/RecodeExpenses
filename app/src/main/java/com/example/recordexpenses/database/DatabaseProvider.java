package com.example.recordexpenses.database;

import android.content.Context;

import androidx.room.Room;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.recordexpenses.CategoryCatalog;
import com.example.recordexpenses.dao.CategoryDao;
import com.example.recordexpenses.model.Category;

import java.util.List;

public class DatabaseProvider {
    private static AppDatabase database;
    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE categories ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0");
        }
    };
    
    public static synchronized AppDatabase getDatabase(Context context) {
        if (database == null) {
            database = Room.databaseBuilder(context.getApplicationContext(),
                    AppDatabase.class, "expenses_database")
                    .addMigrations(MIGRATION_1_2)
                    .build();
            seedDefaultCategoriesIfNeeded(database);
        }
        return database;
    }

    private static void seedDefaultCategoriesIfNeeded(AppDatabase database) {
        new Thread(() -> {
            CategoryDao categoryDao = database.categoryDao();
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
        }).start();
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
