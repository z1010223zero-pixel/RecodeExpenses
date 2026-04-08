package com.example.recordexpenses.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "reminders")
public class Reminder {
    @PrimaryKey(autoGenerate = true)
    private long id;

    private String type;
    private String timeOfDay;
    private String cronExpr;
    private int enabled;
    private String payload;

    public Reminder(String type, String timeOfDay, String cronExpr, int enabled, String payload) {
        this.type = type;
        this.timeOfDay = timeOfDay;
        this.cronExpr = cronExpr;
        this.enabled = enabled;
        this.payload = payload;
    }

    public long getId() {
        return id;
    }

    public String getType() {
        return type;
    }

    public String getTimeOfDay() {
        return timeOfDay;
    }

    public String getCronExpr() {
        return cronExpr;
    }

    public int getEnabled() {
        return enabled;
    }

    public String getPayload() {
        return payload;
    }
}
