package com.example.recordexpenses

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.recordexpenses.CsvRetryEngine
import com.example.recordexpenses.domain.PinLockPolicy
import com.example.recordexpenses.domain.ReminderTimePolicy
import com.example.recordexpenses.notify.DailyReminderWorker
import com.example.recordexpenses.notify.PaymentNotificationAccess
import com.example.recordexpenses.notify.ReminderNotifier
import com.example.recordexpenses.ui.SettingsViewModel
import com.example.recordexpenses.ui.settings.SettingsScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 设置页（Compose 迁移版）：SAF launcher 与提醒调度留在 Activity，UI 全部 Compose。 */
class SettingsActivity : ComponentActivity() {

    private lateinit var profileStore: ProfileStore
    private lateinit var viewModel: SettingsViewModel
    private val pendingImportErrors = mutableListOf<String>()
    private val snackbarHostState = SnackbarHostState()
    private val csvMimeTypes = arrayOf("text/csv", "text/comma-separated-values", "*/*")
    private var messageDialog by mutableStateOf<com.example.recordexpenses.ui.common.MessageDialogState?>(null)
    private var singleRowRetryDialog by mutableStateOf<SingleRowRetryDialogState?>(null)

    private var reminderEnabled by mutableStateOf(false)
    private var reminderTime by mutableStateOf(ReminderTimePolicy.DEFAULT_TIME_OF_DAY)
    private var securityEnabled by mutableStateOf(false)
    private var paymentNoticeEnabled by mutableStateOf(false)

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"), this::handleExport)
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(), this::handleImport)
    private val retryFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(), this::handleRetryFileImport)
    private val errorReportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"), this::handleExportErrorReport)
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        showMessage(getString(
            if (granted) R.string.reminder_permission_granted
            else R.string.reminder_permission_denied))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profileStore = ProfileStore(this)
        val container = (application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(SettingsViewModel::class.java)
        ReminderNotifier.ensureChannel(this)

        reminderEnabled = profileStore.isReminderEnabled()
        reminderTime = effectiveReminderTime()
        securityEnabled = profileStore.isSecurityEnabled()
        paymentNoticeEnabled = PaymentNotificationAccess.isEnabled(this)
        val aboutMessage = buildAboutMessage()

        setContent {
            RecordExpensesTheme {
                SettingsScreen(
                    reminderEnabled = reminderEnabled,
                    reminderTime = reminderTime,
                    securityEnabled = securityEnabled,
                    paymentNoticeEnabled = paymentNoticeEnabled,
                    aiEndpoint = profileStore.aiEndpoint,
                    aiModel = profileStore.aiModel,
                    aiApiKey = profileStore.aiApiKey,
                    aboutMessage = aboutMessage,
                    snackbarHostState = snackbarHostState,
                    onShowMessage = { showMessage(it) },
                    onBack = { finish() },
                    onReminderEnabledChange = { checked ->
                        reminderEnabled = checked
                        profileStore.setReminderEnabled(checked)
                        applyReminderSchedule()
                    },
                    onReminderTimeChange = { time ->
                        profileStore.setReminderTime(time)
                        reminderTime = effectiveReminderTime()
                        if (profileStore.isReminderEnabled()) {
                            DailyReminderWorker.schedule(this, effectiveReminderTime())
                        }
                    },
                    onSetPin = { pin ->
                        profileStore.setPinHash(PinLockPolicy.hash(pin))
                        profileStore.setSecurityEnabled(true)
                        securityEnabled = true
                        showMessage(getString(R.string.lock_pin_set_done))
                    },
                    onDisablePin = { pin ->
                        if (!PinLockPolicy.verify(pin, profileStore.getPinHash() ?: "")) {
                            showMessage(getString(R.string.lock_wrong_pin))
                            securityEnabled = true
                        } else {
                            profileStore.setSecurityEnabled(false)
                            securityEnabled = false
                            showMessage(getString(R.string.lock_disabled))
                        }
                    },
                    onSaveAiConfig = { endpoint, model, key ->
                        profileStore.setAiConfig(endpoint, model, key)
                        showMessage(getString(R.string.ai_config_saved))
                    },
                    onExportClick = { exportLauncher.launch(exportFilename()) },
                    onImportClick = { importLauncher.launch(csvMimeTypes) },
                    onRecycleBinClick = { startActivity(Intent(this, RecycleBinActivity::class.java)) },
                    onCycleRemindersClick = {
                        startActivity(Intent(this, CycleReminderActivity::class.java))
                    },
                    onAiConfigClick = { },
                    onPaymentNoticeClick = { openNotificationListenerSettings() },
                    onCategoryManageClick = {
                        startActivity(Intent(this, CategoryManagementActivity::class.java))
                    },
                    onLedgerManageClick = {
                        startActivity(Intent(this, LedgerManagementActivity::class.java))
                    },
                    onAboutClick = { }
                )
                messageDialog?.let { state ->
                    com.example.recordexpenses.ui.common.MessageAlertDialog(
                            state = state,
                            onDismiss = { messageDialog = null }
                    )
                }
                singleRowRetryDialog?.let { dialogState ->
                    SingleRowRetryDialog(
                            state = dialogState,
                            onSelect = { row ->
                                singleRowRetryDialog = dialogState.copy(
                                        selectedLineNo = row.lineNo,
                                        editedLine = row.rawLine,
                                        feedback = null
                                )
                            },
                            onEdit = { text ->
                                singleRowRetryDialog = dialogState.copy(editedLine = text)
                            },
                            onRetry = { submitSingleRowRetry() },
                            onDismiss = { singleRowRetryDialog = null }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 只刷新状态，不在这里发起权限请求：无条件 launch 会导致每次回到设置页都弹系统权限框
        paymentNoticeEnabled = PaymentNotificationAccess.isEnabled(this)
    }

    private fun showMessage(message: String) {
        lifecycleScope.launch { snackbarHostState.showSnackbar(message) }
    }

    private fun buildAboutMessage(): String {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "unknown"
        } catch (exception: PackageManager.NameNotFoundException) {
            "unknown"
        }
        return getString(R.string.about_message, getString(R.string.app_name), version)
    }

    private fun applyReminderSchedule() {
        if (profileStore.isReminderEnabled()) {
            requestNotificationPermissionIfNeeded()
            DailyReminderWorker.schedule(this, effectiveReminderTime())
            showMessage(getString(R.string.reminder_enabled_toast))
        } else {
            DailyReminderWorker.cancel(this)
            showMessage(getString(R.string.reminder_disabled_toast))
        }
    }

    private fun effectiveReminderTime(): String {
        val stored = profileStore.getReminderTime()
        return if (ReminderTimePolicy.isValidTimeOfDay(stored)) {
            stored
        } else {
            ReminderTimePolicy.DEFAULT_TIME_OF_DAY
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return
        }
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(permission)
        }
    }

    private fun openNotificationListenerSettings() {
        // 用户主动开启支付通知的时机顺带请求通知权限（一次性，不在 onResume 反复弹）
        requestNotificationPermissionIfNeeded()
        showMessage(getString(R.string.payment_notice_guide))
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (exception: android.content.ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    /** 单行修正重试弹窗：失败行列表 + 选中行原文编辑 + 单行重试。 */
    @Composable
    private fun SingleRowRetryDialog(
            state: SingleRowRetryDialogState,
            onSelect: (CsvRetryEngine.FailedRow) -> Unit,
            onEdit: (String) -> Unit,
            onRetry: () -> Unit,
            onDismiss: () -> Unit
    ) {
        AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(stringResource(R.string.retry_single_row_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.retry_single_row_hint))
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                            items(state.rows, key = { it.lineNo }) { row ->
                                val selected = row.lineNo == state.selectedLineNo
                                Row(
                                        modifier = Modifier.fillMaxWidth()
                                                .clickable { onSelect(row) }
                                                .background(
                                                        if (selected) MaterialTheme.colorScheme.primaryContainer
                                                        else Color.Transparent
                                                )
                                                .padding(8.dp)
                                ) {
                                    Text(
                                            stringResource(R.string.retry_single_row_item, row.lineNo, row.rawLine),
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                                value = state.editedLine,
                                onValueChange = onEdit,
                                label = { Text(stringResource(R.string.retry_single_row_edit_label)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                        )
                        if (state.feedback != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(state.feedback, fontSize = 13.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                            onClick = onRetry,
                            enabled = state.editedLine.isNotBlank()
                    ) { Text(stringResource(R.string.retry_single_row)) }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                }
        )
    }

    // ---- CSV 导入导出链路（沿用 DataTransferManager 行级语义） ----

    private fun exportFilename(): String =
            "record-expenses-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault())
                    .format(Date()) + ".csv"

    private fun errorReportFilename(prefix: String): String =
            prefix + "-" + exportFilename().replace(".csv", ".txt")

    private fun handleExport(uri: Uri?) {
        if (uri == null) return
        viewModel.exportToExcel(uri, {
            showMessage(getString(R.string.export_success))
        }, { error ->
            showMessage(getString(R.string.export_failed) + ": " + error.message)
        })
    }

    private fun handleImport(uri: Uri?) {
        if (uri == null) return
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        viewModel.analyzeImport(uri, { preview ->
            if (preview.validCount == 0) {
                showMessage(getString(R.string.import_preview_no_valid_rows))
                return@analyzeImport
            }
            confirmImport(uri, preview)
        }, { error ->
            showMessage(getString(R.string.import_failed) + ": " + error.message)
        })
    }

    private fun confirmImport(uri: Uri, preview: com.example.recordexpenses.CsvExpenseParser.ImportStats) {
        val message = StringBuilder(getString(R.string.import_preview_summary,
                preview.totalLines, preview.validCount, preview.failedCount))
        if (preview.minDate != null && preview.maxDate != null) {
            val rangeFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            message.append("\n").append(getString(R.string.import_preview_range,
                    rangeFormat.format(preview.minDate), rangeFormat.format(preview.maxDate)))
        }
        messageDialog = com.example.recordexpenses.ui.common.MessageDialogState(
                title = getString(R.string.import_preview_title),
                message = message.toString(),
                negative = getString(R.string.cancel),
                positive = getString(R.string.import_preview_confirm),
                onPositive = { doImport(uri) }
        )
    }

    private fun doImport(uri: Uri) {
        viewModel.importFromExcel(uri, { outcome ->
            pendingImportErrors.clear()
            pendingImportErrors.addAll(outcome.errors)

            val message = getString(R.string.import_success_with_ledger,
                    outcome.successCount, outcome.ledgerName)
            if (outcome.errors.isEmpty()) {
                showMessage(message)
                return@importFromExcel
            }
            val preview = TextUtils.join("\n", outcome.errors.take(5))
            messageDialog = com.example.recordexpenses.ui.common.MessageDialogState(
                    title = getString(R.string.import_error_report_title),
                    message = message + "\n\n" + getString(
                            R.string.import_partial_error, outcome.errors.size, preview),
                    positive = getString(R.string.confirm),
                    negative = getString(R.string.retry_failed_rows),
                    onNegative = { retryFailedRows() },
                    neutral = getString(R.string.import_export_error_report),
                    onNeutral = { errorReportLauncher.launch(errorReportFilename("import-errors")) },
                    extra = getString(R.string.retry_single_row),
                    onExtra = { openSingleRowRetry() }
            )
        }, { error ->
            showMessage(getString(R.string.import_failed) + ": " + error.message)
        })
    }

    private fun retryFailedRows() {
        viewModel.retryFailedRows({ result ->
            pendingImportErrors.clear()
            pendingImportErrors.addAll(result.failedErrors)

            if (result.failedErrors.isEmpty()) {
                showMessage(getString(R.string.retry_failed_result, result.successCount))
                return@retryFailedRows
            }
            val preview = TextUtils.join("\n", result.failedErrors.take(5))
            messageDialog = com.example.recordexpenses.ui.common.MessageDialogState(
                    title = getString(R.string.import_error_report_title),
                    message = getString(R.string.retry_failed_result, result.successCount)
                            + "\n\n"
                            + getString(R.string.import_partial_error, result.failedErrors.size, preview),
                    positive = getString(R.string.confirm),
                    negative = getString(R.string.retry_with_fixed_file),
                    onNegative = { retryFileLauncher.launch(csvMimeTypes) },
                    neutral = getString(R.string.import_export_error_report),
                    onNeutral = { errorReportLauncher.launch(errorReportFilename("import-errors-retry")) },
                    extra = getString(R.string.retry_single_row),
                    onExtra = { openSingleRowRetry() }
            )
        }, { error ->
            showMessage(getString(R.string.import_failed) + ": " + error.message)
        })
    }

    /** 打开单行修正重试弹窗：默认选中第一行失败行，编辑框预填该行原文。 */
    private fun openSingleRowRetry() {
        val rows = viewModel.getFailedRows()
        if (rows.isEmpty()) {
            showMessage(getString(R.string.retry_single_row_empty))
            return
        }
        val first = rows.first()
        singleRowRetryDialog = SingleRowRetryDialogState(rows, first.lineNo, first.rawLine)
    }

    /** 提交单行修正重试：成功后该行从失败列表移除，弹窗刷新后可继续改下一行，全部改完自动关闭。 */
    private fun submitSingleRowRetry() {
        val state = singleRowRetryDialog ?: return
        val lineNo = state.selectedLineNo
        val corrected = state.editedLine
        viewModel.retryCorrectedRow(lineNo, corrected, { result ->
            // 失败行错误文案只保留仍失败的行：先按行号清掉本行的旧错误，再补本次的新错误。
            // 引擎的重试错误以“原第 N 行”开头，首次导入的错误以“第 N 行”开头，两者都要清。
            pendingImportErrors.removeAll {
                it.startsWith("第${lineNo}行") || it.startsWith("原第${lineNo}行")
            }
            pendingImportErrors.addAll(result.failedErrors)
            val remaining = viewModel.getFailedRows()
            if (remaining.isEmpty()) {
                singleRowRetryDialog = null
                showMessage(getString(R.string.retry_failed_result, result.successCount))
                return@retryCorrectedRow
            }
            // 修正后仍失败时引擎会把修正后的内容留在失败列表里，这里直接用刷新后的
            // 原文回填编辑框，修正内容不会丢；成功时该行已移除，默认选中下一行。
            val next = remaining.firstOrNull { it.lineNo == lineNo } ?: remaining.first()
            singleRowRetryDialog = SingleRowRetryDialogState(
                    rows = remaining,
                    selectedLineNo = next.lineNo,
                    editedLine = next.rawLine,
                    feedback = if (result.failedErrors.isEmpty()) {
                        getString(R.string.retry_single_row_done)
                    } else {
                        result.failedErrors.first() + "\n" + getString(R.string.retry_single_row_still_failed)
                    }
            )
        }, { error ->
            showMessage(getString(R.string.import_failed) + ": " + error.message)
        })
    }

    private fun handleRetryFileImport(uri: Uri?) {
        if (uri == null) return
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        viewModel.retryFromCorrectedFile(uri, { result ->
            pendingImportErrors.clear()
            pendingImportErrors.addAll(result.failedErrors)
            if (result.failedErrors.isEmpty()) {
                showMessage(getString(R.string.retry_fixed_file_success, result.successCount))
                return@retryFromCorrectedFile
            }
            val preview = TextUtils.join("\n", result.failedErrors.take(5))
            messageDialog = com.example.recordexpenses.ui.common.MessageDialogState(
                    title = getString(R.string.import_error_report_title),
                    message = getString(R.string.retry_fixed_file_partial, result.successCount)
                            + "\n\n"
                            + getString(R.string.import_partial_error, result.failedErrors.size, preview),
                    positive = getString(R.string.confirm),
                    neutral = getString(R.string.import_export_error_report),
                    onNeutral = { errorReportLauncher.launch(errorReportFilename("import-errors-fixed-file")) },
                    extra = getString(R.string.retry_single_row),
                    onExtra = { openSingleRowRetry() }
            )
        }, { error ->
            showMessage(getString(R.string.import_failed) + ": " + error.message)
        })
    }

    private fun handleExportErrorReport(uri: Uri?) {
        if (uri == null || pendingImportErrors.isEmpty()) return
        viewModel.saveErrorReport(uri, TextUtils.join("\n", pendingImportErrors), {
            showMessage(getString(R.string.import_error_report_saved))
        }, { error ->
            showMessage(getString(R.string.export_failed) + ": " + error.message)
        })
    }
}

/** 单行修正重试弹窗的状态：失败行列表 + 选中行号 + 编辑框内容 + 操作反馈。 */
private data class SingleRowRetryDialogState(
        val rows: List<CsvRetryEngine.FailedRow>,
        val selectedLineNo: Int,
        val editedLine: String,
        val feedback: String? = null
)
