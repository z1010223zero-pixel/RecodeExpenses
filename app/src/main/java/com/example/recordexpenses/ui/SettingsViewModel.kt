package com.example.recordexpenses.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.recordexpenses.CsvExpenseParser
import com.example.recordexpenses.DataTransferManager
import com.example.recordexpenses.ExpenseRepository
import java.util.function.Consumer

/** 导入结果：成功条数 + 失败行错误 + 写入的账本名（沿用 DataTransferManager 的行级语义）。 */
class ImportOutcome(val successCount: Int, val errors: List<String>, val ledgerName: String)

class SettingsViewModel(
    private val appContext: Context,
    private val dataTransferManager: DataTransferManager,
    private val expenseRepository: ExpenseRepository
) : ViewModel() {

    fun exportToExcel(uri: Uri, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, {
            dataTransferManager.exportToExcel(uri)
        }) { onDone.run() }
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
            val ledgerName = resolveActiveLedgerName()
            ImportOutcome(count, dataTransferManager.getLastImportErrors(), ledgerName)
        }) { onResult.accept(it) }
    }

    /** 导入写入的是活动账本，反馈里带账本名，避免"导入了但不知道去哪了"。 */
    private fun resolveActiveLedgerName(): String {
        val ledgerId = expenseRepository.resolveActiveLedgerId()
        val match = expenseRepository.getAllLedgers().firstOrNull { it.id == ledgerId }
        return match?.name ?: ledgerId.toString()
    }

    fun retryFailedRows(
        onResult: Consumer<DataTransferManager.RetryResult>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { dataTransferManager.retryFailedRows() }) { onResult.accept(it) }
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
