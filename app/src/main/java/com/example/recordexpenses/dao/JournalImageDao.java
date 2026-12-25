package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.example.recordexpenses.model.JournalImage;

import java.util.List;

@Dao
public interface JournalImageDao {
    @Query("SELECT * FROM journal_images ORDER BY journalId, sortOrder, id")
    List<JournalImage> getAllImages();

    @Query("DELETE FROM journal_images WHERE id = :id AND journalId = :owner AND uri IS :oldUri")
    int removeBroken(long id, long owner, String oldUri);

    @Query("UPDATE journal_images SET uri = :uri WHERE id = :id AND journalId = :owner AND uri IS :oldUri")
    int replaceBroken(long id, long owner, String oldUri, String uri);

    @Insert
    void insertJournalImage(JournalImage image);

    @Query("SELECT * FROM journal_images WHERE journalId = :journalId ORDER BY sortOrder ASC, id ASC")
    List<JournalImage> getByJournalId(long journalId);

    @Query("SELECT * FROM journal_images WHERE journalId IN (:journalIds) ORDER BY sortOrder ASC, id ASC")
    List<JournalImage> getByJournalIds(List<Long> journalIds);

    @Query("SELECT COUNT(*) FROM journal_images WHERE journalId = :journalId")
    int countByJournalId(long journalId);

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM journal_images WHERE journalId = :journalId")
    int getMaxSortOrder(long journalId);

    @Query("DELETE FROM journal_images WHERE journalId = :journalId")
    void deleteByJournalId(long journalId);
}
