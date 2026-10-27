package com.example.recordexpenses.model;

import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "journal_images", indices = {
        @Index(value = {"journalId"})
})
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

    public void setId(long id) {
        this.id = id;
    }

    public long getJournalId() {
        return journalId;
    }

    public void setJournalId(long journalId) {
        this.journalId = journalId;
    }

    public String getUri() {
        return uri;
    }

    public void setUri(String uri) {
        this.uri = uri;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
