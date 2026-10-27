package com.example.recordexpenses;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.domain.CycleReminderPolicy;
import com.example.recordexpenses.model.Reminder;
import com.example.recordexpenses.ui.CycleReminderViewModel;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CycleReminderActivity extends AppCompatActivity {

    private CycleReminderViewModel viewModel;
    private final List<Reminder> reminders = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private TextView tvEmptyHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cycle_reminders);

        AppContainer container = ((RecordExpensesApp) getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, container.getViewModelFactory())
                .get(CycleReminderViewModel.class);

        ListView listView = findViewById(R.id.lv_reminders);
        tvEmptyHint = findViewById(R.id.tv_empty_hint);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels);
        listView.setAdapter(adapter);

        findViewById(R.id.action_back).setOnClickListener(v -> finish());
        findViewById(R.id.action_add).setOnClickListener(v -> showAddDialog());
        listView.setOnItemClickListener((parent, view, position, id) -> toggleReminder(position));
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            confirmDelete(position);
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadReminders();
    }

    private void loadReminders() {
        viewModel.loadReminders(loaded -> {
            reminders.clear();
            reminders.addAll(loaded);
            labels.clear();
            for (Reminder reminder : reminders) {
                labels.add(buildLabel(reminder));
            }
            adapter.notifyDataSetChanged();
            tvEmptyHint.setVisibility(reminders.isEmpty() ? View.VISIBLE : View.GONE);
        }, error -> Toast.makeText(this, "提醒加载失败，请重试", Toast.LENGTH_SHORT).show());
    }

    private String buildLabel(Reminder reminder) {
        CycleReminderPolicy.CycleSpec spec = CycleReminderPolicy.decode(reminder.getPayload());
        if (spec == null) {
            return getString(R.string.cycle_reminder_invalid_payload);
        }
        String cadence = spec.getKind() == CycleReminderPolicy.Kind.DAY_OF_MONTH
                ? getString(R.string.cycle_reminder_desc_month, spec.getValue())
                : getString(R.string.cycle_reminder_desc_interval, spec.getValue());
        String label = spec.getName() + " · " + cadence;
        if (reminder.getEnabled() != 1) {
            label += getString(R.string.cycle_reminder_disabled_suffix);
        }
        return label;
    }

    private void toggleReminder(int position) {
        if (position < 0 || position >= reminders.size()) {
            return;
        }
        Reminder target = reminders.get(position);
        viewModel.toggleReminder(target.getId(), () -> {
            Toast.makeText(this,
                    target.getEnabled() == 1
                            ? R.string.cycle_reminder_toggle_off
                            : R.string.cycle_reminder_toggle_on,
                    Toast.LENGTH_SHORT).show();
            loadReminders();
        }, error -> Toast.makeText(this, "操作失败，请重试", Toast.LENGTH_SHORT).show());
    }

    private void confirmDelete(int position) {
        if (position < 0 || position >= reminders.size()) {
            return;
        }
        Reminder target = reminders.get(position);
        new AlertDialog.Builder(this)
                .setTitle(R.string.cycle_reminder_delete_title)
                .setMessage(getString(R.string.cycle_reminder_delete_message, buildLabel(target)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> viewModel.deleteReminder(
                        target.getId(), this::loadReminders,
                        error -> Toast.makeText(this, "删除失败，请重试", Toast.LENGTH_SHORT).show()))
                .show();
    }

    private void showAddDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_cycle_reminder, null, false);
        EditText etName = dialogView.findViewById(R.id.et_reminder_name);
        Spinner spinnerKind = dialogView.findViewById(R.id.spinner_cycle_kind);
        EditText etValue = dialogView.findViewById(R.id.et_cycle_value);
        EditText etNote = dialogView.findViewById(R.id.et_reminder_note);

        ArrayAdapter<String> kindAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                Arrays.asList(
                        getString(R.string.cycle_reminder_kind_month),
                        getString(R.string.cycle_reminder_kind_interval)));
        kindAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerKind.setAdapter(kindAdapter);
        spinnerKind.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                etValue.setHint(position == 0
                        ? R.string.cycle_reminder_value_month_hint
                        : R.string.cycle_reminder_value_interval_hint);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        new AlertDialog.Builder(this)
                .setTitle(R.string.cycle_reminder_add)
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, R.string.cycle_reminder_name_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int value;
                    try {
                        value = Integer.parseInt(etValue.getText().toString().trim());
                    } catch (NumberFormatException exception) {
                        value = -1;
                    }
                    CycleReminderPolicy.Kind kind = spinnerKind.getSelectedItemPosition() == 0
                            ? CycleReminderPolicy.Kind.DAY_OF_MONTH
                            : CycleReminderPolicy.Kind.INTERVAL_DAYS;
                    int maxValue = kind == CycleReminderPolicy.Kind.DAY_OF_MONTH ? 28 : 365;
                    if (value < 1 || value > maxValue) {
                        Toast.makeText(this, getString(R.string.cycle_reminder_invalid_value, maxValue),
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String note = etNote.getText().toString().trim();
                    String anchorDate = kind == CycleReminderPolicy.Kind.INTERVAL_DAYS
                            ? new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date())
                            : null;
                    viewModel.addReminder(name, kind, value, note, anchorDate, () -> {
                        Toast.makeText(this, R.string.cycle_reminder_add_success, Toast.LENGTH_SHORT).show();
                        loadReminders();
                    }, error -> Toast.makeText(this, "保存失败，请重试", Toast.LENGTH_SHORT).show());
                })
                .show();
    }
}
