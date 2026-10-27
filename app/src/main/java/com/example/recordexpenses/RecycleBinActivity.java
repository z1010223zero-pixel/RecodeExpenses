package com.example.recordexpenses;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.model.DeletedTransaction;
import com.example.recordexpenses.ui.RecycleBinViewModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RecycleBinActivity extends AppCompatActivity {

    private RecycleBinViewModel viewModel;
    private final List<DeletedTransaction> records = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private TextView tvEmptyHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recycle_bin);

        AppContainer container = ((RecordExpensesApp) getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, container.getViewModelFactory())
                .get(RecycleBinViewModel.class);

        ListView listView = findViewById(R.id.lv_deleted);
        tvEmptyHint = findViewById(R.id.tv_empty_hint);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels);
        listView.setAdapter(adapter);

        findViewById(R.id.action_back).setOnClickListener(v -> finish());
        listView.setOnItemClickListener((parent, view, position, id) -> showRecordActions(position));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadRecords();
    }

    private void loadRecords() {
        viewModel.loadRecords(loaded -> {
            records.clear();
            records.addAll(loaded);
            labels.clear();
            for (DeletedTransaction record : records) {
                labels.add(buildLabel(record));
            }
            adapter.notifyDataSetChanged();
            tvEmptyHint.setVisibility(records.isEmpty() ? View.VISIBLE : View.GONE);
        }, error -> Toast.makeText(this, "回收站加载失败，请重试", Toast.LENGTH_SHORT).show());
    }

    private String buildLabel(DeletedTransaction record) {
        String deletedAt = record.getDeletedAt() == null ? "" : record.getDeletedAt();
        return "删除于 " + deletedAt + " · " + getString(R.string.recycle_bin_tap_hint);
    }

    private void showRecordActions(int position) {
        if (position < 0 || position >= records.size()) {
            return;
        }
        DeletedTransaction target = records.get(position);
        String expireAt = target.getExpireAt() == null ? "" : target.getExpireAt();
        new AlertDialog.Builder(this)
                .setTitle(R.string.recycle_bin_record_title)
                .setMessage(getString(R.string.recycle_bin_record_message,
                        expireAt.isEmpty() ? "-" : expireAt))
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.recycle_bin_purge, (dialog, which) ->
                        confirmPurge(target))
                .setPositiveButton(R.string.recycle_bin_restore, (dialog, which) ->
                        viewModel.restore(target.getId(), () -> {
                            Toast.makeText(this, R.string.recycle_bin_restored, Toast.LENGTH_SHORT).show();
                            loadRecords();
                        }, error -> Toast.makeText(this,
                                getString(R.string.recycle_bin_restore_failed) + ": " + error.getMessage(),
                                Toast.LENGTH_LONG).show()))
                .show();
    }

    private void confirmPurge(DeletedTransaction target) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.recycle_bin_purge)
                .setMessage(R.string.recycle_bin_purge_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> viewModel.purge(target.getId(), () -> {
                    Toast.makeText(this, R.string.recycle_bin_purged, Toast.LENGTH_SHORT).show();
                    loadRecords();
                }, error -> Toast.makeText(this, "删除失败，请重试", Toast.LENGTH_SHORT).show()))
                .show();
    }
}
