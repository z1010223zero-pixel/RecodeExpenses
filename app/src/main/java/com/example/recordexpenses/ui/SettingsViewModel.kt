package com.example.recordexpenses.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.recordexpenses.DataTransferManager
import java.util.function.Consumer

/** 导入结果：成功条数 + 失败行错误（沿用 DataTransferManager 的行级语义）。 */
class ImportOutcome(val successCount: Int, val errors: List<String>)

class SettingsViewModel(
    private val appContext: Context,
    private val dataTransferManager: DataTransferManager
) : ViewModel() {

    fun exportToExcel(uri: Uri, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, {
            dataTransferManager.exportToExcel(uri)
        }) { onDone.run() }
    }

    fun importFromExcel(uri: Uri, onResult: Consumer<ImportOutcome>, onError: Consumer<Throwable>) {
        launchIo(onError, {
            val count = dataTransferManager.importFromExcel(uri)
            ImportOutcome(count, dataTransferManager.getLastImportErrors())
        }) { onResult.accept(it) }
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
