package com.example.recordexpenses;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.domain.PinLockPolicy;
import com.example.recordexpenses.domain.ReminderTimePolicy;
import com.example.recordexpenses.notify.DailyReminderWorker;
import com.example.recordexpenses.notify.PaymentNotificationAccess;
import com.example.recordexpenses.notify.ReminderNotifier;
import com.example.recordexpenses.ui.SettingsViewModel;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {

    private ProfileStore profileStore;
    private SettingsViewModel viewModel;
    private ActivityResultLauncher<String> exportLauncher;
    private ActivityResultLauncher<String[]> importLauncher;
    private ActivityResultLauncher<String[]> retryFileLauncher;
    private ActivityResultLauncher<String> errorReportLauncher;
    private ActivityResultLauncher<String> notificationPermissionLauncher;
    private TextView tvReminderTime;
    private TextView tvPaymentNoticeStatus;
    private boolean lastPaymentNoticeAccess;
    private boolean suppressSecurityToggle;
    private final List<String> pendingImportErrors = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        profileStore = new ProfileStore(this);
        AppContainer container = ((RecordExpensesApp) getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, container.getViewModelFactory())
                .get(SettingsViewModel.class);
        ReminderNotifier.ensureChannel(this);
        initLaunchers();
        initView();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPaymentNoticeStatus();
    }

    /** 支付通知监听（P6-3）：状态以系统通知使用权为准，返回设置页后刷新。 */
    private void refreshPaymentNoticeStatus() {
        boolean enabled = PaymentNotificationAccess.isEnabled(this);
        tvPaymentNoticeStatus.setText(enabled
                ? R.string.payment_notice_enabled
                : R.string.payment_notice_disabled);
        if (enabled && !lastPaymentNoticeAccess) {
            requestNotificationPermissionIfNeeded();
        }
        lastPaymentNoticeAccess = enabled;
    }

    private void openNotificationListenerSettings() {
        Toast.makeText(this, R.string.payment_notice_guide, Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (android.content.ActivityNotFoundException exception) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void initLaunchers() {
        exportLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), this::handleExport);
        importLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handleImport);
        retryFileLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handleRetryFileImport);
        errorReportLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/plain"), this::handleExportErrorReport);
        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted ->
                        Toast.makeText(this, granted
                                        ? R.string.reminder_permission_granted
                                        : R.string.reminder_permission_denied,
                                Toast.LENGTH_SHORT).show());
    }

    private void initView() {
        findViewById(R.id.action_back).setOnClickListener(v -> finish());

        Switch switchReminder = findViewById(R.id.switch_reminder);
        Switch switchSecurity = findViewById(R.id.switch_security);
        switchReminder.setChecked(profileStore.isReminderEnabled());
        switchSecurity.setChecked(profileStore.isSecurityEnabled());

        switchReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            profileStore.setReminderEnabled(isChecked);
            applyReminderSchedule();
        });

        // 开启 → 弹两遍输入设置 PIN；关闭 → 验证现有 PIN 后关闭
        switchSecurity.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSecurityToggle) {
                return;
            }
            if (isChecked) {
                suppressSecurityToggle = true;
                switchSecurity.setChecked(false);
                suppressSecurityToggle = false;
                showSetPinDialog();
            } else {
                confirmDisableSecurity();
            }
        });

        tvReminderTime = findViewById(R.id.tv_reminder_time);
        tvPaymentNoticeStatus = findViewById(R.id.tv_payment_notice_status);
        refreshReminderTimeLabel();
        findViewById(R.id.row_reminder_time).setOnClickListener(v -> showReminderTimePicker());

        findViewById(R.id.row_export_excel).setOnClickListener(v -> {
            String filename = "record-expenses-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date()) + ".csv";
            exportLauncher.launch(filename);
        });
        findViewById(R.id.row_import_excel).setOnClickListener(v -> importLauncher.launch(new String[]{
                "text/csv",
                "text/comma-separated-values",
                "*/*"
        }));
        findViewById(R.id.row_recycle_bin).setOnClickListener(v ->
                startActivity(new Intent(this, RecycleBinActivity.class)));
        findViewById(R.id.row_ai_config).setOnClickListener(v -> showAiConfigDialog());
        findViewById(R.id.row_payment_notice).setOnClickListener(v -> openNotificationListenerSettings());
        findViewById(R.id.row_category_manage).setOnClickListener(v ->
                startActivity(new Intent(this, CategoryManagementActivity.class)));
        findViewById(R.id.row_ledger_manage).setOnClickListener(v ->
                startActivity(new Intent(this, LedgerManagementActivity.class)));
        findViewById(R.id.row_cycle_reminders).setOnClickListener(v ->
                startActivity(new Intent(this, CycleReminderActivity.class)));
        findViewById(R.id.row_about_app).setOnClickListener(v ->
                showAboutDialog());
    }

    private void showReminderTimePicker() {
        String current = effectiveReminderTime();
        int initialHour = ReminderTimePolicy.parseTimeOfDay(current).getFirst();
        int initialMinute = ReminderTimePolicy.parseTimeOfDay(current).getSecond();
        new TimePickerDialog(this, (view, hourOfDay, minute) -> {
            String timeOfDay = String.format(Locale.US, "%02d:%02d", hourOfDay, minute);
            profileStore.setReminderTime(timeOfDay);
            refreshReminderTimeLabel();
            applyReminderSchedule();
        }, initialHour, initialMinute, true).show();
    }

    private String effectiveReminderTime() {
        String stored = profileStore.getReminderTime();
        return ReminderTimePolicy.isValidTimeOfDay(stored) ? stored : ReminderTimePolicy.DEFAULT_TIME_OF_DAY;
    }

    private void refreshReminderTimeLabel() {
        tvReminderTime.setText(effectiveReminderTime());
    }

    private void applyReminderSchedule() {
        if (profileStore.isReminderEnabled()) {
            requestNotificationPermissionIfNeeded();
            DailyReminderWorker.schedule(this, effectiveReminderTime());
            Toast.makeText(this, R.string.reminder_enabled_toast, Toast.LENGTH_SHORT).show();
        } else {
            DailyReminderWorker.cancel(this);
            Toast.makeText(this, R.string.reminder_disabled_toast, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        String permission = Manifest.permission.POST_NOTIFICATIONS;
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(permission);
        }
    }

    private void showSetPinDialog() {
        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);
        android.widget.EditText etPin = newPinInput(R.string.lock_pin_hint);
        android.widget.EditText etConfirm = newPinInput(R.string.lock_pin_confirm_hint);
        layout.addView(etPin);
        layout.addView(etConfirm);

        new AlertDialog.Builder(this)
                .setTitle(R.string.lock_set_title)
                .setView(layout)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String pin = etPin.getText().toString().trim();
                    String confirm = etConfirm.getText().toString().trim();
                    if (!PinLockPolicy.isValidPin(pin)) {
                        Toast.makeText(this, R.string.lock_pin_format_error, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!pin.equals(confirm)) {
                        Toast.makeText(this, R.string.lock_pin_mismatch, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    profileStore.setPinHash(PinLockPolicy.hash(pin));
                    applySecurityToggle(true);
                    Toast.makeText(this, R.string.lock_pin_set_done, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void confirmDisableSecurity() {
        android.widget.EditText etPin = newPinInput(R.string.lock_disable_hint);
        new AlertDialog.Builder(this)
                .setTitle(R.string.lock_disable_title)
                .setView(etPin)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String pin = etPin.getText().toString().trim();
                    String pinHash = profileStore.getPinHash();
                    if (!PinLockPolicy.verify(pin, pinHash == null ? "" : pinHash)) {
                        Toast.makeText(this, R.string.lock_wrong_pin, Toast.LENGTH_SHORT).show();
                        // 恢复开关显示（验证失败仍是开启态）
                        applySecurityToggle(true);
                        return;
                    }
                    profileStore.setSecurityEnabled(false);
                    Toast.makeText(this, R.string.lock_disabled, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private android.widget.EditText newPinInput(int hintResId) {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setHint(hintResId);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
        input.setMaxLines(1);
        return input;
    }

    private void applySecurityToggle(boolean enabled) {
        suppressSecurityToggle = true;
        Switch switchSecurity = findViewById(R.id.switch_security);
        switchSecurity.setChecked(enabled);
        suppressSecurityToggle = false;
        profileStore.setSecurityEnabled(enabled);
    }

    /** AI 记账服务配置（P6-2）：endpoint/model/apiKey，OpenAI 兼容接口。 */
    private void showAiConfigDialog() {
        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);
        android.widget.EditText etEndpoint = new android.widget.EditText(this);
        etEndpoint.setHint(R.string.ai_config_endpoint_hint);
        etEndpoint.setText(profileStore.getAiEndpoint());
        etEndpoint.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        android.widget.EditText etModel = new android.widget.EditText(this);
        etModel.setHint(R.string.ai_config_model_hint);
        etModel.setText(profileStore.getAiModel());
        android.widget.EditText etKey = new android.widget.EditText(this);
        etKey.setHint(R.string.ai_config_key_hint);
        etKey.setText(profileStore.getAiApiKey());
        layout.addView(label(R.string.ai_config_endpoint_label));
        layout.addView(etEndpoint);
        layout.addView(label(R.string.ai_config_model_label));
        layout.addView(etModel);
        layout.addView(label(R.string.ai_config_key_label));
        layout.addView(etKey);

        new AlertDialog.Builder(this)
                .setTitle(R.string.ai_config)
                .setView(layout)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    profileStore.setAiConfig(
                            etEndpoint.getText().toString().trim(),
                            etModel.getText().toString().trim(),
                            etKey.getText().toString().trim());
                    Toast.makeText(this, R.string.ai_config_saved, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private TextView label(int textResId) {
        TextView view = new TextView(this);
        view.setText(textResId);
        view.setTextColor(ContextCompat.getColor(this, R.color.textSecondary));
        view.setTextSize(12f);
        return view;
    }

    private void showAboutDialog() {        String version;
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException exception) {
            version = "unknown";
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.about_app)
                .setMessage(getString(R.string.about_message, getString(R.string.app_name), version))
                .setPositiveButton(R.string.confirm, null)
                .show();
    }

    private void handleExport(Uri uri) {
        if (uri == null) {
            return;
        }
        viewModel.exportToExcel(uri,
                () -> Toast.makeText(this, R.string.export_success, Toast.LENGTH_SHORT).show(),
                error -> Toast.makeText(this, getString(R.string.export_failed) + ": " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void handleImport(Uri uri) {
        if (uri == null) {
            return;
        }
        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        viewModel.analyzeImport(uri, preview -> {
            if (preview.validCount == 0) {
                Toast.makeText(this, R.string.import_preview_no_valid_rows, Toast.LENGTH_SHORT).show();
                return;
            }
            showImportPreviewDialog(uri, preview);
        }, error -> Toast.makeText(this, getString(R.string.import_failed) + ": " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void showImportPreviewDialog(Uri uri, CsvExpenseParser.ImportStats preview) {
        SimpleDateFormat rangeFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        StringBuilder message = new StringBuilder(getString(R.string.import_preview_summary,
                preview.totalLines, preview.validCount, preview.failedCount));
        if (preview.minDate != null && preview.maxDate != null) {
            message.append("\n").append(getString(R.string.import_preview_range,
                    rangeFormat.format(preview.minDate), rangeFormat.format(preview.maxDate)));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.import_preview_title)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.import_preview_confirm, (dialog, which) -> doImport(uri))
                .show();
    }

    private void doImport(Uri uri) {
        viewModel.importFromExcel(uri, outcome -> {
            List<String> errors = outcome.getErrors();
            pendingImportErrors.clear();
            pendingImportErrors.addAll(errors);

            String message = getString(R.string.import_success_with_ledger,
                    outcome.getSuccessCount(), outcome.getLedgerName());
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
        }, error -> Toast.makeText(this, getString(R.string.import_failed) + ": " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void retryFailedRows() {
        viewModel.retryFailedRows(result -> {
            List<String> failedErrors = result.failedErrors;
            pendingImportErrors.clear();
            pendingImportErrors.addAll(failedErrors);

            if (failedErrors.isEmpty()) {
                Toast.makeText(this, getString(R.string.retry_failed_result, result.successCount), Toast.LENGTH_SHORT).show();
                return;
            }

            int previewSize = Math.min(failedErrors.size(), 5);
            String preview = android.text.TextUtils.join("\n", failedErrors.subList(0, previewSize));
            new AlertDialog.Builder(this)
                    .setTitle(R.string.import_error_report_title)
                    .setMessage(getString(R.string.retry_failed_result, result.successCount)
                            + "\n\n"
                            + getString(R.string.import_partial_error, failedErrors.size(), preview))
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
        }, error -> Toast.makeText(this, getString(R.string.import_failed) + ": " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void handleRetryFileImport(Uri uri) {
        if (uri == null) {
            return;
        }
        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        viewModel.retryFromCorrectedFile(uri, result -> {
            List<String> failedErrors = result.failedErrors;
            pendingImportErrors.clear();
            pendingImportErrors.addAll(failedErrors);
            if (failedErrors.isEmpty()) {
                Toast.makeText(this, getString(R.string.retry_fixed_file_success, result.successCount), Toast.LENGTH_SHORT).show();
                return;
            }
            int previewSize = Math.min(failedErrors.size(), 5);
            String preview = android.text.TextUtils.join("\n", failedErrors.subList(0, previewSize));
            new AlertDialog.Builder(this)
                    .setTitle(R.string.import_error_report_title)
                    .setMessage(getString(R.string.retry_fixed_file_partial, result.successCount)
                            + "\n\n"
                            + getString(R.string.import_partial_error, failedErrors.size(), preview))
                    .setPositiveButton(R.string.confirm, null)
                    .setNeutralButton(R.string.import_export_error_report, (dialog, which) -> {
                        String filename = "import-errors-fixed-file-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date()) + ".txt";
                        errorReportLauncher.launch(filename);
                    })
                    .show();
        }, error -> Toast.makeText(this, getString(R.string.import_failed) + ": " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void handleExportErrorReport(Uri uri) {
        if (uri == null || pendingImportErrors.isEmpty()) {
            return;
        }
        String content = android.text.TextUtils.join("\n", pendingImportErrors);
        viewModel.saveErrorReport(uri, content,
                () -> Toast.makeText(this, R.string.import_error_report_saved, Toast.LENGTH_SHORT).show(),
                error -> Toast.makeText(this, getString(R.string.export_failed) + ": " + error.getMessage(), Toast.LENGTH_LONG).show());
    }
}
