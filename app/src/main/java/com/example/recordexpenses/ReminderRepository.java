package com.example.recordexpenses;

import android.content.Context;

import com.example.recordexpenses.dao.ReminderDao;
import com.example.recordexpenses.database.AppDatabase;
import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Reminder;

import java.util.List;

public class ReminderRepository {

    private final Context context;

    public ReminderRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public List<Reminder> listAll() {
        return reminderDao().listAll();
    }

    public List<Reminder> listEnabledCycles() {
        return reminderDao().listEnabledCycles();
    }

    public long insert(Reminder reminder) {
        return reminderDao().insertReminder(reminder);
    }

    public void toggle(long id) {
        reminderDao().toggleEnabled(id);
    }

    public void delete(long id) {
        reminderDao().deleteById(id);
    }

    private ReminderDao reminderDao() {
        AppDatabase database = DatabaseProvider.getDatabase(context);
        return database.reminderDao();
    }
}
