package com.example.recordexpenses.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.work.*
import com.example.recordexpenses.BackupArchiveManager
import com.example.recordexpenses.ProfileStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal enum class BackupRunOutcome {
    SUCCESS,
    RETRY,
    FAILURE
}

internal class DailyBackupCoordinator(
    private val cleanupExecutor: Executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "daily-backup-cleanup").apply { isDaemon = true }
    }
) {
    interface Store {
        fun isEnabled(): Boolean
        fun setEnabled(enabled: Boolean)
        fun isCleanupPending(): Boolean
        fun setCleanupPending(pending: Boolean)
        fun getString(key: String): String?
        fun getInt(key: String, defaultValue: Int): Int
        fun putStatus(message: String)
        fun putLast(timestamp: String)
        fun commitSnapshotMeta(count: Int, manual: Boolean, id: String, day: String): Boolean
    }

    private val stateLock = Any()
    private val workLock = Any()
    private var generation: Long = 0L
    private var activeRuns: Int = 0

    fun enable(store: Store, initialStatus: String = "已授权，等待备份") {
        synchronized(stateLock) {
            generation++
            // 保留已持久化的 cleanupPending，确保停用后若清理未完成即重启再启用，
            // 新一轮 Worker 会在扫描上传前先清除旧待传文件，避免误传历史残留快照。
            store.setEnabled(true)
            store.putStatus(initialStatus)
        }
    }

    fun disable(
        store: Store,
        outboxDir: File,
        cancelWork: () -> Unit
    ) {
        val targetGen: Long
        val shouldScheduleCleanup: Boolean
        synchronized(stateLock) {
            generation++
            targetGen = generation
            store.setEnabled(false)
            store.setCleanupPending(true)
            store.putStatus("已暂停")
            shouldScheduleCleanup = (activeRuns == 0)
        }
        cancelWork()
        if (shouldScheduleCleanup) {
            cleanupExecutor.execute {
                drainPendingCleanup(store, outboxDir, targetGen)
            }
        }
    }

    private fun drainPendingCleanup(store: Store, outboxDir: File, expectedGen: Long) {
        synchronized(workLock) {
            val shouldClean = synchronized(stateLock) {
                activeRuns == 0 && store.isCleanupPending() && !store.isEnabled() && generation == expectedGen
            }
            if (!shouldClean) return
            cleanOutboxFiles(outboxDir)
            synchronized(stateLock) {
                if (generation == expectedGen) {
                    store.setCleanupPending(false)
                }
            }
        }
    }

    private fun isRunActive(store: Store, runGen: Long, isStopped: () -> Boolean): Boolean =
        synchronized(stateLock) {
            !isStopped() && store.isEnabled() && generation == runGen
        }

    fun runWork(
        store: Store,
        outboxDir: File,
        day: String,
        manual: Boolean,
        runId: UUID,
        runAttemptCount: Int,
        isStopped: () -> Boolean,
        stampStatusTime: () -> String,
        stampLastTime: () -> String,
        writeSnapshot: (File) -> Int,
        uploadFile: (File) -> Unit
    ): BackupRunOutcome = synchronized(workLock) {
        val runGen = synchronized(stateLock) {
            if (isStopped() || !store.isEnabled()) {
                return@synchronized null
            }
            activeRuns++
            generation
        }
        if (runGen == null) {
            val disabledCleanupGen = synchronized(stateLock) {
                if (activeRuns == 0 && !store.isEnabled() && store.isCleanupPending()) generation else null
            }
            if (disabledCleanupGen != null) {
                cleanOutboxFiles(outboxDir)
                synchronized(stateLock) {
                    if (generation == disabledCleanupGen && !store.isEnabled()) {
                        store.setCleanupPending(false)
                    }
                }
            }
            return@synchronized BackupRunOutcome.SUCCESS
        }

        fun writeStatusIfActive(msg: String) {
            synchronized(stateLock) {
                if (!isStopped() && store.isEnabled() && generation == runGen) {
                    store.putStatus(stampStatusTime() + " · " + msg)
                }
            }
        }

        var stage = "本机加密校验失败，请检查口令和空间"
        try {
            check(outboxDir.isDirectory || outboxDir.mkdirs())
            // 若此前停用时排队的清理在进程重启前未完成，必须先清理旧残留文件再写入或扫描上传
            val needsStaleCleanup = synchronized(stateLock) { store.isCleanupPending() }
            if (needsStaleCleanup) {
                cleanOutboxFiles(outboxDir)
                synchronized(stateLock) {
                    if (generation == runGen) {
                        store.setCleanupPending(false)
                    }
                }
            }
            if (!isRunActive(store, runGen, isStopped)) return@synchronized BackupRunOutcome.SUCCESS
            if (DailyBackup.due(day, store.getString("day"), manual, store.getString("manual"), runId)) {
                if (!isRunActive(store, runGen, isStopped)) return@synchronized BackupRunOutcome.SUCCESS
                writeStatusIfActive("正在加密并验证")
                val tmp = File(outboxDir, "writing.tmp")
                val expenseCount = writeSnapshot(tmp)
                if (!isRunActive(store, runGen, isStopped)) {
                    tmp.delete()
                    return@synchronized BackupRunOutcome.SUCCESS
                }
                val target = File(outboxDir, DailyBackup.name(day, UUID.randomUUID()))
                check(!target.exists() && tmp.renameTo(target))
                if (!isRunActive(store, runGen, isStopped)) return@synchronized BackupRunOutcome.SUCCESS
                check(store.commitSnapshotMeta(expenseCount, manual, runId.toString(), day))
            }
            val pending = requireNotNull(outboxDir.listFiles())
                .filter { it.isFile && it.extension == "rebk" }
                .sortedBy { it.name }
            if (pending.isEmpty()) return@synchronized BackupRunOutcome.SUCCESS
            stage = "加密快照已保留，检查网络、授权和目录权限后重试"
            for (file in pending) {
                if (!isRunActive(store, runGen, isStopped)) return@synchronized BackupRunOutcome.SUCCESS
                writeStatusIfActive("正在上传并核对云端摘要")
                uploadFile(file)
                if (!isRunActive(store, runGen, isStopped)) {
                    file.delete()
                    return@synchronized BackupRunOutcome.SUCCESS
                }
                check(file.delete())
                synchronized(stateLock) {
                    if (!isStopped() && store.isEnabled() && generation == runGen) {
                        store.putLast(stampLastTime())
                    }
                }
            }
            writeStatusIfActive("已验证 · " + store.getInt("count", 0) + " 笔")
            BackupRunOutcome.SUCCESS
        } catch (e: DriveAuthRequiredException) {
            if (!isRunActive(store, runGen, isStopped)) {
                BackupRunOutcome.SUCCESS
            } else {
                writeStatusIfActive(e.message ?: "Drive 授权已失效，请在设置中重新授权")
                BackupRunOutcome.FAILURE
            }
        } catch (e: IllegalArgumentException) {
            if (!isRunActive(store, runGen, isStopped)) {
                BackupRunOutcome.SUCCESS
            } else {
                writeStatusIfActive(e.message?.takeIf { it.isNotBlank() } ?: stage)
                BackupRunOutcome.FAILURE
            }
        } catch (e: Exception) {
            if (!isRunActive(store, runGen, isStopped)) {
                BackupRunOutcome.SUCCESS
            } else {
                writeStatusIfActive(stage + (e.message?.takeIf { it.matches(Regex("Drive HTTP [0-9]{3}")) } ?: ""))
                if (runAttemptCount < 4) BackupRunOutcome.RETRY else BackupRunOutcome.FAILURE
            }
        } finally {
            val cleanGen = synchronized(stateLock) {
                activeRuns--
                if (activeRuns == 0 && store.isCleanupPending() && !store.isEnabled()) generation else null
            }
            if (cleanGen != null) {
                cleanOutboxFiles(outboxDir)
                synchronized(stateLock) {
                    if (generation == cleanGen) {
                        store.setCleanupPending(false)
                    }
                }
            }
        }
    }

    companion object {
        internal fun cleanOutboxFiles(dir: File) {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (file.extension == "rebk" || file.name == "writing.tmp")) {
                    file.delete()
                }
            }
        }
    }
}

private class SharedPrefsBackupStore(private val prefs: SharedPreferences) : DailyBackupCoordinator.Store {
    override fun isEnabled(): Boolean = prefs.getBoolean("enabled", false)
    override fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("enabled", enabled).apply()
    }
    override fun isCleanupPending(): Boolean = prefs.getBoolean("cleanup_pending", false)
    override fun setCleanupPending(pending: Boolean) {
        prefs.edit().putBoolean("cleanup_pending", pending).apply()
    }
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInt(key, defaultValue)
    override fun putStatus(message: String) {
        prefs.edit().putString("status", message).apply()
    }
    override fun putLast(timestamp: String) {
        prefs.edit().putString("last", timestamp).apply()
    }
    override fun commitSnapshotMeta(count: Int, manual: Boolean, id: String, day: String): Boolean {
        val edit = prefs.edit().putInt("count", count)
        if (manual) edit.putString("manual", id) else edit.putString("day", day)
        return edit.commit()
    }
}

internal object DailyBackup {
    const val PERIOD = "private_drive_daily"
    const val MANUAL = "private_drive_manual"
    internal val coordinator = DailyBackupCoordinator()

    private fun networkConstraints() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
    fun prefs(c: Context) = c.getSharedPreferences(PERIOD, Context.MODE_PRIVATE)
    internal fun store(c: Context): DailyBackupCoordinator.Store = SharedPrefsBackupStore(prefs(c))
    internal fun outboxDir(c: Context) = File(c.noBackupFilesDir, "drive-outbox")

    fun enable(c: Context) {
        coordinator.enable(store(c))
    }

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
        coordinator.disable(store(c), outboxDir(c)) {
            listOf(PERIOD, MANUAL).forEach { WorkManager.getInstance(c).cancelUniqueWork(it) }
        }
    }
    fun stamp(pattern: String) = SimpleDateFormat(pattern, Locale.US).format(Date())
    fun name(day: String, id: UUID) = "RecordExpenses-" + day + "-" + id + ".rebk"
    fun due(day: String, saved: String?, manual: Boolean, done: String?, id: UUID) =
        if (manual) done != id.toString() else day != saved
}

class DailyWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        val outcome = DailyBackup.coordinator.runWork(
            store = DailyBackup.store(ctx),
            outboxDir = DailyBackup.outboxDir(ctx),
            day = DailyBackup.stamp("yyyyMMdd"),
            manual = inputData.getBoolean("manual", false),
            runId = id,
            runAttemptCount = runAttemptCount,
            isStopped = { isStopped },
            stampStatusTime = { DailyBackup.stamp("MM-dd HH:mm") },
            stampLastTime = { DailyBackup.stamp("yyyy-MM-dd HH:mm") },
            writeSnapshot = { tmp ->
                BackupArchiveManager(ctx).writeVerified(tmp, ProfileStore(ctx).backupPassword).expenseCount
            },
            uploadFile = { file -> DriveSnapshots.upload(ctx, file) }
        )
        return when (outcome) {
            BackupRunOutcome.SUCCESS -> Result.success()
            BackupRunOutcome.RETRY -> Result.retry()
            BackupRunOutcome.FAILURE -> Result.failure()
        }
    }
}
