package com.example.recordexpenses.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "journal_images")
public class JournalImage {
    @PrimaryKey(autoGenerate = true)
    private long id;

    private long journalId;
    private String uri;
    private int sortOrder;
    private String createdAt;

    public JournalImage(long journalId, String uri, int sortOrder, String createdAt) {
        this.journalId = journalId;
        this.uri = uri;
        this.sortOrder = sortOrder;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public long getJournalId() {
        return journalId;
    }

    public String getUri() {
        return uri;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public String getCreatedAt() {
        return createdAt;
    }
}
