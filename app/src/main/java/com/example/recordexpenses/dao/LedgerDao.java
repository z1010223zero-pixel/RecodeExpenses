package com.example.recordexpenses.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.example.recordexpenses.model.Ledger;

import java.util.List;

@Dao
public interface LedgerDao {
    @Insert
    long insertLedger(Ledger ledger);

    @Query("SELECT * FROM ledgers ORDER BY isDefault DESC, id ASC")
    List<Ledger> getAllLedgers();

    @Query("SELECT * FROM ledgers WHERE isDefault = 1 LIMIT 1")
    Ledger getDefaultLedger();

    @Query("SELECT COUNT(*) FROM ledgers")
    int countLedgers();
}
