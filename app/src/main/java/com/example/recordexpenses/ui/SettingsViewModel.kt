package com.example.recordexpenses.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.recordexpenses.BackupArchiveManager
import com.example.recordexpenses.CsvExpenseParser
import com.example.recordexpenses.CsvRetryEngine
import com.example.recordexpenses.DataTransferManager
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.sync.CloudSyncManager
import java.util.function.Consumer

/** 导入结果：成功条数 + 失败行错误 + 写入的账本名（沿用 DataTransferManager 的行级语义）。 */
class ImportOutcome(val successCount: Int, val errors: List<String>, val ledgerName: String)

class SettingsViewModel(
    private val appContext: Context,
    private val dataTransferManager: DataTransferManager,
    private val expenseRepository: ExpenseRepository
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

    fun exportBackupZip(
        uri: Uri,
        onResult: Consumer<BackupArchiveManager.BackupRestoreSummary>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            backupArchiveManager.exportBackupZip(uri)
        }) { onResult.accept(it) }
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

    /** 立即执行双向云同步（坚果云 / 自定义 WebDAV / S3）。 */
    fun syncCloudBidirectional(
        decision: com.example.recordexpenses.sync.ConflictDecision?,
        onResult: Consumer<CloudSyncManager.SyncOutcome>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            cloudSyncManager.syncBidirectional(decision)
        }) { onResult.accept(it) }
    }

    /** 仅从云端拉取并合并到本地。 */
    fun pullFromCloud(
        onResult: Consumer<CloudSyncManager.SyncOutcome>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            cloudSyncManager.pullAndMergeFromCloud()
        }) { onResult.accept(it) }
    }

    fun analyzeImport(
        uri: Uri,
        onResult: Consumer<CsvExpenseParser.ImportStats>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { dataTransferManager.analyzeImport(uri) }) { onResult.accept(it) }
    }

    fun importFromExcel(uri: Uri, onResult: Consumer<ImportOutcome>, onError: Consumer<Throwable>) {
        launchIo(onError, {
            val count = dataTransferManager.importFromExcel(uri)
            val ledgerName = resolveWriteLedgerName()
            ImportOutcome(count, dataTransferManager.getLastImportErrors(), ledgerName)
        }) { onResult.accept(it) }
    }

    /** 导入默认写入的是有效写入账本（即便当前统计视图处于「全部账本」模式）。 */
    private fun resolveWriteLedgerName(): String {
        val ledgerId = expenseRepository.resolveWriteLedgerId()
        val match = expenseRepository.getAllLedgers().firstOrNull { it.id == ledgerId }
        return match?.name ?: ledgerId.toString()
    }

    fun retryFailedRows(
        onResult: Consumer<DataTransferManager.RetryResult>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { dataTransferManager.retryFailedRows() }) { onResult.accept(it) }
    }

    /** 失败行快照（行号 + 原始行内容），供单行修正重试弹窗展示。 */
    fun getFailedRows(): List<CsvRetryEngine.FailedRow> = dataTransferManager.failedRows

    /** 单行修正重试：修正后仍失败时修正内容保留在失败列表里（引擎语义），成功后该行移除。 */
    fun retryCorrectedRow(
        lineNo: Int,
        correctedLine: String,
        onResult: Consumer<DataTransferManager.RetryResult>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { dataTransferManager.retryCorrectedRow(lineNo, correctedLine) }) { onResult.accept(it) }
    }

    fun retryFromCorrectedFile(
        uri: Uri,
        onResult: Consumer<DataTransferManager.RetryResult>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { dataTransferManager.retryFromCorrectedFile(uri) }) { onResult.accept(it) }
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
