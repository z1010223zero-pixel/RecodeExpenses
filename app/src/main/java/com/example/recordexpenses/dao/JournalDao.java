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

    @Query("SELECT * FROM journals WHERE journalDate = :date LIMIT 1")
    Journal getByDate(String date);

    @Query("SELECT * FROM journals WHERE journalDate BETWEEN :startDate AND :endDate ORDER BY journalDate ASC")
    List<Journal> listByDateRange(String startDate, String endDate);
}
