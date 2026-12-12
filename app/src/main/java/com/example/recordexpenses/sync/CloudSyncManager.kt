package com.example.recordexpenses.sync

import android.content.Context
import com.example.recordexpenses.BackupArchiveManager
import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.widget.QuickRecordWidgetProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 多设备云同步管理器（阶段九）：
 * 支持「双向智能合并同步（先拉取云端增量合并入库，再将合并后全量包推送上云）」、「仅上传覆盖」与「仅从云端拉取合并」。
 */
class CloudSyncManager(context: Context) {

    private companion object {
        val syncLock = Any()
    }

    data class SyncOutcome(
        val mergedExpenses: Int,
        val mergedJournals: Int,
        val uploadedExpenses: Int,
        val uploadedJournals: Int,
        val timestamp: String,
        val message: String
    )

    private val appContext = context.applicationContext
    private val profileStore = ProfileStore(appContext)
    private val archiveManager = BackupArchiveManager(appContext)

    /**
     * 双向智能合并同步（推荐默认方式）：
     * 1. 若云端已有归档，先拉取并按唯一指纹将其他设备新增的账单、手帐与图片合并到本地数据库；
     * 2. 重新打包本地合并后的最新完整归档并上传至坚果云 / WebDAV / S3。
     */
    fun syncBidirectional(): SyncOutcome = synchronized(syncLock) {
        val config = profileStore.cloudSyncConfig
        if (!config.isConfigured) {
            throw IllegalStateException("请先配置坚果云 / WebDAV / S3 连接信息")
        }

        var mergedExp = 0
        var mergedJrn = 0
        val remote = CloudStorageClient.downloadArchiveIfExists(config)
        if (remote != null) {
            val mergeSummary = archiveManager.mergeFromZipBytes(remote.bytes)
            mergedExp = mergeSummary.expenseCount
            mergedJrn = mergeSummary.journalCount
        }

        val (localZipBytes, exportSummary) = archiveManager.buildBackupZipBytes()
        CloudStorageClient.uploadArchive(config, localZipBytes, remote)

        val nowText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val statusMsg = if (mergedExp > 0 || mergedJrn > 0) {
            "双向同步成功：合并云端新增 $mergedExp 笔账单/$mergedJrn 条手帐，已上传全量 ${exportSummary.expenseCount} 笔账单"
        } else {
            "云端已最新（共 ${exportSummary.expenseCount} 笔账单、${exportSummary.journalCount} 条手帐、${exportSummary.imageCount} 张图片）"
        }
        profileStore.recordCloudSyncStatus(nowText, statusMsg)
        QuickRecordWidgetProvider.updateAllWidgets(appContext)

        SyncOutcome(
            mergedExpenses = mergedExp,
            mergedJournals = mergedJrn,
            uploadedExpenses = exportSummary.expenseCount,
            uploadedJournals = exportSummary.journalCount,
            timestamp = nowText,
            message = statusMsg
        )
    }

    /** 仅从云端拉取并合并到本地（不上传）。 */
    fun pullAndMergeFromCloud(): SyncOutcome = synchronized(syncLock) {
        val config = profileStore.cloudSyncConfig
        if (!config.isConfigured) {
            throw IllegalStateException("请先配置坚果云 / WebDAV / S3 连接信息")
        }
        val remote = CloudStorageClient.downloadArchiveIfExists(config)
            ?: throw IllegalStateException("云端尚无备份文件，请先执行一次双向同步或上传")
        val mergeSummary = archiveManager.mergeFromZipBytes(remote.bytes)
        val nowText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val statusMsg = "已从云端拉取合并：新增 ${mergeSummary.expenseCount} 笔账单、${mergeSummary.journalCount} 条手帐、${mergeSummary.imageCount} 张图片"
        profileStore.recordCloudSyncStatus(nowText, statusMsg)
        QuickRecordWidgetProvider.updateAllWidgets(appContext)

        SyncOutcome(
            mergedExpenses = mergeSummary.expenseCount,
            mergedJournals = mergeSummary.journalCount,
            uploadedExpenses = 0,
            uploadedJournals = 0,
            timestamp = nowText,
            message = statusMsg
        )
    }
}
