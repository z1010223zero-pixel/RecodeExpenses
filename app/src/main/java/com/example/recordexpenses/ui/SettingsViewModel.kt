package com.example.recordexpenses.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.recordexpenses.sync.BrokenImage
import com.example.recordexpenses.sync.IntegrityManager
import com.example.recordexpenses.sync.IntegrityReport
import com.example.recordexpenses.ui.common.MessageDialogState
import androidx.lifecycle.ViewModel
import com.example.recordexpenses.BackupArchiveManager
import com.example.recordexpenses.CsvExpenseParser
import com.example.recordexpenses.DataTransferManager
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.sync.CloudSyncManager
import java.util.function.Consumer
import com.example.recordexpenses.sync.ConflictDecision
import com.example.recordexpenses.sync.SyncConflict
import com.example.recordexpenses.sync.VersionChoice
import androidx.compose.runtime.mutableStateMapOf

import androidx.lifecycle.SavedStateHandle
import com.example.recordexpenses.R
import com.example.recordexpenses.widget.QuickRecordWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsViewModel(
    private val appContext: Context,
    private val dataTransferManager: DataTransferManager,
    private val expenseRepository: ExpenseRepository,
    private val savedState: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

    private val backupArchiveManager = BackupArchiveManager(appContext)
    private val cloudSyncManager = CloudSyncManager(appContext)

    fun exportToExcel(uri: Uri, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, {
            dataTransferManager.exportToExcel(uri)
        }) { onDone.run() }
    }

    fun exportToExcelScoped(
        uri: Uri,
        timeScope: Int,
        currentLedgerOnly: Boolean,
        onResult: Consumer<Int>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            dataTransferManager.exportToExcel(uri, timeScope, currentLedgerOnly)
        }) { onResult.accept(it) }
    }

    var backupDialog by mutableStateOf<MessageDialogState?>(null)
    fun exportBackupZip(uri: Uri) {
        launchIo(Consumer { backupDialog = MessageDialogState("备份失败", it.message.orEmpty(), "知道了") },
            { backupArchiveManager.exportBackupZip(uri) }) { result ->
            val skipped = result.skippedImageCount
            val warning = if (skipped == 0) "" else
                "。跳过 $skipped 个失效图片引用，请保留原数据，到数据完整性检查中修复后重新备份。"
            backupDialog = MessageDialogState(if (skipped == 0) "整包备份成功" else "备份部分成功",
                "已备份 ${result.expenseCount} 条账单、${result.journalCount} 条手帐、${result.imageCount} 张图片$warning", "知道了")
        }
    }

    private val integrity by lazy { IntegrityManager(appContext) }
    internal var checking by mutableStateOf(false)
        private set
    internal var report by mutableStateOf<IntegrityReport?>(null)
    internal var repairMessage by mutableStateOf("")
    internal var pendingImage by mutableStateOf<BrokenImage?>(null)
    internal var rememberedSource by mutableStateOf<String?>(null)

    internal fun inspect(success: String = "", operation: IntegrityManager.() -> Unit = {}) {
        if (checking) return
        checking = true
        repairMessage = ""
        launchIo(Consumer {
            checking = false
            repairMessage = it.message ?: "操作失败，请重试"
        }, {
            integrity.operation()
            integrity.scan()
        }) {
            report = it
            repairMessage = success
            checking = false
        }
    }

    fun restoreBackupZip(
        uri: Uri,
        onResult: Consumer<BackupArchiveManager.BackupRestoreSummary>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            backupArchiveManager.restoreBackupZip(uri)
        }) { onResult.accept(it) }
    }

    var syncing by mutableStateOf(false)
        private set
    var syncMessage by mutableStateOf<String?>(null)
    var conflict by mutableStateOf<SyncConflict?>(null)
        private set
    val choices = mutableStateMapOf<String, VersionChoice>()

    fun cancelConflict() {
        conflict = null
        choices.clear()
    }

    fun sync(push: Boolean) {
        if (syncing) return
        val pending = conflict
        val decision = pending?.let {
            if (!push || choices.size != it.items.size) return
            ConflictDecision(it.token, choices.toMap())
        }
        syncing = true
        launchIo(Consumer { error ->
            syncing = false
            when {
                error is SyncConflict && push -> {
                    choices.clear()
                    conflict = error
                }
                error is SyncConflict -> {
                    cancelConflict()
                    syncMessage = "有并发修改，请执行双向同步并逐条选择保留版本"
                }
                else -> syncMessage = "同步失败：" + (error.message ?: "请检查网络或配置")
            }
        }, {
            if (push) cloudSyncManager.syncBidirectional(decision) else cloudSyncManager.pullAndMergeFromCloud()
        }) {
            syncing = false
            cancelConflict()
            syncMessage = it.message
        }
    }

    fun analyzeImport(
        uri: Uri,
        onResult: Consumer<CsvExpenseParser.ImportStats>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { dataTransferManager.analyzeImport(uri) }) { onResult.accept(it) }
    }

    private val review = MutableStateFlow(ImportReview.restore(savedState["csvReview"]))
    internal val importReview = review.asStateFlow()

    internal fun updateReview(value: ImportReview?) {
        review.value = value
        savedState["csvReview"] = value?.snapshot()
    }

    private fun submit(previous: ImportReview?, work: () -> ImportReview) {
        if (review.value?.submitting == true) return
        updateReview((previous ?: ImportReview("正在导入")).copy(submitting = true))
        launchIo(Consumer { error ->
            val reason = appContext.getString(R.string.import_failed) + ": " + error.message
            updateReview(previous?.copy(feedback = reason) ?: ImportReview(reason))
        }, work) { result ->
            updateReview(result)
            runCatching { QuickRecordWidgetProvider.updateAllWidgets(appContext) }
        }
    }

    fun importFromExcel(uri: Uri, corrected: Boolean = false) = submit(review.value) {
        val batch = dataTransferManager.importForReview(uri)
        val outcome = batch.outcome
        val name = runCatching {
            expenseRepository.getAllLedgers().firstOrNull { it.id == batch.ledgerId }?.name
        }.getOrNull() ?: batch.ledgerId.toString()
        val message = if (corrected) appContext.getString(
            if (outcome.failedErrors.isEmpty()) R.string.retry_fixed_file_success else R.string.retry_fixed_file_partial,
            outcome.successCount
        ) else appContext.getString(R.string.import_success_with_ledger, outcome.successCount, name)
        ImportReview(message, outcome.remainingRows, outcome.failedErrors, batch.ledgerId, corrected)
    }

    internal fun retryImport() {
        val current = review.value ?: return
        val line = current.selectedLineNo
        submit(current) {
            val result = dataTransferManager.retrySnapshot(current.rows, line, current.editedLine, current.ledgerId)
            val message = appContext.getString(R.string.retry_failed_result, result.successCount)
            val rows = result.remainingRows
            if (line == 0 || rows.isEmpty()) {
                ImportReview(message, rows, result.failedErrors, current.ledgerId, retried = true)
            } else {
                val oldErrors = current.rows.map { it.lineNo }.zip(current.errors).toMap()
                val errors = rows.map { if (it.lineNo == line) result.failedErrors.first() else oldErrors.getValue(it.lineNo) }
                val next = rows.firstOrNull { it.lineNo == line } ?: rows.first()
                val feedback = result.failedErrors.firstOrNull() ?: appContext.getString(R.string.retry_single_row_done)
                current.copy(rows = rows, errors = errors, message = message).select(next).copy(feedback = feedback)
            }
        }
    }

    fun saveErrorReport(uri: Uri, content: String, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, {
            appContext.contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(content.toByteArray(Charsets.UTF_8))
                outputStream.flush()
            } ?: throw IllegalStateException("Output stream unavailable")
        }) { onDone.run() }
    }
}
