package com.example.recordexpenses.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.ContextCompat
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

internal enum class BackupTransitionOutcome {
    COMMITTED,
    SUPERSEDED,
    FAILED
}

internal class DailyBackupCoordinator(
    private val cleanupExecutor: Executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "daily-backup-cleanup").apply { isDaemon = true }
    },
    private val outboxCleaner: (File) -> Boolean = Companion::cleanOutboxFiles,
    private val transitionExecutor: Executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "daily-backup-state").apply { isDaemon = true }
    }
) {
    interface Store {
        fun isEnabled(): Boolean
        fun isCleanupPending(): Boolean
        fun commitEnabled(initialStatus: String): Boolean
        fun commitDisabled(status: String): Boolean
        fun commitCleanupPending(pending: Boolean): Boolean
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
    // 停用请求已发起但尚未完成持久化提交时置为 true，阻断当前进程内的后续写入/上传直至确认提交或重新启用成功
    private var disableUnconfirmed: Boolean = false

    fun enable(
        store: Store,
        initialStatus: String = "已授权，等待备份",
        scheduleWork: () -> Unit = {}
    ): Boolean {
        val targetGen = synchronized(stateLock) {
            generation++
            generation
        }
        return executeEnableTransition(store, initialStatus, targetGen, beforeCommit = {}, scheduleWork = scheduleWork) ==
            BackupTransitionOutcome.COMMITTED
    }

    fun requestEnable(
        store: Store,
        initialStatus: String = "已授权，等待备份",
        beforeCommit: () -> Unit = {},
        scheduleWork: () -> Unit = {},
        onResult: (BackupTransitionOutcome) -> Unit = {}
    ) {
        val targetGen = synchronized(stateLock) {
            generation++
            generation
        }
        transitionExecutor.execute {
            val outcome = executeEnableTransition(store, initialStatus, targetGen, beforeCommit, scheduleWork)
            onResult(outcome)
        }
    }

    private fun executeEnableTransition(
        store: Store,
        initialStatus: String,
        targetGen: Long,
        beforeCommit: () -> Unit,
        scheduleWork: () -> Unit
    ): BackupTransitionOutcome {
        val outcome = synchronized(stateLock) {
            if (generation != targetGen) return BackupTransitionOutcome.SUPERSEDED
            beforeCommit()
            // 保留已持久化的 cleanupPending，确保停用后若清理未完成即重启再启用，
            // 新一轮 Worker 会在扫描上传前先清除旧待传文件，避免误传历史残留快照。
            val ok = try {
                store.commitEnabled(initialStatus)
            } catch (_: Exception) {
                false
            }
            if (ok) {
                disableUnconfirmed = false
                BackupTransitionOutcome.COMMITTED
            } else {
                BackupTransitionOutcome.FAILED
            }
        }
        // 仅在持久化提交确认成功且未被更新代际覆盖时，才执行后续 WorkManager 调度
        if (outcome == BackupTransitionOutcome.COMMITTED && synchronized(stateLock) { generation == targetGen }) {
            scheduleWork()
        }
        return outcome
    }

    fun disable(
        store: Store,
        outboxDir: File,
        cancelWork: () -> Unit
    ): Boolean {
        val targetGen = synchronized(stateLock) {
            generation++
            disableUnconfirmed = true
            generation
        }
        return executeDisableTransition(store, outboxDir, targetGen, cancelWork) ==
            BackupTransitionOutcome.COMMITTED
    }

    fun requestDisable(
        store: Store,
        outboxDir: File,
        cancelWork: () -> Unit,
        onResult: (BackupTransitionOutcome) -> Unit = {}
    ) {
        // 先在内存中立即递增代际并置位阻断标志（零磁盘 I/O，不阻塞 UI），确保运行中 Worker 立刻停止后续上传
        val targetGen = synchronized(stateLock) {
            generation++
            disableUnconfirmed = true
            generation
        }
        transitionExecutor.execute {
            val outcome = executeDisableTransition(store, outboxDir, targetGen, cancelWork)
            onResult(outcome)
        }
    }

    private fun executeDisableTransition(
        store: Store,
        outboxDir: File,
        targetGen: Long,
        cancelWork: () -> Unit
    ): BackupTransitionOutcome {
        val outcome: BackupTransitionOutcome
        val shouldScheduleCleanup: Boolean
        synchronized(stateLock) {
            if (generation != targetGen) return BackupTransitionOutcome.SUPERSEDED
            // 单次原子持久化 enabled=false、cleanup_pending=true 与状态，确保进程异常退出时状态一致
            val committed = try {
                store.commitDisabled("已暂停")
            } catch (_: Exception) {
                false
            }
            if (committed) {
                disableUnconfirmed = false
                shouldScheduleCleanup = (activeRuns == 0)
                outcome = BackupTransitionOutcome.COMMITTED
            } else {
                // 持久化未获确认：保留 disableUnconfirmed=true 阻断本进程上传，不宣称已暂停
                shouldScheduleCleanup = false
                outcome = BackupTransitionOutcome.FAILED
            }
        }
        // 无论持久化是否成功，均安全取消 WorkManager 调度，允许用户稍后重试停用
        cancelWork()
        if (outcome == BackupTransitionOutcome.COMMITTED && shouldScheduleCleanup) {
            cleanupExecutor.execute {
                drainPendingCleanup(store, outboxDir, targetGen)
            }
        }
        return outcome
    }

    private fun tryCleanOutbox(outboxDir: File): Boolean = try {
        outboxCleaner(outboxDir)
    } catch (_: Exception) {
        false
    }

    private fun drainPendingCleanup(store: Store, outboxDir: File, expectedGen: Long) {
        synchronized(workLock) {
            val shouldClean = synchronized(stateLock) {
                activeRuns == 0 && store.isCleanupPending() && !store.isEnabled() && generation == expectedGen
            }
            if (!shouldClean) return
            val cleaned = tryCleanOutbox(outboxDir)
            if (cleaned) {
                synchronized(stateLock) {
                    if (generation == expectedGen) {
                        store.commitCleanupPending(false)
                    }
                }
            }
        }
    }

    private fun isRunActive(store: Store, runGen: Long, isStopped: () -> Boolean): Boolean =
        synchronized(stateLock) {
            !isStopped() && !disableUnconfirmed && store.isEnabled() && generation == runGen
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
            if (isStopped() || disableUnconfirmed || !store.isEnabled()) {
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
                val cleaned = tryCleanOutbox(outboxDir)
                if (cleaned) {
                    synchronized(stateLock) {
                        if (generation == disabledCleanupGen && !store.isEnabled()) {
                            store.commitCleanupPending(false)
                        }
                    }
                }
            }
            return@synchronized BackupRunOutcome.SUCCESS
        }

        fun writeStatusIfActive(msg: String) {
            synchronized(stateLock) {
                if (!isStopped() && !disableUnconfirmed && store.isEnabled() && generation == runGen) {
                    store.putStatus(stampStatusTime() + " · " + msg)
                }
            }
        }

        var stage = "本机加密校验失败，请检查口令和空间"
        try {
            // 若此前停用时排队的清理未完成或失败，必须确认清理成功并持久化清除标记后，才能写入或扫描上传
            val needsStaleCleanup = synchronized(stateLock) { store.isCleanupPending() }
            if (needsStaleCleanup) {
                val cleaned = tryCleanOutbox(outboxDir)
                if (!cleaned) {
                    if (!isRunActive(store, runGen, isStopped)) {
                        return@synchronized BackupRunOutcome.SUCCESS
                    }
                    writeStatusIfActive("旧备份清理未完成，暂未上传，稍后自动重试")
                    return@synchronized if (runAttemptCount < 4) {
                        BackupRunOutcome.RETRY
                    } else {
                        BackupRunOutcome.FAILURE
                    }
                }
                val cleared = synchronized(stateLock) {
                    if (generation == runGen) {
                        store.commitCleanupPending(false)
                    } else {
                        false
                    }
                }
                if (!cleared) {
                    if (!isRunActive(store, runGen, isStopped)) {
                        return@synchronized BackupRunOutcome.SUCCESS
                    }
                    writeStatusIfActive("清理状态保存失败，暂未上传，稍后自动重试")
                    return@synchronized if (runAttemptCount < 4) {
                        BackupRunOutcome.RETRY
                    } else {
                        BackupRunOutcome.FAILURE
                    }
                }
            }
            check(outboxDir.isDirectory || outboxDir.mkdirs())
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
                    if (!isStopped() && !disableUnconfirmed && store.isEnabled() && generation == runGen) {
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
                val cleaned = tryCleanOutbox(outboxDir)
                if (cleaned) {
                    synchronized(stateLock) {
                        if (generation == cleanGen) {
                            store.commitCleanupPending(false)
                        }
                    }
                }
            }
        }
    }

    companion object {
        internal fun cleanOutboxFiles(dir: File): Boolean {
            if (!dir.exists()) return true
            if (!dir.isDirectory) return false
            val children = try {
                dir.listFiles()
            } catch (_: SecurityException) {
                return false
            } ?: return false
            var allDeleted = true
            for (file in children) {
                val isBackupArtifact = file.extension == "rebk" || file.name == "writing.tmp"
                if (!isBackupArtifact) continue
                val deleted = try {
                    if (file.isDirectory) {
                        file.deleteRecursively()
                    } else {
                        file.delete()
                    }
                } catch (_: SecurityException) {
                    false
                }
                if (!deleted && file.exists()) {
                    allDeleted = false
                }
            }
            if (!allDeleted) return false
            val remaining = try {
                dir.listFiles()
            } catch (_: SecurityException) {
                return false
            } ?: return false
            return remaining.none { it.extension == "rebk" || it.name == "writing.tmp" }
        }
    }
}

private class SharedPrefsBackupStore(private val prefs: SharedPreferences) : DailyBackupCoordinator.Store {
    override fun isEnabled(): Boolean = prefs.getBoolean("enabled", false)
    override fun isCleanupPending(): Boolean = prefs.getBoolean("cleanup_pending", false)
    override fun commitEnabled(initialStatus: String): Boolean =
        prefs.edit()
            .putBoolean("enabled", true)
            .putString("status", initialStatus)
            .commit()
    override fun commitDisabled(status: String): Boolean =
        prefs.edit()
            .putBoolean("enabled", false)
            .putBoolean("cleanup_pending", true)
            .putString("status", status)
            .commit()
    override fun commitCleanupPending(pending: Boolean): Boolean =
        prefs.edit()
            .putBoolean("cleanup_pending", pending)
            .commit()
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

    fun enable(c: Context): Boolean = coordinator.enable(store(c))

    fun enableAsync(c: Context, onResult: (BackupTransitionOutcome) -> Unit = {}) {
        val appCtx = c.applicationContext
        val backupStore = store(appCtx)
        val mainExecutor = ContextCompat.getMainExecutor(appCtx)
        var wasEnabledBeforeCommit = false
        coordinator.requestEnable(
            store = backupStore,
            beforeCommit = { wasEnabledBeforeCommit = backupStore.isEnabled() },
            scheduleWork = {
                schedule(appCtx)
                if (!wasEnabledBeforeCommit) manual(appCtx)
            },
            onResult = { outcome -> mainExecutor.execute { onResult(outcome) } }
        )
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
    fun disable(c: Context): Boolean = coordinator.disable(store(c), outboxDir(c)) {
        listOf(PERIOD, MANUAL).forEach { WorkManager.getInstance(c).cancelUniqueWork(it) }
    }

    fun disableAsync(c: Context, onResult: (BackupTransitionOutcome) -> Unit = {}) {
        val appCtx = c.applicationContext
        val mainExecutor = ContextCompat.getMainExecutor(appCtx)
        coordinator.requestDisable(
            store = store(appCtx),
            outboxDir = outboxDir(appCtx),
            cancelWork = {
                listOf(PERIOD, MANUAL).forEach { WorkManager.getInstance(appCtx).cancelUniqueWork(it) }
            },
            onResult = { outcome -> mainExecutor.execute { onResult(outcome) } }
        )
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
