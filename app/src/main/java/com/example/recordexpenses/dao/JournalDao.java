package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.recordexpenses.model.Journal;

import java.util.List;

@Dao
public interface JournalDao {
    @Insert
    long insertJournal(Journal journal);

    @Update
    void updateJournal(Journal journal);

    @Query("SELECT * FROM journals WHERE id = :id LIMIT 1")
    Journal getById(long id);

    @Query("SELECT * FROM journals ORDER BY journalDate ASC, updatedAt ASC")
    List<Journal> getAllJournals();

    @Query("SELECT * FROM journals WHERE journalDate = :date AND kind = :kind ORDER BY updatedAt DESC LIMIT 1")
    Journal getByDateAndKind(String date, String kind);

    @Query("SELECT * FROM journals WHERE journalDate BETWEEN :startDate AND :endDate AND kind = :kind ORDER BY journalDate ASC, updatedAt ASC")
    List<Journal> listByDateRangeAndKind(String startDate, String endDate, String kind);

    @Query("SELECT * FROM journals WHERE kind = :kind ORDER BY updatedAt ASC")
    List<Journal> listByKind(String kind);

    // 用户关键字里的 %/_ 先经调用方转义，ESCAPE '\' 防止通配符误匹配
    @Query("SELECT * FROM journals WHERE content LIKE '%' || :keyword || '%' ESCAPE '\\' ORDER BY updatedAt DESC LIMIT 100")
    List<Journal> searchByContent(String keyword);

    @Query("DELETE FROM journals WHERE id = :id")
    void deleteById(long id);
}
