package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.example.recordexpenses.model.Category;

import java.util.List;

@Dao
public interface CategoryDao {
    @Insert
    void insertCategory(Category category);
    
    @Query("SELECT * FROM categories WHERE type = :type")
    List<Category> getCategoriesByType(int type);
    
    @Query("SELECT * FROM categories")
    List<Category> getAllCategories();
    
    @Query("SELECT * FROM categories WHERE name = :name AND type = :type")
    Category getCategoryByNameAndType(String name, int type);
}