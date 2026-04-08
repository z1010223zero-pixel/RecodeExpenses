package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.example.recordexpenses.model.Reminder;

import java.util.List;

@Dao
public interface ReminderDao {
    @Insert
    long insertReminder(Reminder reminder);

    @Query("SELECT * FROM reminders WHERE enabled = 1 ORDER BY id DESC")
    List<Reminder> listEnabledReminders();
}
