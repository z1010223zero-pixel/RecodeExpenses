package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import com.example.recordexpenses.model.SyncCheckpoint;

@Dao
public interface SyncCheckpointDao {
    @Query("SELECT state FROM sync_checkpoint WHERE scope = :scope")
    String read(String scope);

    @Query("DELETE FROM sync_checkpoint WHERE scope = :scope")
    void delete(String scope);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void save(SyncCheckpoint checkpoint);
}
