package com.example.recordexpenses.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;

@Entity(tableName = "asset_openings", primaryKeys = {"ledgerId", "name"})
public class AssetOpening {
    public long ledgerId;
    @NonNull public String name;
    public long cents;
    public boolean fallback;

    public AssetOpening(long ledgerId, @NonNull String name, long cents, boolean fallback) {
        this.ledgerId = ledgerId;
        this.name = name;
        this.cents = cents;
        this.fallback = fallback;
    }
}
