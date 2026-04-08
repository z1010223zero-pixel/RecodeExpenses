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
}
