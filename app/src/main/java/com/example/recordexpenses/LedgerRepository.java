package com.example.recordexpenses;

import android.content.Context;

import com.example.recordexpenses.dao.LedgerDao;
import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Ledger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LedgerRepository {
    private final LedgerDao ledgerDao;

    public LedgerRepository(Context context) {
        this.ledgerDao = DatabaseProvider.getDatabase(context).ledgerDao();
    }

    public List<Ledger> getAllLedgers() {
        return ledgerDao.getAllLedgers();
    }

    public long ensureDefaultLedgerAndGetId() {
        Ledger ledger = ledgerDao.getDefaultLedger();
        if (ledger != null) {
            return ledger.getId();
        }
        String now = nowText();
        return ledgerDao.insertLedger(new Ledger("个人账本", 1, now, now));
    }

    public long createLedger(String name) {
        String normalized = name == null ? "" : name.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("账本名称不能为空");
        }
        String now = nowText();
        return ledgerDao.insertLedger(new Ledger(normalized, 0, now, now));
    }

    private String nowText() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
    }
}
