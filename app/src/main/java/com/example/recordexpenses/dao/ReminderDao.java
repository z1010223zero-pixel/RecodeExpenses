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

    @Query("SELECT * FROM reminders ORDER BY id DESC")
    List<Reminder> listAll();

    @Query("SELECT * FROM reminders WHERE enabled = 1 AND type = 'cycle' ORDER BY id DESC")
    List<Reminder> listEnabledCycles();

    @Query("UPDATE reminders SET enabled = CASE enabled WHEN 1 THEN 0 ELSE 1 END WHERE id = :id")
    void toggleEnabled(long id);

    @Query("DELETE FROM reminders WHERE id = :id")
    void deleteById(long id);
}
