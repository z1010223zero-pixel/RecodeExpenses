package com.example.recordexpenses.dao;

import androidx.room.Dao;
import com.example.recordexpenses.model.AssetOpening;
import androidx.room.Insert;
import androidx.room.Query;

import com.example.recordexpenses.model.Ledger;

import java.util.List;

@Dao
public interface LedgerDao {
    @Query("SELECT * FROM asset_openings ORDER BY ledgerId, name")
    List<AssetOpening> getOpenings();

    @Insert
    void insertOpenings(List<AssetOpening> rows);

    @Query("DELETE FROM asset_openings WHERE ledgerId = :ledgerId")
    void deleteOpeningsByLedgerId(long ledgerId);

    @Insert
    long insertLedger(Ledger ledger);

    @Query("SELECT * FROM ledgers ORDER BY isDefault DESC, id ASC")
    List<Ledger> getAllLedgers();

    @Query("SELECT * FROM ledgers WHERE isDefault = 1 LIMIT 1")
    Ledger getDefaultLedger();

    @Query("SELECT COUNT(*) FROM ledgers")
    int countLedgers();

    @Query("SELECT * FROM ledgers WHERE id = :id LIMIT 1")
    Ledger getLedgerById(long id);

    @Query("SELECT * FROM ledgers WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    Ledger findLedgerByNormalizedName(String name);

    @Query("SELECT COUNT(*) FROM ledgers WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) AND id != :excludeId")
    int countByNormalizedNameExcludeId(String name, long excludeId);

    @Query("UPDATE ledgers SET name = :name, updatedAt = :updatedAt WHERE id = :id")
    void renameLedger(long id, String name, String updatedAt);

    @Query("DELETE FROM expense_images WHERE expenseId IN ("
            + "SELECT id FROM expenses WHERE type = 2 AND ("
            + "(ledgerId = :sourceId AND toLedgerId = :targetId) "
            + "OR (ledgerId = :targetId AND toLedgerId = :sourceId) "
            + "OR (ledgerId = :sourceId AND toLedgerId = :sourceId)))")
    void deleteSelfTransferImagesOnMerge(long sourceId, long targetId);

    @Query("DELETE FROM expenses WHERE type = 2 AND ("
            + "(ledgerId = :sourceId AND toLedgerId = :targetId) "
            + "OR (ledgerId = :targetId AND toLedgerId = :sourceId) "
            + "OR (ledgerId = :sourceId AND toLedgerId = :sourceId))")
    void deleteSelfTransfersOnMerge(long sourceId, long targetId);

    @Query("UPDATE expenses SET ledgerId = :targetId WHERE ledgerId = :sourceId")
    void migrateExpenseLedger(long sourceId, long targetId);

    @Query("UPDATE expenses SET toLedgerId = :targetId WHERE toLedgerId = :sourceId")
    void migrateTransferTargetLedger(long sourceId, long targetId);

    @Query("DELETE FROM ledgers WHERE id = :id")
    void deleteLedgerById(long id);
}
