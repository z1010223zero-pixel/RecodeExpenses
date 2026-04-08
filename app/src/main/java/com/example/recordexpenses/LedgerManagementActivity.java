package com.example.recordexpenses;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.recordexpenses.model.Ledger;

import java.util.ArrayList;
import java.util.List;

public class LedgerManagementActivity extends AppCompatActivity {

    private ExpenseRepository repository;
    private ProfileStore profileStore;
    private final List<Ledger> ledgers = new ArrayList<>();
    private final List<String> ledgerLabels = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ledger_management);

        repository = new ExpenseRepository(this);
        profileStore = new ProfileStore(this);

        ListView listView = findViewById(R.id.lv_ledgers);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, ledgerLabels);
        listView.setAdapter(adapter);

        findViewById(R.id.action_back).setOnClickListener(v -> finish());
        findViewById(R.id.action_add).setOnClickListener(v -> showAddLedgerDialog());

        listView.setOnItemClickListener((parent, view, position, id) -> switchLedger(position));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadLedgers();
    }

    private void loadLedgers() {
        new Thread(() -> {
            List<Ledger> loaded = repository.getAllLedgers();
            long activeLedgerId = repository.resolveActiveLedgerId();

            List<String> labels = new ArrayList<>();
            for (Ledger ledger : loaded) {
                String suffix = ledger.getId() == activeLedgerId ? getString(R.string.ledger_current_suffix) : "";
                labels.add(ledger.getName() + suffix);
            }

            runOnUiThread(() -> {
                ledgers.clear();
                ledgers.addAll(loaded);
                ledgerLabels.clear();
                ledgerLabels.addAll(labels);
                adapter.notifyDataSetChanged();
            });
        }).start();
    }

    private void showAddLedgerDialog() {
        EditText input = new EditText(this);
        input.setHint(R.string.ledger_name_hint);

        new AlertDialog.Builder(this)
                .setTitle(R.string.ledger_add)
                .setView(input)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    addLedger(name);
                })
                .show();
    }

    private void addLedger(String name) {
        new Thread(() -> {
            try {
                long createdId = repository.createLedger(name);
                profileStore.setActiveLedgerId(createdId);
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.ledger_add_success, Toast.LENGTH_SHORT).show();
                    loadLedgers();
                });
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, exception.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void switchLedger(int position) {
        if (position < 0 || position >= ledgers.size()) {
            return;
        }
        Ledger target = ledgers.get(position);
        new Thread(() -> {
            repository.setActiveLedger(target.getId());
            runOnUiThread(() -> {
                Toast.makeText(this, getString(R.string.ledger_switch_success, target.getName()), Toast.LENGTH_SHORT).show();
                loadLedgers();
            });
        }).start();
    }
}
