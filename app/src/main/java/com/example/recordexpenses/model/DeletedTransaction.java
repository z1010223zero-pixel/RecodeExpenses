package com.example.recordexpenses.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "deleted_transactions")
public class DeletedTransaction {
    @PrimaryKey(autoGenerate = true)
    private long id;

    private long originTransactionId;
    private String snapshotJson;
    private String deletedAt;
    private String expireAt;

    public DeletedTransaction(long originTransactionId, String snapshotJson, String deletedAt, String expireAt) {
        this.originTransactionId = originTransactionId;
        this.snapshotJson = snapshotJson;
        this.deletedAt = deletedAt;
        this.expireAt = expireAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getOriginTransactionId() {
        return originTransactionId;
    }

    public void setOriginTransactionId(long originTransactionId) {
        this.originTransactionId = originTransactionId;
    }

    public String getSnapshotJson() {
        return snapshotJson;
    }

    public void setSnapshotJson(String snapshotJson) {
        this.snapshotJson = snapshotJson;
    }

    public String getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(String deletedAt) {
        this.deletedAt = deletedAt;
    }

    public String getExpireAt() {
        return expireAt;
    }

    public void setExpireAt(String expireAt) {
        this.expireAt = expireAt;
    }
}
