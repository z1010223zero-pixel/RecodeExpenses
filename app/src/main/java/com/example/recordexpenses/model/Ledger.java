package com.example.recordexpenses.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "ledgers")
public class Ledger {
    @PrimaryKey(autoGenerate = true)
    private long id;

    @NonNull
    private String name;
    private int isDefault;
    private String createdAt;
    private String updatedAt;

    public Ledger(@NonNull String name, int isDefault, String createdAt, String updatedAt) {
        this.name = name;
        this.isDefault = isDefault;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    @NonNull
    public String getName() {
        return name;
    }

    public int getIsDefault() {
        return isDefault;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }
}
