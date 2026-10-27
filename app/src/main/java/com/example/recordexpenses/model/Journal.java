package com.example.recordexpenses.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "journals", indices = {
        @Index(value = {"journalDate", "kind"}),
        @Index(value = {"kind", "updatedAt"})
})
public class Journal {
    public static final String KIND_DIARY = "diary";
    public static final String KIND_INSPIRATION = "inspiration";

    @PrimaryKey(autoGenerate = true)
    private long id;

    @NonNull
    private String journalDate;
    @NonNull
    private String kind;
    private String mood;
    private String content;
    private String createdAt;
    private String updatedAt;

    public Journal(@NonNull String journalDate, @NonNull String kind, String mood, String content, String createdAt, String updatedAt) {
        this.journalDate = journalDate;
        this.kind = kind;
        this.mood = mood;
        this.content = content;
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
    public String getJournalDate() {
        return journalDate;
    }

    public void setJournalDate(@NonNull String journalDate) {
        this.journalDate = journalDate;
    }

    @NonNull
    public String getKind() {
        return kind;
    }

    public void setKind(@NonNull String kind) {
        this.kind = kind;
    }

    public String getMood() {
        return mood;
    }

    public void setMood(String mood) {
        this.mood = mood;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }
}
