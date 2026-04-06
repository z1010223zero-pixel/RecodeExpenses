package com.example.recordexpenses;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Switch;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {

    private ProfileStore profileStore;
    private DataTransferManager dataTransferManager;
    private ActivityResultLauncher<String> exportLauncher;
    private ActivityResultLauncher<String[]> importLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        profileStore = new ProfileStore(this);
        dataTransferManager = new DataTransferManager(this);
        initLaunchers();
        initView();
    }

    private void initLaunchers() {
        exportLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("application/vnd.ms-excel"), this::handleExport);
        importLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handleImport);
    }

    private void initView() {
        findViewById(R.id.action_back).setOnClickListener(v -> finish());

        Switch switchReminder = findViewById(R.id.switch_reminder);
        Switch switchSecurity = findViewById(R.id.switch_security);
        switchReminder.setChecked(profileStore.isReminderEnabled());
        switchSecurity.setChecked(profileStore.isSecurityEnabled());

        switchReminder.setOnCheckedChangeListener((buttonView, isChecked) -> profileStore.setReminderEnabled(isChecked));
        switchSecurity.setOnCheckedChangeListener((buttonView, isChecked) -> profileStore.setSecurityEnabled(isChecked));

        findViewById(R.id.row_export_excel).setOnClickListener(v -> {
            String filename = "record-expenses-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date()) + ".xls";
            exportLauncher.launch(filename);
        });
        findViewById(R.id.row_import_excel).setOnClickListener(v -> importLauncher.launch(new String[]{
                "application/vnd.ms-excel",
                "application/octet-stream",
                "*/*"
        }));
        findViewById(R.id.row_category_manage).setOnClickListener(v ->
                startActivity(new Intent(this, CategoryManagementActivity.class)));
        findViewById(R.id.row_about_app).setOnClickListener(v ->
                Toast.makeText(this, R.string.placeholder_action, Toast.LENGTH_SHORT).show());
    }

    private void handleExport(Uri uri) {
        if (uri == null) {
            return;
        }
        new Thread(() -> {
            try {
                dataTransferManager.exportToExcel(uri);
                runOnUiThread(() -> Toast.makeText(this, R.string.export_success, Toast.LENGTH_SHORT).show());
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.export_failed) + ": " + exception.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void handleImport(Uri uri) {
        if (uri == null) {
            return;
        }
        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        new Thread(() -> {
            try {
                int count = dataTransferManager.importFromExcel(uri);
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.import_success, count), Toast.LENGTH_SHORT).show());
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.import_failed) + ": " + exception.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }
}
