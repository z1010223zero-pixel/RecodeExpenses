package com.example.recordexpenses;

import android.content.Context;

import com.example.recordexpenses.dao.CategoryDao;
import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Category;

import java.util.List;

public class CategoryRepository {
    private final CategoryDao categoryDao;

    public CategoryRepository(Context context) {
        this.categoryDao = DatabaseProvider.getDatabase(context).categoryDao();
    }

    public List<Category> getByType(int type) {
        return categoryDao.getCategoriesByType(type);
    }

    public void insert(Category category) {
        categoryDao.insertCategory(category);
    }

    public void update(Category category) {
        categoryDao.updateCategory(category);
    }
}
