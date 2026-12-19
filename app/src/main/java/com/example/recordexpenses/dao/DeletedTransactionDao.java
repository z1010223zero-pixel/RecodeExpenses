package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.example.recordexpenses.model.DeletedTransaction;

import java.util.List;

@Dao
public interface DeletedTransactionDao {
    @Insert
    long insertDeletedTransaction(DeletedTransaction transaction);

    @Query("SELECT * FROM deleted_transactions ORDER BY deletedAt DESC")
    List<DeletedTransaction> listAll();

    @Query("SELECT * FROM deleted_transactions WHERE id = :id LIMIT 1")
    DeletedTransaction getById(long id);

    @Query("UPDATE deleted_transactions SET snapshotJson = :snapshot WHERE id = :id")
    void updateSnapshot(long id, String snapshot);

    @Query("DELETE FROM deleted_transactions WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM deleted_transactions WHERE expireAt < :now")
    void deleteExpired(String now);
}
