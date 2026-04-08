package com.example.recordexpenses.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "ledgers")
public class Ledger {
    @PrimaryKey(autoGenerate = true)
    private long id;

    private String name;
    private int isDefault;
    private String createdAt;
    private String updatedAt;

    public Ledger(String name, int isDefault, String createdAt, String updatedAt) {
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
