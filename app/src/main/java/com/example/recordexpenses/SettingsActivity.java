package com.example.recordexpenses;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Switch;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {

    private ProfileStore profileStore;
    private DataTransferManager dataTransferManager;
    private ActivityResultLauncher<String> exportLauncher;
    private ActivityResultLauncher<String[]> importLauncher;
    private ActivityResultLauncher<String[]> retryFileLauncher;
    private ActivityResultLauncher<String> errorReportLauncher;
    private final List<String> pendingImportErrors = new ArrayList<>();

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
        exportLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), this::handleExport);
        importLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handleImport);
        retryFileLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handleRetryFileImport);
        errorReportLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/plain"), this::handleExportErrorReport);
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
            String filename = "record-expenses-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date()) + ".csv";
            exportLauncher.launch(filename);
        });
        findViewById(R.id.row_import_excel).setOnClickListener(v -> importLauncher.launch(new String[]{
                "text/csv",
                "text/comma-separated-values",
                "*/*"
        }));
        findViewById(R.id.row_category_manage).setOnClickListener(v ->
                startActivity(new Intent(this, CategoryManagementActivity.class)));
        findViewById(R.id.row_ledger_manage).setOnClickListener(v ->
                startActivity(new Intent(this, LedgerManagementActivity.class)));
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
                List<String> errors = dataTransferManager.getLastImportErrors();
                runOnUiThread(() -> {
                    pendingImportErrors.clear();
                    pendingImportErrors.addAll(errors);

                    String message = getString(R.string.import_success, count);
                    if (errors.isEmpty()) {
                        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                        return;
                    }

                    int previewSize = Math.min(errors.size(), 5);
                    String preview = android.text.TextUtils.join("\n", errors.subList(0, previewSize));
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.import_error_report_title)
                            .setMessage(message + "\n\n" + getString(R.string.import_partial_error, errors.size(), preview))
                            .setPositiveButton(R.string.confirm, null)
                            .setNegativeButton(R.string.retry_failed_rows, (dialog, which) -> retryFailedRows())
                            .setNeutralButton(R.string.import_export_error_report, (dialog, which) -> {
                                String filename = "import-errors-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date()) + ".txt";
                                errorReportLauncher.launch(filename);
                            })
                            .show();
                });
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.import_failed) + ": " + exception.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }


    private void retryFailedRows() {
        new Thread(() -> {
            DataTransferManager.RetryResult result = dataTransferManager.retryFailedRows();
            runOnUiThread(() -> {
                pendingImportErrors.clear();
                pendingImportErrors.addAll(result.failedErrors);

                if (result.failedErrors.isEmpty()) {
                    Toast.makeText(this, getString(R.string.retry_failed_result, result.successCount), Toast.LENGTH_SHORT).show();
                    return;
                }

                int previewSize = Math.min(result.failedErrors.size(), 5);
                String preview = android.text.TextUtils.join("\n", result.failedErrors.subList(0, previewSize));
                new AlertDialog.Builder(this)
                        .setTitle(R.string.import_error_report_title)
                        .setMessage(getString(R.string.retry_failed_result, result.successCount)
                                + "\n\n"
                                + getString(R.string.import_partial_error, result.failedErrors.size(), preview))
                        .setPositiveButton(R.string.confirm, null)
                        .setNegativeButton(R.string.retry_with_fixed_file, (dialog, which) -> retryFileLauncher.launch(new String[]{
                                "text/csv",
                                "text/comma-separated-values",
                                "*/*"
                        }))
                        .setNeutralButton(R.string.import_export_error_report, (dialog, which) -> {
                            String filename = "import-errors-retry-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date()) + ".txt";
                            errorReportLauncher.launch(filename);
                        })
                        .show();
            });
        }).start();
    }

    private void handleRetryFileImport(Uri uri) {
        if (uri == null) {
            return;
        }
        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        new Thread(() -> {
            try {
                DataTransferManager.RetryResult result = dataTransferManager.retryFromCorrectedFile(uri);
                runOnUiThread(() -> {
                    pendingImportErrors.clear();
                    pendingImportErrors.addAll(result.failedErrors);
                    if (result.failedErrors.isEmpty()) {
                        Toast.makeText(this, getString(R.string.retry_fixed_file_success, result.successCount), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int previewSize = Math.min(result.failedErrors.size(), 5);
                    String preview = android.text.TextUtils.join("\n", result.failedErrors.subList(0, previewSize));
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.import_error_report_title)
                            .setMessage(getString(R.string.retry_fixed_file_partial, result.successCount)
                                    + "\n\n"
                                    + getString(R.string.import_partial_error, result.failedErrors.size(), preview))
                            .setPositiveButton(R.string.confirm, null)
                            .setNeutralButton(R.string.import_export_error_report, (dialog, which) -> {
                                String filename = "import-errors-fixed-file-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date()) + ".txt";
                                errorReportLauncher.launch(filename);
                            })
                            .show();
                });
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.import_failed) + ": " + exception.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void handleExportErrorReport(Uri uri) {
        if (uri == null || pendingImportErrors.isEmpty()) {
            return;
        }
        new Thread(() -> {
            try (OutputStream outputStream = getContentResolver().openOutputStream(uri)) {
                if (outputStream == null) {
                    throw new IllegalStateException("Output stream unavailable");
                }
                String content = android.text.TextUtils.join("\n", pendingImportErrors);
                outputStream.write(content.getBytes(StandardCharsets.UTF_8));
                outputStream.flush();
                runOnUiThread(() -> Toast.makeText(this, R.string.import_error_report_saved, Toast.LENGTH_SHORT).show());
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.export_failed) + ": " + exception.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }
}
