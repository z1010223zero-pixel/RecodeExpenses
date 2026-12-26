package com.example.recordexpenses.sync

import android.content.Context
import androidx.work.*
import com.example.recordexpenses.BackupArchiveManager
import com.example.recordexpenses.ProfileStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

internal object DailyBackup {
    const val PERIOD = "private_drive_daily"
    const val MANUAL = "private_drive_manual"
    private fun networkConstraints() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
    fun prefs(c: Context) = c.getSharedPreferences(PERIOD, Context.MODE_PRIVATE)
    fun schedule(c: Context) {
        if (!prefs(c).getBoolean("enabled", false)) return
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(PERIOD, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DailyWorker>(6, TimeUnit.HOURS)
                .setConstraints(networkConstraints())
                .build())
    }
    fun manual(c: Context) {
        WorkManager.getInstance(c).enqueueUniqueWork(MANUAL, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<DailyWorker>()
                .setConstraints(networkConstraints())
                .setInputData(workDataOf("manual" to true))
                .build())
    }
    fun disable(c: Context) {
        prefs(c).edit().putBoolean("enabled", false).apply()
        listOf(PERIOD, MANUAL).forEach { WorkManager.getInstance(c).cancelUniqueWork(it) }
        val dir = File(c.noBackupFilesDir, "drive-outbox")
        dir.listFiles()?.forEach { file ->
            if (file.isFile && (file.extension == "rebk" || file.name == "writing.tmp")) {
                file.delete()
            }
        }
    }
    fun stamp(pattern: String) = SimpleDateFormat(pattern, Locale.US).format(Date())
    fun name(day: String, id: UUID) = "RecordExpenses-" + day + "-" + id + ".rebk"
    fun due(day: String, saved: String?, manual: Boolean, done: String?, id: UUID) =
        if (manual) done != id.toString() else day != saved
}

class DailyWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result = synchronized(DailyBackup) {
        val ctx = applicationContext
        val prefs = DailyBackup.prefs(ctx)
        fun enabled() = !isStopped && prefs.getBoolean("enabled", false)
        fun status(msg: String) = prefs.edit().putString("status", DailyBackup.stamp("MM-dd HH:mm") + " · " + msg).apply()
        if (!enabled()) return@synchronized Result.success()
        val dir = File(ctx.noBackupFilesDir, "drive-outbox")
        val day = DailyBackup.stamp("yyyyMMdd")
        val manual = inputData.getBoolean("manual", false)
        var stage = "本机加密校验失败，请检查口令和空间"
        try {
            check(dir.isDirectory || dir.mkdirs())
            if (DailyBackup.due(day, prefs.getString("day", null), manual, prefs.getString("manual", null), id)) {
                status("正在加密并验证")
                val tmp = File(dir, "writing.tmp")
                val summary = BackupArchiveManager(ctx).writeVerified(tmp, ProfileStore(ctx).backupPassword)
                val target = File(dir, DailyBackup.name(day, UUID.randomUUID()))
                check(!target.exists() && tmp.renameTo(target))
                val edit = prefs.edit().putInt("count", summary.expenseCount)
                if (manual) edit.putString("manual", id.toString()) else edit.putString("day", day)
                check(edit.commit())
            }
            val pending = requireNotNull(dir.listFiles()).filter { it.extension == "rebk" }.sortedBy { it.name }
            if (pending.isEmpty()) return@synchronized Result.success()
            stage = "加密快照已保留，检查网络、授权和目录权限后重试"
            for (file in pending) {
                if (!enabled()) return@synchronized Result.success()
                status("正在上传并核对云端摘要")
                DriveSnapshots.upload(ctx, file)
                check(file.delete())
                prefs.edit().putString("last", DailyBackup.stamp("yyyy-MM-dd HH:mm")).apply()
            }
            status("已验证 · " + prefs.getInt("count", 0) + " 笔")
            Result.success()
        } catch (e: DriveAuthRequiredException) {
            status(e.message ?: "Drive 授权已失效，请在设置中重新授权")
            Result.failure()
        } catch (e: IllegalArgumentException) {
            status(e.message?.takeIf { it.isNotBlank() } ?: stage)
            Result.failure()
        } catch (e: Exception) {
            status(stage + (e.message?.takeIf { it.matches(Regex("Drive HTTP [0-9]{3}")) } ?: ""))
            if (runAttemptCount < 4) Result.retry() else Result.failure()
        }
    }
}
