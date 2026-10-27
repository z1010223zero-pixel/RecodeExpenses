package com.example.recordexpenses;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.model.Ledger;
import com.example.recordexpenses.ui.LedgerManagementViewModel;

import java.util.ArrayList;
import java.util.List;

public class LedgerManagementActivity extends AppCompatActivity {

    private LedgerManagementViewModel viewModel;
    private final List<Ledger> ledgers = new ArrayList<>();
    private final List<String> ledgerLabels = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ledger_management);

        AppContainer container = ((RecordExpensesApp) getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, container.getViewModelFactory())
                .get(LedgerManagementViewModel.class);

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
        viewModel.loadLedgers(bundle -> {
            ledgers.clear();
            ledgers.addAll(bundle.getLedgers());
            ledgerLabels.clear();
            for (Ledger ledger : bundle.getLedgers()) {
                String suffix = ledger.getId() == bundle.getActiveLedgerId()
                        ? getString(R.string.ledger_current_suffix) : "";
                ledgerLabels.add(ledger.getName() + suffix);
            }
            adapter.notifyDataSetChanged();
        }, error -> Toast.makeText(this, "账本加载失败，请重试", Toast.LENGTH_SHORT).show());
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
        viewModel.addLedger(name, () -> {
            Toast.makeText(this, R.string.ledger_add_success, Toast.LENGTH_SHORT).show();
            loadLedgers();
        }, error -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void switchLedger(int position) {
        if (position < 0 || position >= ledgers.size()) {
            return;
        }
        Ledger target = ledgers.get(position);
        viewModel.switchLedger(target.getId(), () -> {
            Toast.makeText(this, getString(R.string.ledger_switch_success, target.getName()), Toast.LENGTH_SHORT).show();
            loadLedgers();
        }, error -> Toast.makeText(this, "切换账本失败，请重试", Toast.LENGTH_SHORT).show());
    }
}
