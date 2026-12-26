package com.example.recordexpenses.sync

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.recordexpenses.ProfileStore
import java.util.concurrent.TimeUnit

/**
 * 云端自动同步后台任务（WorkManager）：
 * 1. 开启「自动云同步」后每 6 小时在联网状态下自动执行一次双向合并同步；
 * 2. 记账/修改账单后自动触发一次后台静默增量同步（`enqueueImmediateIfEnabled`），多台设备登录同一坚果云/WebDAV/S3 即可无感同步。
 */
class CloudSyncWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        val store = ProfileStore(applicationContext)
        val config = store.cloudSyncConfig
        if (!config.autoSyncEnabled || !config.isConfigured) {
            return Result.success()
        }
        return try {
            CloudSyncManager(applicationContext).syncBidirectional()
            Result.success()
        } catch (error: Exception) {
            Log.w(TAG, "Background cloud sync failed: " + error.javaClass.simpleName)
            val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                .format(java.util.Date())
            store.recordCloudSyncStatus(now, "后台同步未完成，请检查连接或手动同步查看原因")
            if (error is java.io.IOException && runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "CloudSyncWorker"
        private const val PERIODIC_WORK_NAME = "cloud_sync_periodic"
        private const val IMMEDIATE_WORK_NAME = "cloud_sync_immediate"

        @JvmStatic
        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<CloudSyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
        }

        @JvmStatic
        fun cancelPeriodic(context: Context) {
            val manager = WorkManager.getInstance(context.applicationContext)
            manager.cancelUniqueWork(PERIODIC_WORK_NAME)
            manager.cancelUniqueWork(IMMEDIATE_WORK_NAME)
        }

        /** 当用户开启了「自动云同步」时，在记账保存/更新后触发一次后台静默双向同步。 */
        @JvmStatic
        fun enqueueImmediateIfEnabled(context: Context) {
            val appContext = context.applicationContext
            val config = ProfileStore(appContext).cloudSyncConfig
            if (!config.autoSyncEnabled || !config.isConfigured) {
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                .setConstraints(constraints)
                .setInitialDelay(15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(appContext)
                .enqueueUniqueWork(
                    IMMEDIATE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
        }
    }
}
