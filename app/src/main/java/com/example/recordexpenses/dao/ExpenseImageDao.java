package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.example.recordexpenses.model.ExpenseImage;

import java.util.List;

@Dao
public interface ExpenseImageDao {
    @Query("DELETE FROM expense_images WHERE id = :id AND expenseId = :owner AND uri IS :oldUri")
    int removeBroken(long id, long owner, String oldUri);

    @Query("UPDATE expense_images SET uri = :uri WHERE id = :id AND expenseId = :owner AND uri IS :oldUri")
    int replaceBroken(long id, long owner, String oldUri, String uri);

    @Insert
    void insertExpenseImages(List<ExpenseImage> images);

    @Query("SELECT * FROM expense_images WHERE expenseId = :expenseId ORDER BY sortOrder ASC, id ASC")
    List<ExpenseImage> getByExpenseId(long expenseId);

    @Query("SELECT * FROM expense_images ORDER BY expenseId, sortOrder, id")
    List<ExpenseImage> getAllImages();

    @Query("DELETE FROM expense_images WHERE expenseId = :expenseId")
    void deleteByExpenseId(long expenseId);
}
