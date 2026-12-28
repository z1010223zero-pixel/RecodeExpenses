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

internal enum class BackupTransitionPhase {
    IDLE,
    ENABLING,
    DISABLING,
    ENABLE_FAILED,
    DISABLE_FAILED
}

/**
 * 明确区分三类状态：
 * - [confirmedEnabled]：最近一次已确认落盘的启用状态（不受 SharedPreferences 失败写盘后的内存脏值污染）
 * - [phase]：当前进程内的启停意图与失败状态
 * - [workerAllowed]：Worker/调度有效状态（保守门控：仅在已确认启用且无进行中/失败停启转换时允许执行）
 */
internal data class DailyBackupEffectiveState(
    val confirmedEnabled: Boolean,
    val workerAllowed: Boolean,
    val phase: BackupTransitionPhase
)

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

    // stateLock 仅保护纯内存状态，绝不在持有期间执行任何磁盘 commit / 清理 / 回调，保证 UI 入口永不被慢写盘阻塞
    private val stateLock = Any()
    // commitLock 串行化后台耐久提交，与 stateLock 解耦
    private val commitLock = Any()
    private val workLock = Any()
    private var generation: Long = 0L
    private var activeRuns: Int = 0
    private var confirmedEnabled: Boolean? = null
    private var confirmedCleanupPending: Boolean? = null
    private var phase: BackupTransitionPhase = BackupTransitionPhase.IDLE
    private val stateListeners = java.util.concurrent.CopyOnWriteArrayList<(DailyBackupEffectiveState) -> Unit>()

    private fun confirmedEnabledLocked(store: Store): Boolean {
        val current = confirmedEnabled
        if (current != null) return current
        val loaded = store.isEnabled()
        confirmedEnabled = loaded
        return loaded
    }

    private fun confirmedCleanupPendingLocked(store: Store): Boolean {
        val current = confirmedCleanupPending
        if (current != null) return current
        val loaded = store.isCleanupPending()
        confirmedCleanupPending = loaded
        return loaded
    }

    private fun snapshotStateLocked(store: Store): DailyBackupEffectiveState {
        val enabled = confirmedEnabledLocked(store)
        val allowed = enabled && phase == BackupTransitionPhase.IDLE
        return DailyBackupEffectiveState(
            confirmedEnabled = enabled,
            workerAllowed = allowed,
            phase = phase
        )
    }

    private fun notifyListeners(state: DailyBackupEffectiveState) {
        stateListeners.forEach { listener ->
            try {
                listener(state)
            } catch (_: Exception) {
                // ignore listener failure
            }
        }
    }

    fun effectiveState(store: Store): DailyBackupEffectiveState = synchronized(stateLock) {
        snapshotStateLocked(store)
    }

    fun addStateListener(listener: (DailyBackupEffectiveState) -> Unit) {
        stateListeners.add(listener)
    }

    fun removeStateListener(listener: (DailyBackupEffectiveState) -> Unit) {
        stateListeners.remove(listener)
    }

    fun enable(
        store: Store,
        initialStatus: String = "已授权，等待备份",
        scheduleWork: () -> Unit = {}
    ): Boolean {
        val (targetGen, state) = synchronized(stateLock) {
            confirmedEnabledLocked(store)
            confirmedCleanupPendingLocked(store)
            generation++
            phase = BackupTransitionPhase.ENABLING
            generation to snapshotStateLocked(store)
        }
        notifyListeners(state)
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
        val (targetGen, state) = synchronized(stateLock) {
            generation++
            phase = BackupTransitionPhase.ENABLING
            val enabled = confirmedEnabled ?: false
            generation to DailyBackupEffectiveState(
                confirmedEnabled = enabled,
                workerAllowed = false,
                phase = phase
            )
        }
        notifyListeners(state)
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
        val outcome: BackupTransitionOutcome
        val updatedState: DailyBackupEffectiveState?
        synchronized(commitLock) {
            val shouldProceed = synchronized(stateLock) {
                confirmedEnabledLocked(store)
                confirmedCleanupPendingLocked(store)
                generation == targetGen
            }
            if (!shouldProceed) return BackupTransitionOutcome.SUPERSEDED
            beforeCommit()
            // 在 stateLock 之外执行耐久写盘，确保并发 UI 请求可立即入队而不等待磁盘 commit
            val ok = try {
                store.commitEnabled(initialStatus)
            } catch (_: Exception) {
                false
            }
            synchronized(stateLock) {
                if (ok) {
                    confirmedEnabled = true
                }
                if (generation != targetGen) {
                    outcome = BackupTransitionOutcome.SUPERSEDED
                    updatedState = snapshotStateLocked(store)
                } else if (ok) {
                    phase = BackupTransitionPhase.IDLE
                    outcome = BackupTransitionOutcome.COMMITTED
                    updatedState = snapshotStateLocked(store)
                } else {
                    // 提交失败：保留之前已确认的持久状态，保守阻断 Worker 并显式标记失败以便重试
                    phase = BackupTransitionPhase.ENABLE_FAILED
                    outcome = BackupTransitionOutcome.FAILED
                    updatedState = snapshotStateLocked(store)
                }
            }
        }
        updatedState?.let { notifyListeners(it) }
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
        val (targetGen, state) = synchronized(stateLock) {
            confirmedEnabledLocked(store)
            confirmedCleanupPendingLocked(store)
            generation++
            phase = BackupTransitionPhase.DISABLING
            generation to snapshotStateLocked(store)
        }
        notifyListeners(state)
        return executeDisableTransition(store, outboxDir, targetGen, cancelWork) ==
            BackupTransitionOutcome.COMMITTED
    }

    fun requestDisable(
        store: Store,
        outboxDir: File,
        cancelWork: () -> Unit,
        onResult: (BackupTransitionOutcome) -> Unit = {}
    ) {
        // 仅在内存中递增代际并置位 DISABLING（绝不等待 commitLock，零磁盘 I/O），立即阻断运行中与新 Worker 上传
        val (targetGen, state) = synchronized(stateLock) {
            generation++
            phase = BackupTransitionPhase.DISABLING
            val enabled = confirmedEnabled ?: true
            generation to DailyBackupEffectiveState(
                confirmedEnabled = enabled,
                workerAllowed = false,
                phase = phase
            )
        }
        notifyListeners(state)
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
        val updatedState: DailyBackupEffectiveState?
        synchronized(commitLock) {
            val shouldProceed = synchronized(stateLock) {
                confirmedEnabledLocked(store)
                confirmedCleanupPendingLocked(store)
                generation == targetGen
            }
            if (!shouldProceed) return BackupTransitionOutcome.SUPERSEDED
            // 在 stateLock 之外执行单次原子落盘 enabled=false、cleanup_pending=true 与状态
            val committed = try {
                store.commitDisabled("已暂停")
            } catch (_: Exception) {
                false
            }
            synchronized(stateLock) {
                if (committed) {
                    confirmedEnabled = false
                    confirmedCleanupPending = true
                }
                if (generation != targetGen) {
                    shouldScheduleCleanup = false
                    outcome = BackupTransitionOutcome.SUPERSEDED
                    updatedState = snapshotStateLocked(store)
                } else if (committed) {
                    phase = BackupTransitionPhase.IDLE
                    shouldScheduleCleanup = (activeRuns == 0)
                    outcome = BackupTransitionOutcome.COMMITTED
                    updatedState = snapshotStateLocked(store)
                } else {
                    // 持久化未获确认：保留已确认持久状态（即使 SharedPreferences 内存已被修改），
                    // 维持 DISABLE_FAILED 阻断上传且不隐藏重试入口
                    phase = BackupTransitionPhase.DISABLE_FAILED
                    shouldScheduleCleanup = false
                    outcome = BackupTransitionOutcome.FAILED
                    updatedState = snapshotStateLocked(store)
                }
            }
        }
        updatedState?.let { notifyListeners(it) }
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

    private fun commitCleanupClearedIfMatches(
        store: Store,
        expectedGen: Long,
        requireDisabled: Boolean = false
    ): Boolean = synchronized(commitLock) {
        val stillValid = synchronized(stateLock) {
            generation == expectedGen && (!requireDisabled || (!confirmedEnabledLocked(store) && phase == BackupTransitionPhase.IDLE))
        }
        if (!stillValid) return@synchronized false
        val ok = try {
            store.commitCleanupPending(false)
        } catch (_: Exception) {
            false
        }
        if (ok) {
            synchronized(stateLock) {
                confirmedCleanupPending = false
            }
        }
        ok
    }

    private fun drainPendingCleanup(store: Store, outboxDir: File, expectedGen: Long) {
        synchronized(workLock) {
            val shouldClean = synchronized(stateLock) {
                activeRuns == 0 &&
                    confirmedCleanupPendingLocked(store) &&
                    !confirmedEnabledLocked(store) &&
                    phase == BackupTransitionPhase.IDLE &&
                    generation == expectedGen
            }
            if (!shouldClean) return
            val cleaned = tryCleanOutbox(outboxDir)
            if (cleaned) {
                commitCleanupClearedIfMatches(store, expectedGen, requireDisabled = true)
            }
        }
    }

    private fun isRunActive(store: Store, runGen: Long, isStopped: () -> Boolean): Boolean =
        synchronized(stateLock) {
            !isStopped() && snapshotStateLocked(store).workerAllowed && generation == runGen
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
            if (isStopped() || !snapshotStateLocked(store).workerAllowed) {
                return@synchronized null
            }
            activeRuns++
            generation
        }
        if (runGen == null) {
            val disabledCleanupGen = synchronized(stateLock) {
                if (activeRuns == 0 &&
                    !confirmedEnabledLocked(store) &&
                    phase == BackupTransitionPhase.IDLE &&
                    confirmedCleanupPendingLocked(store)
                ) {
                    generation
                } else {
                    null
                }
            }
            if (disabledCleanupGen != null) {
                val cleaned = tryCleanOutbox(outboxDir)
                if (cleaned) {
                    commitCleanupClearedIfMatches(store, disabledCleanupGen, requireDisabled = true)
                }
            }
            return@synchronized BackupRunOutcome.SUCCESS
        }

        fun writeStatusIfActive(msg: String) {
            synchronized(stateLock) {
                if (!isStopped() && snapshotStateLocked(store).workerAllowed && generation == runGen) {
                    store.putStatus(stampStatusTime() + " · " + msg)
                }
            }
        }

        var stage = "本机加密校验失败，请检查口令和空间"
        try {
            // 若此前停用时排队的清理未完成或失败，必须确认清理成功并持久化清除标记后，才能写入或扫描上传
            val needsStaleCleanup = synchronized(stateLock) { confirmedCleanupPendingLocked(store) }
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
                val cleared = commitCleanupClearedIfMatches(store, runGen, requireDisabled = false)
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
                    if (!isStopped() && snapshotStateLocked(store).workerAllowed && generation == runGen) {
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
                if (activeRuns == 0 &&
                    confirmedCleanupPendingLocked(store) &&
                    !confirmedEnabledLocked(store) &&
                    phase == BackupTransitionPhase.IDLE
                ) {
                    generation
                } else {
                    null
                }
            }
            if (cleanGen != null) {
                val cleaned = tryCleanOutbox(outboxDir)
                if (cleaned) {
                    commitCleanupClearedIfMatches(store, cleanGen, requireDisabled = true)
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

    fun effectiveState(c: Context): DailyBackupEffectiveState = coordinator.effectiveState(store(c))

    fun enable(c: Context): Boolean = coordinator.enable(store(c))

    fun enableAsync(c: Context, onResult: (BackupTransitionOutcome) -> Unit = {}) {
        val appCtx = c.applicationContext
        val backupStore = store(appCtx)
        val mainExecutor = ContextCompat.getMainExecutor(appCtx)
        var wasEnabledBeforeCommit = false
        coordinator.requestEnable(
            store = backupStore,
            beforeCommit = { wasEnabledBeforeCommit = coordinator.effectiveState(backupStore).confirmedEnabled },
            scheduleWork = {
                schedule(appCtx)
                if (!wasEnabledBeforeCommit) manual(appCtx)
            },
            onResult = { outcome -> mainExecutor.execute { onResult(outcome) } }
        )
    }

    fun schedule(c: Context) {
        if (!effectiveState(c).workerAllowed) return
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(PERIOD, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DailyWorker>(6, TimeUnit.HOURS)
                .setConstraints(networkConstraints())
                .build())
    }
    fun manual(c: Context) {
        if (!effectiveState(c).workerAllowed) return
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
