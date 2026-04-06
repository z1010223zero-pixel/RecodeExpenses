package com.example.recordexpenses.database;

import android.content.Context;

import androidx.room.Room;

public class DatabaseProvider {
    private static AppDatabase database;
    
    public static synchronized AppDatabase getDatabase(Context context) {
        if (database == null) {
            database = Room.databaseBuilder(context.getApplicationContext(),
                    AppDatabase.class, "expenses_database")
                    .build();
        }
        return database;
    }
}
