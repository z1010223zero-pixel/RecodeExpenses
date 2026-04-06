package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.recordexpenses.model.Category;

import java.util.List;

@Dao
public interface CategoryDao {
    @Insert
    void insertCategory(Category category);

    @Update
    void updateCategory(Category category);
    
    @Query("SELECT * FROM categories WHERE type = :type ORDER BY sortOrder ASC, id ASC")
    List<Category> getCategoriesByType(int type);
    
    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, id ASC")
    List<Category> getAllCategories();
    
    @Query("SELECT * FROM categories WHERE name = :name AND type = :type")
    Category getCategoryByNameAndType(String name, int type);

    @Query("SELECT COUNT(*) FROM categories")
    int countCategories();

    @Query("SELECT COUNT(*) FROM categories WHERE type = :type AND name = :name AND id != :excludeId")
    int countByTypeAndNameExcludeId(int type, String name, long excludeId);

    @Query("DELETE FROM categories WHERE id = :id")
    void deleteCategoryById(long id);
}
