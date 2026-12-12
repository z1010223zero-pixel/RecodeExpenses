package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.recordexpenses.model.Expense;

import java.util.Date;
import java.util.List;

@Dao
public interface ExpenseDao {
    @Insert
    long insertExpense(Expense expense);

    @Update
    void updateExpense(Expense expense);

    @Query("SELECT * FROM expenses ORDER BY date DESC")
    List<Expense> getAllExpenses();

    @Query("SELECT * FROM expenses WHERE ledgerId = :ledgerId ORDER BY date DESC")
    List<Expense> getAllExpensesByLedger(long ledgerId);

    @Query("SELECT * FROM expenses WHERE type = :type ORDER BY date DESC")
    List<Expense> getExpensesByType(int type);

    @Query("SELECT * FROM expenses WHERE date BETWEEN :startDate AND :endDate ORDER BY date DESC")
    List<Expense> getExpensesByDateRange(Date startDate, Date endDate);

    @Query("SELECT * FROM expenses WHERE ledgerId = :ledgerId AND date BETWEEN :startDate AND :endDate ORDER BY date DESC")
    List<Expense> getExpensesByLedgerAndDateRange(long ledgerId, Date startDate, Date endDate);

    @Query("SELECT * FROM expenses WHERE type = :type AND date BETWEEN :startDate AND :endDate ORDER BY date DESC")
    List<Expense> getExpensesByTypeAndDateRange(int type, Date startDate, Date endDate);

    @Query("SELECT * FROM expenses WHERE ledgerId = :ledgerId AND type = :type AND date BETWEEN :startDate AND :endDate ORDER BY date DESC")
    List<Expense> getExpensesByLedgerTypeAndDateRange(long ledgerId, int type, Date startDate, Date endDate);

    @Query("SELECT SUM(amountCents) / 100.0 FROM expenses WHERE type = :type AND date BETWEEN :startDate AND :endDate")
    Double getTotalAmountByType(int type, Date startDate, Date endDate);

    @Query("SELECT SUM(amountCents) / 100.0 FROM expenses WHERE ledgerId = :ledgerId AND type = :type AND date BETWEEN :startDate AND :endDate")
    Double getTotalAmountByLedgerAndType(long ledgerId, int type, Date startDate, Date endDate);

    @Query("SELECT COALESCE(SUM(amountCents) / 100.0, 0) FROM expenses WHERE ledgerId = :ledgerId AND type = :type AND category = :category AND date BETWEEN :startDate AND :endDate")
    double sumAmountByLedgerTypeAndCategory(long ledgerId, int type, String category, Date startDate, Date endDate);

    @Query("SELECT category, MAX(date) AS lastUsedAt FROM expenses WHERE ledgerId = :ledgerId AND type = :type GROUP BY category ORDER BY lastUsedAt DESC LIMIT :limit")
    List<RecentCategoryUse> recentCategoryNames(long ledgerId, int type, int limit);

    @Query("SELECT note, category FROM expenses WHERE ledgerId = :ledgerId AND type = :type AND note IS NOT NULL AND note != '' ORDER BY date DESC LIMIT :limit")
    List<NoteCategoryPair> recentNoteCategoryPairs(long ledgerId, int type, int limit);

    @Query("SELECT category, SUM(amountCents) / 100.0 as total FROM expenses WHERE type = :type AND date BETWEEN :startDate AND :endDate GROUP BY category ORDER BY total DESC")
    List<CategoryStat> getCategoryStatsByType(int type, Date startDate, Date endDate);

    @Query("SELECT category, SUM(amountCents) / 100.0 as total FROM expenses WHERE ledgerId = :ledgerId AND type = :type AND date BETWEEN :startDate AND :endDate GROUP BY category ORDER BY total DESC")
    List<CategoryStat> getCategoryStatsByLedgerAndType(long ledgerId, int type, Date startDate, Date endDate);

    @Query("UPDATE expenses SET category = :newName WHERE type = :type AND category = :oldName")
    void updateCategoryName(int type, String oldName, String newName);

    @Query("UPDATE expenses SET category = :targetName WHERE type = :type AND category = :sourceName")
    void replaceCategoryName(int type, String sourceName, String targetName);

    @Query("DELETE FROM expenses WHERE id = :id")
    void deleteExpense(long id);
}
