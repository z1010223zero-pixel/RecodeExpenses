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
import com.example.recordexpenses.domain.PinLockPolicy
import com.example.recordexpenses.domain.ReminderTimePolicy
import com.example.recordexpenses.notify.DailyReminderWorker
import com.example.recordexpenses.notify.PaymentNotificationAccess
import com.example.recordexpenses.notify.ReminderNotifier
import com.example.recordexpenses.sync.CloudSyncWorker
import com.example.recordexpenses.sync.ConflictDecision
import com.example.recordexpenses.sync.SyncConflict
import com.example.recordexpenses.ui.SettingsViewModel
import com.example.recordexpenses.ui.settings.SettingsScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import com.example.recordexpenses.widget.QuickRecordWidgetProvider
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 设置页（Compose 迁移版）：支持坚果云/WebDAV/S3 多端自动云同步、按范围导出 CSV 与整包 ZIP 备份恢复。 */
class SettingsActivity : ComponentActivity() {

    private lateinit var profileStore: ProfileStore
    private lateinit var viewModel: SettingsViewModel
    private val pendingImportErrors = mutableListOf<String>()
    private val snackbarHostState = SnackbarHostState()
    private val csvMimeTypes = arrayOf("text/csv", "text/comma-separated-values", "*/*")
    private val zipMimeTypes = arrayOf("application/zip", "application/octet-stream", "*/*")
    private var messageDialog by mutableStateOf<com.example.recordexpenses.ui.common.MessageDialogState?>(null)
    private var singleRowRetryDialog by mutableStateOf<SingleRowRetryDialogState?>(null)

    private var reminderEnabled by mutableStateOf(false)
    private var reminderTime by mutableStateOf(ReminderTimePolicy.DEFAULT_TIME_OF_DAY)
    private var securityEnabled by mutableStateOf(false)
    private var paymentNoticeEnabled by mutableStateOf(false)
    private var cloudConfig by mutableStateOf<ProfileStore.CloudSyncConfig?>(null)
    private var cloudSyncing by mutableStateOf(false)

    private var pendingExportTimeScope = DataTransferManager.SCOPE_ALL_TIME
    private var pendingExportCurrentLedgerOnly = false

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"), this::handleExport)
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(), this::handleImport)
    private val backupZipExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"), this::handleBackupZipExport)
    private val backupZipRestoreLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(), this::handleBackupZipRestore)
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
        cloudConfig = profileStore.cloudSyncConfig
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
                    hasPassword = profileStore.backupPassword.isNotBlank(),
                    onSavePassword = { password ->
                        runCatching { profileStore.setBackupPassword(password) }
                            .onSuccess { showMessage("备份口令已保存在本机，请另行妥善保管") }
                            .onFailure { showMessage("口令保存失败，请解锁设备并重试") }.isSuccess
                    },
                    cloudConfig = cloudConfig ?: profileStore.cloudSyncConfig,
                    cloudSyncing = cloudSyncing,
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
                        if (endpoint.isNotBlank() && !endpoint.trim().startsWith("https://", true)) {
                            showMessage("AI 服务地址必须使用 HTTPS")
                        } else {
                            runCatching { profileStore.setAiConfig(endpoint, model, key) }
                                .onSuccess { showMessage(getString(R.string.ai_config_saved)) }
                                .onFailure { showMessage("密钥保存失败，请解锁设备并重试") }
                        }
                    },
                    onSaveCloudConfig = saveCloud@{ protocol, endpoint, username, secret, bucket, region, remotePath, autoSync ->
                        if (endpoint.isNotBlank() && !endpoint.trim().startsWith("https://", true)) {
                            showMessage("云同步地址必须使用 HTTPS")
                            return@saveCloud
                        }
                        try {
                            profileStore.saveCloudSyncConfig(
                                protocol, endpoint, username, secret, bucket, region, remotePath, autoSync
                            )
                        } catch (_: Exception) {
                            showMessage("密钥保存失败，请解锁设备并重试")
                            return@saveCloud
                        }
                        val refreshed = profileStore.cloudSyncConfig
                        cloudConfig = refreshed
                        if (refreshed.autoSyncEnabled && refreshed.isConfigured) {
                            CloudSyncWorker.schedulePeriodic(this)
                        } else {
                            CloudSyncWorker.cancelPeriodic(this)
                        }
                        showMessage("云同步配置已保存")
                    },
                    onToggleCloudAutoSync = { enabled ->
                        val current = profileStore.cloudSyncConfig
                        if (enabled && !current.isConfigured) {
                            showMessage("请先点击「云端同步设置」填写坚果云/WebDAV/S3 账号信息")
                        } else {
                            profileStore.setCloudAutoSyncEnabled(enabled)
                            cloudConfig = profileStore.cloudSyncConfig
                            if (enabled) {
                                CloudSyncWorker.schedulePeriodic(this)
                                showMessage("已开启多设备自动云同步")
                            } else {
                                CloudSyncWorker.cancelPeriodic(this)
                                showMessage("已关闭自动云同步")
                            }
                        }
                    },
                    onSyncCloudNow = { performBidirectionalCloudSync() },
                    onPullCloudNow = ::performPullFromCloud,
                    onExportScoped = { timeScope, currentLedgerOnly ->
                        pendingExportTimeScope = timeScope
                        pendingExportCurrentLedgerOnly = currentLedgerOnly
                        RecordExpensesApp.suppressNextForegroundLock(this)
                        exportLauncher.launch(exportFilename())
                    },
                    onImportClick = {
                        RecordExpensesApp.suppressNextForegroundLock(this)
                        importLauncher.launch(csvMimeTypes)
                    },
                    onExportBackupZipClick = {
                        RecordExpensesApp.suppressNextForegroundLock(this)
                        backupZipExportLauncher.launch(backupZipFilename())
                    },
                    onRestoreBackupZipClick = {
                        RecordExpensesApp.suppressNextForegroundLock(this)
                        backupZipRestoreLauncher.launch(zipMimeTypes)
                    },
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
        paymentNoticeEnabled = PaymentNotificationAccess.isEnabled(this)
        cloudConfig = profileStore.cloudSyncConfig
    }

    private fun performBidirectionalCloudSync(decision: ConflictDecision? = null) {
        if (cloudSyncing) return
        val cfg = profileStore.cloudSyncConfig
        if (!cfg.isConfigured) {
            showMessage("请先配置坚果云 / WebDAV / S3 连接信息")
            return
        }
        cloudSyncing = true
        showMessage("正在与云端双向同步…")
        viewModel.syncCloudBidirectional(decision, { outcome ->
            cloudSyncing = false
            cloudConfig = profileStore.cloudSyncConfig
            showMessage(outcome.message)
        }, { error ->
            cloudSyncing = false
            if (error is SyncConflict) {
                messageDialog = com.example.recordexpenses.ui.common.MessageDialogState(
                    title = "有 ${error.count} 条同步冲突",
                    message = error.preview + "\n\n最多展示 8 条。所选版本将覆盖全部冲突记录（含删除）。建议取消并先备份。",
                    positive = "取消",
                    negative = "全部保留本机版本",
                    onNegative = { performBidirectionalCloudSync(ConflictDecision(error.token, true)) },
                    neutral = "全部采用云端版本",
                    onNeutral = { performBidirectionalCloudSync(ConflictDecision(error.token, false)) }
                )
            } else showMessage("云同步失败：" + (error.message ?: "请检查网络或配置"))
        })
    }

    private fun performPullFromCloud() {
        if (cloudSyncing) return
        val cfg = profileStore.cloudSyncConfig
        if (!cfg.isConfigured) {
            showMessage("请先配置坚果云 / WebDAV / S3 连接信息")
            return
        }
        cloudSyncing = true
        showMessage("正在从云端拉取并合并…")
        viewModel.pullFromCloud({ outcome ->
            cloudSyncing = false
            cloudConfig = profileStore.cloudSyncConfig
            showMessage(outcome.message)
        }, { error ->
            cloudSyncing = false
            if (error is SyncConflict) showMessage("有并发修改，请执行双向同步并选择保留版本")
            else showMessage("拉取失败：" + (error.message ?: "请检查网络或配置"))
        })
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
        requestNotificationPermissionIfNeeded()
        showMessage(getString(R.string.payment_notice_guide))
        RecordExpensesApp.suppressNextForegroundLock(this)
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
                onDismissRequest = { if (!state.submitting) onDismiss() },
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
                                                .clickable(enabled = !state.submitting) { onSelect(row) }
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
                                enabled = !state.submitting,
                                maxLines = 3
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
                            enabled = !state.submitting && state.editedLine.isNotBlank()
                    ) { Text(stringResource(R.string.retry_single_row)) }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss, enabled = !state.submitting) { Text(stringResource(R.string.cancel)) }
                }
        )
    }

    // ---- CSV 导入导出链路（沿用 DataTransferManager 行级语义） ----

    private fun exportFilename(): String =
            "record-expenses-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault())
                    .format(Date()) + ".csv"

    private fun backupZipFilename(): String =
            "record-expenses-backup-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault())
                    .format(Date()) + ".rebk"

    private fun errorReportFilename(prefix: String): String =
            prefix + "-" + exportFilename().replace(".csv", ".txt")

    private fun handleExport(uri: Uri?) {
        if (uri == null) return
        viewModel.exportToExcelScoped(
            uri,
            pendingExportTimeScope,
            pendingExportCurrentLedgerOnly,
            { count ->
                showMessage("导出成功（共 $count 条账单）")
            },
            { error ->
                showMessage(getString(R.string.export_failed) + ": " + error.message)
            }
        )
    }

    private fun handleBackupZipExport(uri: Uri?) {
        if (uri == null) return
        viewModel.exportBackupZip(uri, { summary ->
            if (summary.skippedImageCount > 0) {
                android.app.AlertDialog.Builder(this)
                    .setTitle("备份部分成功")
                    .setMessage("已备份 ${summary.imageCount} 张图片，另有 ${summary.skippedImageCount} 个图片引用缺失或无法读取。请保留原数据，修复后重新备份。")
                    .setPositiveButton("知道了", null).show()
            } else {
                showMessage("整包备份成功（${summary.expenseCount} 条账单、${summary.journalCount} 条手帐、${summary.imageCount} 张图片）")
            }
        }, { error ->
            showMessage("备份失败: " + error.message)
        })
    }

    private fun handleBackupZipRestore(uri: Uri?) {
        if (uri == null) return
        viewModel.restoreBackupZip(uri, { summary ->
            QuickRecordWidgetProvider.updateAllWidgets(applicationContext)
            showMessage("备份已恢复（导入 ${summary.expenseCount} 条账单、${summary.journalCount} 条手帐、${summary.imageCount} 张图片）")
        }, { error ->
            showMessage("恢复失败: " + error.message)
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
        val message = StringBuilder()
        if (preview.duplicateFile) {
            message.append("⚠️ 检测到该文件此前已成功导入过，继续导入可能产生重复账单！\n\n")
        }
        message.append(getString(R.string.import_preview_summary,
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
            QuickRecordWidgetProvider.updateAllWidgets(applicationContext)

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
                    onNeutral = { RecordExpensesApp.suppressNextForegroundLock(this); errorReportLauncher.launch(errorReportFilename("import-errors")) },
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
                    onNegative = {
                        RecordExpensesApp.suppressNextForegroundLock(this)
                        retryFileLauncher.launch(csvMimeTypes)
                    },
                    neutral = getString(R.string.import_export_error_report),
                    onNeutral = { RecordExpensesApp.suppressNextForegroundLock(this); errorReportLauncher.launch(errorReportFilename("import-errors-retry")) },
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
        if (state.submitting) return
        singleRowRetryDialog = state.copy(submitting = true)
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
            singleRowRetryDialog = state.copy(feedback = getString(R.string.import_failed))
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
                    onNeutral = { RecordExpensesApp.suppressNextForegroundLock(this); errorReportLauncher.launch(errorReportFilename("import-errors-fixed-file")) },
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
        val submitting: Boolean = false,
        val feedback: String? = null
)
