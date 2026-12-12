package com.example.recordexpenses.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "sync_checkpoint")
public class SyncCheckpoint {
    @PrimaryKey @NonNull public final String scope;
    @NonNull public final String state;

    public SyncCheckpoint(@NonNull String scope, @NonNull String state) {
        this.scope = scope;
        this.state = state;
    }
}
