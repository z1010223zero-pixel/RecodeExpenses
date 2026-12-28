package com.example.recordexpenses

import com.example.recordexpenses.sync.BackupMetadataStore
import com.example.recordexpenses.sync.BackupRunOutcome
import com.example.recordexpenses.sync.BackupTransitionOutcome
import com.example.recordexpenses.sync.BackupTransitionPhase
import com.example.recordexpenses.sync.DailyBackup
import com.example.recordexpenses.sync.DailyBackupCoordinator
import com.example.recordexpenses.sync.DurableBackupStateFile
import com.example.recordexpenses.sync.SplitBackupStore
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class DailyBackupTest {
    private class FakeBackupStore(initialEnabled: Boolean = true) : DailyBackupCoordinator.Store {
        @Volatile private var enabled: Boolean = initialEnabled
        @Volatile private var cleanupPending: Boolean = false
        private val strings = mutableMapOf<String, String>()
        private val ints = mutableMapOf<String, Int>()
        val statusHistory = CopyOnWriteArrayList<String>()

        @Synchronized override fun isEnabled(): Boolean = enabled
        @Synchronized override fun isCleanupPending(): Boolean = cleanupPending
        @Synchronized override fun commitEnabled(initialStatus: String): Boolean {
            enabled = true
            strings["status"] = initialStatus
            statusHistory.add(initialStatus)
            return true
        }
        @Synchronized override fun commitDisabled(status: String): Boolean {
            enabled = false
            cleanupPending = true
            strings["status"] = status
            statusHistory.add(status)
            return true
        }
        @Synchronized override fun commitCleanupPending(pending: Boolean): Boolean {
            cleanupPending = pending
            return true
        }
        @Synchronized override fun getString(key: String): String? = strings[key]
        @Synchronized override fun getInt(key: String, defaultValue: Int): Int = ints[key] ?: defaultValue
        @Synchronized override fun putStatus(message: String) {
            strings["status"] = message
            statusHistory.add(message)
        }
        @Synchronized override fun putLast(timestamp: String) {
            strings["last"] = timestamp
        }
        @Synchronized override fun commitSnapshotMeta(count: Int, manual: Boolean, id: String, day: String): Boolean {
            ints["count"] = count
            if (manual) strings["manual"] = id else strings["day"] = day
            return true
        }
    }

    /**
     * 基于磁盘文件的独立持久化 Store，每次新建实例都会从磁盘重新加载，
     * 用于验证跨进程重建时的原子持久化与清理状态一致性（而非复用同一内存 Fake）。
     */
    private class FileBackedBackupStore(private val prefsFile: File) : DailyBackupCoordinator.Store {
        private val props = Properties()

        init {
            if (prefsFile.exists()) {
                FileInputStream(prefsFile).use { props.load(it) }
            }
        }

        private fun flushAtomically(): Boolean {
            val parent = prefsFile.parentFile ?: return false
            if (!parent.exists() && !parent.mkdirs()) return false
            val tmp = File(parent, prefsFile.name + ".tmp")
            return try {
                FileOutputStream(tmp).use { out ->
                    props.store(out, "daily-backup-store")
                    out.fd.sync()
                }
                Files.move(
                    tmp.toPath(),
                    prefsFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
                true
            } catch (_: Exception) {
                tmp.delete()
                false
            }
        }

        @Synchronized override fun isEnabled(): Boolean = props.getProperty("enabled", "false").toBoolean()
        @Synchronized override fun isCleanupPending(): Boolean = props.getProperty("cleanup_pending", "false").toBoolean()
        @Synchronized override fun commitEnabled(initialStatus: String): Boolean {
            props.setProperty("enabled", "true")
            props.setProperty("status", initialStatus)
            return flushAtomically()
        }
        @Synchronized override fun commitDisabled(status: String): Boolean {
            props.setProperty("enabled", "false")
            props.setProperty("cleanup_pending", "true")
            props.setProperty("status", status)
            return flushAtomically()
        }
        @Synchronized override fun commitCleanupPending(pending: Boolean): Boolean {
            props.setProperty("cleanup_pending", pending.toString())
            return flushAtomically()
        }
        @Synchronized override fun getString(key: String): String? = props.getProperty(key)
        @Synchronized override fun getInt(key: String, defaultValue: Int): Int =
            props.getProperty(key)?.toIntOrNull() ?: defaultValue
        @Synchronized override fun putStatus(message: String) {
            props.setProperty("status", message)
            flushAtomically()
        }
        @Synchronized override fun putLast(timestamp: String) {
            props.setProperty("last", timestamp)
            flushAtomically()
        }
        @Synchronized override fun commitSnapshotMeta(count: Int, manual: Boolean, id: String, day: String): Boolean {
            props.setProperty("count", count.toString())
            if (manual) props.setProperty("manual", id) else props.setProperty("day", day)
            return flushAtomically()
        }
    }

    @Test fun periodicGuardUsesCalendarDate() {
        val id = UUID.randomUUID()
        assertTrue(DailyBackup.due("20261231", null, false, null, id))
        assertFalse(DailyBackup.due("20261231", "20261231", false, null, id))
        assertTrue(DailyBackup.due("20270101", "20261231", false, null, id))
    }

    @Test fun retriesDoNotCreateAnotherManualSnapshot() {
        val id = UUID.randomUUID()
        assertFalse(DailyBackup.due("20261231", null, true, id.toString(), id))
        assertTrue(DailyBackup.due("20261231", "20261231", true, id.toString(), UUID.randomUUID()))
    }

    @Test fun distinctNamesForSameDay() {
        val names = List(1000) { DailyBackup.name("20261231", UUID.randomUUID()) }
        assertEquals(1000, names.distinct().size)
        assertTrue(names.all { it.startsWith("RecordExpenses-20261231-") && it.endsWith(".rebk") })
    }

    @Test fun disableDuringWriteBlocksUploadSuppressesStaleStatusAndCleansAfterFinish() {
        val dir = Files.createTempDirectory("daily-backup-mid-write").toFile()
        val workerExec = Executors.newSingleThreadExecutor()
        try {
            val store = FakeBackupStore(initialEnabled = true)
            val coordinator = DailyBackupCoordinator(cleanupExecutor = { it.run() })
            val writeEntered = CountDownLatch(1)
            val allowWriteFinish = CountDownLatch(1)
            val uploadCalls = AtomicInteger(0)
            val cancelCalls = AtomicInteger(0)

            val future = workerExec.submit<BackupRunOutcome> {
                coordinator.runWork(
                    store = store,
                    outboxDir = dir,
                    day = "20261228",
                    manual = false,
                    runId = UUID.randomUUID(),
                    runAttemptCount = 0,
                    isStopped = { false },
                    stampStatusTime = { "12-28 10:00" },
                    stampLastTime = { "2026-12-28 10:00" },
                    writeSnapshot = { tmp ->
                        tmp.writeText("partial-snapshot")
                        writeEntered.countDown()
                        assertTrue(allowWriteFinish.await(5, TimeUnit.SECONDS))
                        // 关闭期间不应把正在写入的临时文件删掉
                        assertTrue("writing.tmp should survive until writer exits", tmp.exists())
                        42
                    },
                    uploadFile = { uploadCalls.incrementAndGet() }
                )
            }

            assertTrue(writeEntered.await(5, TimeUnit.SECONDS))
            // 写入中调用 disable：必须立即返回，不阻塞且不破坏正在写入的 tmp
            coordinator.disable(store, dir) { cancelCalls.incrementAndGet() }
            assertFalse(store.isEnabled())
            assertEquals("已暂停", store.getString("status"))
            assertEquals(1, cancelCalls.get())
            assertTrue(File(dir, "writing.tmp").exists())

            allowWriteFinish.countDown()
            assertEquals(BackupRunOutcome.SUCCESS, future.get(5, TimeUnit.SECONDS))

            // 严禁发起后续上传、严禁写入过时状态、收尾后临时目录必须干净
            assertEquals(0, uploadCalls.get())
            assertEquals("已暂停", store.getString("status"))
            assertNull(store.getString("last"))
            assertNull(store.getString("day"))
            assertTrue(dir.listFiles().orEmpty().isEmpty())
        } finally {
            workerExec.shutdownNow()
            dir.deleteRecursively()
        }
    }

    @Test fun disableDuringUploadPreventsNextUploadAndStaleErrorStatus() {
        val dir = Files.createTempDirectory("daily-backup-mid-upload").toFile()
        val workerExec = Executors.newSingleThreadExecutor()
        try {
            val file1 = File(dir, "RecordExpenses-20261227-1.rebk").apply { writeText("one") }
            val file2 = File(dir, "RecordExpenses-20261228-2.rebk").apply { writeText("two") }
            val store = FakeBackupStore(initialEnabled = true)
            store.commitSnapshotMeta(10, false, UUID.randomUUID().toString(), "20261228")
            val coordinator = DailyBackupCoordinator(cleanupExecutor = { it.run() })
            val uploadEntered = CountDownLatch(1)
            val allowUploadFinish = CountDownLatch(1)
            val uploadedFiles = CopyOnWriteArrayList<String>()

            val future = workerExec.submit<BackupRunOutcome> {
                coordinator.runWork(
                    store = store,
                    outboxDir = dir,
                    day = "20261228",
                    manual = false,
                    runId = UUID.randomUUID(),
                    runAttemptCount = 0,
                    isStopped = { false },
                    stampStatusTime = { "12-28 10:05" },
                    stampLastTime = { "2026-12-28 10:05" },
                    writeSnapshot = { error("already due done") },
                    uploadFile = { f ->
                        uploadedFiles.add(f.name)
                        uploadEntered.countDown()
                        assertTrue(allowUploadFinish.await(5, TimeUnit.SECONDS))
                        // 模拟上传因取消/断网抛出异常
                        throw IOException("Drive HTTP 500")
                    }
                )
            }

            assertTrue(uploadEntered.await(5, TimeUnit.SECONDS))
            coordinator.disable(store, dir) {}
            assertEquals("已暂停", store.getString("status"))

            allowUploadFinish.countDown()
            assertEquals(BackupRunOutcome.SUCCESS, future.get(5, TimeUnit.SECONDS))

            // 第二个文件严禁上传，且异常不得覆盖「已暂停」状态
            assertEquals(listOf(file1.name), uploadedFiles)
            assertEquals("已暂停", store.getString("status"))
            assertNull(store.getString("last"))
            assertFalse(file1.exists())
            assertFalse(file2.exists())
        } finally {
            workerExec.shutdownNow()
            dir.deleteRecursively()
        }
    }

    @Test fun disableCleanupRunsOffCallerThreadAndSupportsRepeatRestartAndReenable() {
        val dir = Files.createTempDirectory("daily-backup-lifecycle").toFile()
        try {
            File(dir, "RecordExpenses-20261228-stale.rebk").writeText("stale")
            File(dir, "writing.tmp").writeText("tmp")
            val store = FakeBackupStore(initialEnabled = true)
            val queuedCleanups = mutableListOf<Runnable>()
            val coordinator = DailyBackupCoordinator(cleanupExecutor = { queuedCleanups.add(it) })

            // 1. 空闲时关闭：清理任务投递到后台队列，不阻塞调用方线程
            coordinator.disable(store, dir) {}
            assertEquals(1, queuedCleanups.size)
            assertEquals(2, dir.listFiles().orEmpty().size)

            // 2. 重复关闭保持幂等
            coordinator.disable(store, dir) {}
            assertEquals(2, queuedCleanups.size)
            queuedCleanups.forEach { it.run() }
            assertTrue(dir.listFiles().orEmpty().isEmpty())

            // 3. 重启模拟（新 coordinator 共享持久化 store）：保持关闭状态，Worker 直接退出不写状态
            val restarted = DailyBackupCoordinator(cleanupExecutor = { it.run() })
            val uploadCount = AtomicInteger(0)
            val skippedOutcome = restarted.runWork(
                store = store,
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-29 08:00" },
                stampLastTime = { "2026-12-29 08:00" },
                writeSnapshot = { error("must not write while disabled") },
                uploadFile = { uploadCount.incrementAndGet() }
            )
            assertEquals(BackupRunOutcome.SUCCESS, skippedOutcome)
            assertEquals(0, uploadCount.get())
            assertEquals("已暂停", store.getString("status"))

            // 4. 再次启用后恢复正常写入与上传
            restarted.enable(store)
            assertTrue(store.isEnabled())
            val resumedOutcome = restarted.runWork(
                store = store,
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-29 08:05" },
                stampLastTime = { "2026-12-29 08:05" },
                writeSnapshot = { tmp ->
                    tmp.writeText("fresh-snapshot")
                    7
                },
                uploadFile = { uploadCount.incrementAndGet() }
            )
            assertEquals(BackupRunOutcome.SUCCESS, resumedOutcome)
            assertEquals(1, uploadCount.get())
            assertEquals("12-29 08:05 · 已验证 · 7 笔", store.getString("status"))
            assertEquals("2026-12-29 08:05", store.getString("last"))
            assertTrue(dir.listFiles().orEmpty().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun interruptedCleanupSurvivesProcessRestartAndReenableWithoutUploadingStaleFiles() {
        val root = Files.createTempDirectory("daily-backup-restart-stale").toFile()
        val dir = File(root, "outbox").apply { mkdirs() }
        val prefsFile = File(root, "backup.properties")
        try {
            val staleRebk = File(dir, "RecordExpenses-20261227-stale.rebk").apply { writeText("old-stale-backup") }
            val staleTmp = File(dir, "writing.tmp").apply { writeText("old-tmp") }
            val storeBeforeCrash = FileBackedBackupStore(prefsFile).apply { commitEnabled("已开启") }
            val droppedQueue = mutableListOf<Runnable>()
            val beforeCrash = DailyBackupCoordinator(cleanupExecutor = { droppedQueue.add(it) })

            // 1. 停用后原子持久化 enabled=false + cleanup_pending=true，清理任务仅入队（不阻塞 UI），模拟进程在清理执行前被杀
            beforeCrash.disable(storeBeforeCrash, dir) {}
            assertEquals(1, droppedQueue.size)
            assertTrue(staleRebk.exists())
            assertTrue(staleTmp.exists())

            // 2. 进程重建：用全新的独立 FileBackedBackupStore 从磁盘读取状态，验证停用与待清理状态一致落盘
            val storeAfterRestart = FileBackedBackupStore(prefsFile)
            assertFalse(storeAfterRestart.isEnabled())
            assertTrue("停用与待清理意图必须作为一致状态落盘", storeAfterRestart.isCleanupPending())
            assertEquals("已暂停", storeAfterRestart.getString("status"))

            val afterRestart = DailyBackupCoordinator(cleanupExecutor = { it.run() })
            afterRestart.enable(storeAfterRestart)
            assertTrue(FileBackedBackupStore(prefsFile).isEnabled())
            assertTrue("重新启用在旧残留未清理前不得清除待清理标记", FileBackedBackupStore(prefsFile).isCleanupPending())

            val uploadedNames = CopyOnWriteArrayList<String>()
            val outcome = afterRestart.runWork(
                store = storeAfterRestart,
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-29 09:00" },
                stampLastTime = { "2026-12-29 09:00" },
                writeSnapshot = { tmp ->
                    assertFalse("写入新快照前旧残留应已被清理", staleRebk.exists())
                    tmp.writeText("fresh-20261229")
                    12
                },
                uploadFile = { f -> uploadedNames.add(f.name) }
            )
            assertEquals(BackupRunOutcome.SUCCESS, outcome)
            assertFalse(FileBackedBackupStore(prefsFile).isCleanupPending())
            assertEquals("严禁误传旧文件，只应上传本次新生成的快照", 1, uploadedNames.size)
            assertFalse(uploadedNames.contains(staleRebk.name))
            assertTrue(uploadedNames.single().startsWith("RecordExpenses-20261229-"))
            assertEquals("12-29 09:00 · 已验证 · 12 笔", FileBackedBackupStore(prefsFile).getString("status"))
            assertTrue(dir.listFiles().orEmpty().isEmpty())

            // 3. 停用后中断清理队列、独立进程重建且仍处于停用态时，残留 Worker 唤醒应清理旧文件且不上传
            val stale2 = File(dir, "RecordExpenses-20261228-stale2.rebk").apply { writeText("old-2") }
            val droppedQueue2 = mutableListOf<Runnable>()
            DailyBackupCoordinator(cleanupExecutor = { droppedQueue2.add(it) })
                .disable(FileBackedBackupStore(prefsFile), dir) {}
            assertTrue(FileBackedBackupStore(prefsFile).isCleanupPending())
            assertTrue(stale2.exists())

            val restartedDisabledStore = FileBackedBackupStore(prefsFile)
            val restartedDisabled = DailyBackupCoordinator(cleanupExecutor = { it.run() })
            val skippedUploads = AtomicInteger(0)
            val disabledOutcome = restartedDisabled.runWork(
                store = restartedDisabledStore,
                outboxDir = dir,
                day = "20261230",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-30 09:00" },
                stampLastTime = { "2026-12-30 09:00" },
                writeSnapshot = { error("must not write while disabled") },
                uploadFile = { skippedUploads.incrementAndGet() }
            )
            assertEquals(BackupRunOutcome.SUCCESS, disabledOutcome)
            assertEquals(0, skippedUploads.get())
            assertFalse(stale2.exists())
            assertFalse(FileBackedBackupStore(prefsFile).isCleanupPending())
            assertEquals("已暂停", FileBackedBackupStore(prefsFile).getString("status"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun failedCleanupRetainsPendingIntentBlocksStaleUploadAndRecoversNonBlocking() {
        val root = Files.createTempDirectory("daily-backup-cleanup-failure-recovery").toFile()
        val dir = File(root, "outbox").apply { mkdirs() }
        val prefsFile = File(root, "backup.properties")
        try {
            val staleRebk = File(dir, "RecordExpenses-20261227-stale.rebk").apply { writeText("stale-secret") }
            val staleTmp = File(dir, "writing.tmp").apply { writeText("stale-tmp") }

            // 1. 停用时后台清理异步执行且受控失败，验证调用线程不阻塞且磁盘保留 cleanup_pending=true
            val store1 = FileBackedBackupStore(prefsFile).apply { commitEnabled("已开启") }
            val queuedCleanups = mutableListOf<Runnable>()
            val failMode = AtomicInteger(1) // 1 = return false, 2 = throw IOException, 0 = real clean
            val controlledCleaner: (File) -> Boolean = { targetDir ->
                when (failMode.get()) {
                    1 -> false
                    2 -> throw IOException("simulated busy outbox")
                    else -> DailyBackupCoordinator.cleanOutboxFiles(targetDir)
                }
            }
            val coordinator1 = DailyBackupCoordinator(
                cleanupExecutor = { queuedCleanups.add(it) },
                outboxCleaner = controlledCleaner
            )
            coordinator1.disable(store1, dir) {}
            assertEquals("清理必须投递到后台队列，不得阻塞 UI 调用线程", 1, queuedCleanups.size)
            queuedCleanups.single().run()

            // 清理失败后，独立重载磁盘 Store 仍必须保持 disabled + cleanup_pending=true
            val persistedAfterFailedBg = FileBackedBackupStore(prefsFile)
            assertFalse(persistedAfterFailedBg.isEnabled())
            assertTrue("清理失败时严禁清除待清理标记", persistedAfterFailedBg.isCleanupPending())
            assertTrue(staleRebk.exists())
            assertTrue(staleTmp.exists())

            // 2. 独立重建后重新启用：负对照（返回 false 与抛出异常均不得扫描或上传旧文件，返回 RETRY 提供非阻塞恢复路径）
            val store2 = FileBackedBackupStore(prefsFile)
            val coordinator2 = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                outboxCleaner = controlledCleaner
            )
            coordinator2.enable(store2)
            assertTrue(FileBackedBackupStore(prefsFile).isCleanupPending())

            val writeCalled = AtomicBoolean(false)
            val uploadedNames = CopyOnWriteArrayList<String>()

            // 负对照 A：cleaner 返回 false
            val retry1 = coordinator2.runWork(
                store = store2,
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-29 09:01" },
                stampLastTime = { "2026-12-29 09:01" },
                writeSnapshot = { writeCalled.set(true); 5 },
                uploadFile = { f -> uploadedNames.add(f.name) }
            )
            assertEquals(BackupRunOutcome.RETRY, retry1)
            assertFalse("清理未确认成功前不得写入新快照", writeCalled.get())
            assertTrue("清理未确认成功前严禁上传旧快照", uploadedNames.isEmpty())
            assertTrue("磁盘必须继续保留待清理标记", FileBackedBackupStore(prefsFile).isCleanupPending())
            assertEquals("12-29 09:01 · 旧备份清理未完成，暂未上传，稍后自动重试", FileBackedBackupStore(prefsFile).getString("status"))

            // 负对照 B：cleaner 抛出异常
            failMode.set(2)
            val retry2 = coordinator2.runWork(
                store = FileBackedBackupStore(prefsFile),
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 1,
                isStopped = { false },
                stampStatusTime = { "12-29 09:05" },
                stampLastTime = { "2026-12-29 09:05" },
                writeSnapshot = { writeCalled.set(true); 5 },
                uploadFile = { f -> uploadedNames.add(f.name) }
            )
            assertEquals(BackupRunOutcome.RETRY, retry2)
            assertFalse(writeCalled.get())
            assertTrue(uploadedNames.isEmpty())
            assertTrue(FileBackedBackupStore(prefsFile).isCleanupPending())

            // 3. 正对照：清理恢复成功后，旧快照被彻底删除且从未上传，新快照可正常生成并上传
            failMode.set(0)
            val recoveredStore = FileBackedBackupStore(prefsFile)
            val recoveredOutcome = coordinator2.runWork(
                store = recoveredStore,
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 2,
                isStopped = { false },
                stampStatusTime = { "12-29 09:10" },
                stampLastTime = { "2026-12-29 09:10" },
                writeSnapshot = { tmp ->
                    assertFalse("恢复清理后旧文件应已删除", staleRebk.exists())
                    assertFalse(staleTmp.exists())
                    tmp.writeText("fresh-recovered-snapshot")
                    9
                },
                uploadFile = { f -> uploadedNames.add(f.name) }
            )
            assertEquals(BackupRunOutcome.SUCCESS, recoveredOutcome)
            assertFalse("确认清理成功后应持久化清除标记", FileBackedBackupStore(prefsFile).isCleanupPending())
            assertEquals(1, uploadedNames.size)
            assertFalse(uploadedNames.contains(staleRebk.name))
            assertTrue(uploadedNames.single().startsWith("RecordExpenses-20261229-"))
            assertEquals("12-29 09:10 · 已验证 · 9 笔", FileBackedBackupStore(prefsFile).getString("status"))
            assertTrue(dir.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun cleanOutboxFilesVerifiesDeletionAndHandlesInvalidDirectory() {
        val root = Files.createTempDirectory("daily-backup-clean-verify").toFile()
        try {
            val missingDir = File(root, "does-not-exist")
            assertTrue(DailyBackupCoordinator.cleanOutboxFiles(missingDir))

            val notADir = File(root, "not-a-dir").apply { writeText("regular-file") }
            assertFalse(DailyBackupCoordinator.cleanOutboxFiles(notADir))

            val outbox = File(root, "outbox").apply { mkdirs() }
            val rebk = File(outbox, "RecordExpenses-20261228-a.rebk").apply { writeText("a") }
            val tmp = File(outbox, "writing.tmp").apply { writeText("tmp") }
            val unrelated = File(outbox, "keep.txt").apply { writeText("keep") }

            assertTrue(DailyBackupCoordinator.cleanOutboxFiles(outbox))
            assertFalse(rebk.exists())
            assertFalse(tmp.exists())
            assertTrue(unrelated.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    /**
     * 可控提交失败的持久化 Store 包装器：
     * 失败分支严格不修改底层磁盘文件并返回 false，用于验证未获确认时不伪造成功状态、不误调度且支持重试恢复。
     */
    private class ControllableCommitStore(
        private val delegate: DailyBackupCoordinator.Store,
        val failEnable: AtomicBoolean = AtomicBoolean(false),
        val failDisable: AtomicBoolean = AtomicBoolean(false)
    ) : DailyBackupCoordinator.Store by delegate {
        override fun commitEnabled(initialStatus: String): Boolean {
            if (failEnable.get()) return false
            return delegate.commitEnabled(initialStatus)
        }

        override fun commitDisabled(status: String): Boolean {
            if (failDisable.get()) return false
            return delegate.commitDisabled(status)
        }
    }

    @Test fun enableCommitFailureDoesNotScheduleWorkOrFakeSuccessAndRecoversOnRetry() {
        val root = Files.createTempDirectory("daily-backup-enable-commit-fail").toFile()
        val dir = File(root, "outbox").apply { mkdirs() }
        val prefsFile = File(root, "backup.properties")
        try {
            // 初始磁盘状态：已停用且无待清理文件
            FileBackedBackupStore(prefsFile).apply {
                commitDisabled("已暂停")
                commitCleanupPending(false)
            }

            val failEnable = AtomicBoolean(true)
            val store = ControllableCommitStore(FileBackedBackupStore(prefsFile), failEnable = failEnable)
            val transitionQueue = mutableListOf<Runnable>()
            val coordinator = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { transitionQueue.add(it) }
            )

            val scheduleCalls = AtomicInteger(0)
            val results = CopyOnWriteArrayList<BackupTransitionOutcome>()

            // 1. 启用请求异步入队，不阻塞 UI 调用线程
            coordinator.requestEnable(
                store = store,
                initialStatus = "已授权，等待备份",
                scheduleWork = { scheduleCalls.incrementAndGet() },
                onResult = { results.add(it) }
            )
            assertEquals("状态转换必须投递到后台队列，不得阻塞调用线程", 1, transitionQueue.size)
            assertTrue("入队前尚未执行回调", results.isEmpty())
            assertEquals(0, scheduleCalls.get())

            // 2. 后台执行提交失败：明确反馈 FAILED、不得调度 WorkManager、磁盘保持 disabled
            transitionQueue.removeAt(0).run()
            assertEquals(listOf(BackupTransitionOutcome.FAILED), results)
            assertEquals("启用持久化失败时严禁继续调度", 0, scheduleCalls.get())
            val reloadedAfterFail = FileBackedBackupStore(prefsFile)
            assertFalse("独立重建磁盘状态仍应为关闭", reloadedAfterFail.isEnabled())
            assertEquals("不得写入虚假的已授权状态", "已暂停", reloadedAfterFail.getString("status"))

            // 此时即使有残留 Worker 唤醒也不得写入或上传
            val uploadsDuringFail = AtomicInteger(0)
            val skippedOutcome = DailyBackupCoordinator(cleanupExecutor = { it.run() }).runWork(
                store = reloadedAfterFail,
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-29 10:00" },
                stampLastTime = { "2026-12-29 10:00" },
                writeSnapshot = { error("must not write when enable commit failed") },
                uploadFile = { uploadsDuringFail.incrementAndGet() }
            )
            assertEquals(BackupRunOutcome.SUCCESS, skippedOutcome)
            assertEquals(0, uploadsDuringFail.get())

            // 3. 磁盘恢复后重试启用：持久化成功、触发调度、独立重建后可正常备份上传
            failEnable.set(false)
            coordinator.requestEnable(
                store = store,
                initialStatus = "已授权，等待备份",
                scheduleWork = { scheduleCalls.incrementAndGet() },
                onResult = { results.add(it) }
            )
            assertEquals(1, transitionQueue.size)
            transitionQueue.removeAt(0).run()
            assertEquals(listOf(BackupTransitionOutcome.FAILED, BackupTransitionOutcome.COMMITTED), results)
            assertEquals(1, scheduleCalls.get())

            val reloadedAfterRecovery = FileBackedBackupStore(prefsFile)
            assertTrue(reloadedAfterRecovery.isEnabled())
            assertEquals("已授权，等待备份", reloadedAfterRecovery.getString("status"))

            val uploadedNames = CopyOnWriteArrayList<String>()
            val recoveredOutcome = DailyBackupCoordinator(cleanupExecutor = { it.run() }).runWork(
                store = reloadedAfterRecovery,
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-29 10:05" },
                stampLastTime = { "2026-12-29 10:05" },
                writeSnapshot = { tmp -> tmp.writeText("fresh"); 4 },
                uploadFile = { f -> uploadedNames.add(f.name) }
            )
            assertEquals(BackupRunOutcome.SUCCESS, recoveredOutcome)
            assertEquals(1, uploadedNames.size)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun disableCommitFailureCancelsWorkBlocksInProcessUploadPreservesDiskStateAndRecoversOnRetry() {
        val root = Files.createTempDirectory("daily-backup-disable-commit-fail").toFile()
        val dir = File(root, "outbox").apply { mkdirs() }
        val prefsFile = File(root, "backup.properties")
        try {
            val staleRebk = File(dir, "RecordExpenses-20261228-stale.rebk").apply { writeText("stale") }
            FileBackedBackupStore(prefsFile).apply { commitEnabled("已开启") }

            val failDisable = AtomicBoolean(true)
            val store = ControllableCommitStore(FileBackedBackupStore(prefsFile), failDisable = failDisable)
            val transitionQueue = mutableListOf<Runnable>()
            val cleanupQueue = mutableListOf<Runnable>()
            val coordinator = DailyBackupCoordinator(
                cleanupExecutor = { cleanupQueue.add(it) },
                transitionExecutor = { transitionQueue.add(it) }
            )

            val cancelCalls = AtomicInteger(0)
            val results = CopyOnWriteArrayList<BackupTransitionOutcome>()

            // 1. 停用请求入队：零磁盘阻塞返回，同时内存立即阻断同进程内后续上传
            coordinator.requestDisable(
                store = store,
                outboxDir = dir,
                cancelWork = { cancelCalls.incrementAndGet() },
                onResult = { results.add(it) }
            )
            assertEquals(1, transitionQueue.size)
            assertEquals(0, cleanupQueue.size)

            val blockedUploadsBeforeCommit = AtomicInteger(0)
            assertEquals(
                BackupRunOutcome.SUCCESS,
                coordinator.runWork(
                    store = store,
                    outboxDir = dir,
                    day = "20261229",
                    manual = false,
                    runId = UUID.randomUUID(),
                    runAttemptCount = 0,
                    isStopped = { false },
                    stampStatusTime = { "12-29 10:10" },
                    stampLastTime = { "2026-12-29 10:10" },
                    writeSnapshot = { error("must be blocked while disable is pending") },
                    uploadFile = { blockedUploadsBeforeCommit.incrementAndGet() }
                )
            )
            assertEquals(0, blockedUploadsBeforeCommit.get())

            // 2. 后台执行停用提交失败：反馈 FAILED、仍执行安全 cancelWork、持续阻断本进程上传、不污染磁盘状态
            transitionQueue.removeAt(0).run()
            assertEquals(listOf(BackupTransitionOutcome.FAILED), results)
            assertEquals("即使提交失败也必须执行安全取消", 1, cancelCalls.get())
            assertEquals("提交失败时不应误认为已完成并派发清理", 0, cleanupQueue.size)

            val reloadedAfterFail = FileBackedBackupStore(prefsFile)
            assertTrue("提交失败时不应改变持久状态", reloadedAfterFail.isEnabled())
            assertFalse(reloadedAfterFail.isCleanupPending())
            assertEquals("不得伪造已暂停状态落盘", "已开启", reloadedAfterFail.getString("status"))

            // 同进程内仍处于阻断态，防止误传旧快照
            val blockedUploadsAfterFail = AtomicInteger(0)
            assertEquals(
                BackupRunOutcome.SUCCESS,
                coordinator.runWork(
                    store = store,
                    outboxDir = dir,
                    day = "20261229",
                    manual = false,
                    runId = UUID.randomUUID(),
                    runAttemptCount = 0,
                    isStopped = { false },
                    stampStatusTime = { "12-29 10:12" },
                    stampLastTime = { "2026-12-29 10:12" },
                    writeSnapshot = { error("must remain blocked after disable commit failure") },
                    uploadFile = { blockedUploadsAfterFail.incrementAndGet() }
                )
            )
            assertEquals(0, blockedUploadsAfterFail.get())

            // 3. 磁盘恢复后重试停用：原子落盘 enabled=false + cleanup_pending=true + 已暂停，随后异步清理旧文件
            failDisable.set(false)
            coordinator.requestDisable(
                store = store,
                outboxDir = dir,
                cancelWork = { cancelCalls.incrementAndGet() },
                onResult = { results.add(it) }
            )
            assertEquals(1, transitionQueue.size)
            transitionQueue.removeAt(0).run()
            assertEquals(listOf(BackupTransitionOutcome.FAILED, BackupTransitionOutcome.COMMITTED), results)
            assertEquals(2, cancelCalls.get())
            assertEquals(1, cleanupQueue.size)

            val reloadedBeforeClean = FileBackedBackupStore(prefsFile)
            assertFalse(reloadedBeforeClean.isEnabled())
            assertTrue(reloadedBeforeClean.isCleanupPending())
            assertEquals("已暂停", reloadedBeforeClean.getString("status"))

            cleanupQueue.removeAt(0).run()
            assertFalse(staleRebk.exists())
            assertFalse(FileBackedBackupStore(prefsFile).isCleanupPending())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun asyncStateTransitionsRunInOrderOffCallerThreadAndSupersedeStaleDisable() {
        val root = Files.createTempDirectory("daily-backup-ordered-transitions").toFile()
        val dir = File(root, "outbox").apply { mkdirs() }
        val prefsFile = File(root, "backup.properties")
        try {
            FileBackedBackupStore(prefsFile).apply { commitEnabled("已开启") }
            val store = FileBackedBackupStore(prefsFile)
            val transitionQueue = mutableListOf<Runnable>()
            val coordinator = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { transitionQueue.add(it) }
            )
            val cancelCalls = AtomicInteger(0)
            val scheduleCalls = AtomicInteger(0)
            val outcomes = CopyOnWriteArrayList<String>()

            // 连续点击停用再立即重新启用：两者均后台排队，先入队的过时停用被新代际安全跳过，不覆盖最终启用态
            coordinator.requestDisable(
                store = store,
                outboxDir = dir,
                cancelWork = { cancelCalls.incrementAndGet() },
                onResult = { outcomes.add("disable:$it") }
            )
            coordinator.requestEnable(
                store = store,
                initialStatus = "已授权，等待备份",
                scheduleWork = { scheduleCalls.incrementAndGet() },
                onResult = { outcomes.add("enable:$it") }
            )
            assertEquals(2, transitionQueue.size)

            transitionQueue.forEach { it.run() }

            assertEquals(listOf("disable:SUPERSEDED", "enable:COMMITTED"), outcomes)
            assertEquals(0, cancelCalls.get())
            assertEquals(1, scheduleCalls.get())
            val finalStore = FileBackedBackupStore(prefsFile)
            assertTrue(finalStore.isEnabled())
            assertEquals("已授权，等待备份", finalStore.getString("status"))
        } finally {
            root.deleteRecursively()
        }
    }

    /**
     * 模拟 Android SharedPreferencesImpl 的真实失败行为：
     * commitToMemory() 先修改本进程内存映射，随后 writeToFile() 失败返回 false 且不回滚内存值。
     */
    private class SharedPrefsDirtyMemoryStore(
        private val prefsFile: File,
        val failEnable: AtomicBoolean = AtomicBoolean(false),
        val failDisable: AtomicBoolean = AtomicBoolean(false)
    ) : DailyBackupCoordinator.Store {
        private val disk = FileBackedBackupStore(prefsFile)
        @Volatile private var memEnabled: Boolean = disk.isEnabled()
        @Volatile private var memCleanupPending: Boolean = disk.isCleanupPending()
        private val memStrings = mutableMapOf<String, String>().apply {
            disk.getString("status")?.let { put("status", it) }
            disk.getString("last")?.let { put("last", it) }
            disk.getString("day")?.let { put("day", it) }
            disk.getString("manual")?.let { put("manual", it) }
        }

        @Synchronized override fun isEnabled(): Boolean = memEnabled
        @Synchronized override fun isCleanupPending(): Boolean = memCleanupPending

        @Synchronized override fun commitEnabled(initialStatus: String): Boolean {
            // 先改内存（模拟 SharedPreferencesImpl.commitToMemory）
            memEnabled = true
            memStrings["status"] = initialStatus
            if (failEnable.get()) return false
            return disk.commitEnabled(initialStatus)
        }

        @Synchronized override fun commitDisabled(status: String): Boolean {
            // 先改内存（模拟 SharedPreferencesImpl.commitToMemory）
            memEnabled = false
            memCleanupPending = true
            memStrings["status"] = status
            if (failDisable.get()) return false
            return disk.commitDisabled(status)
        }

        @Synchronized override fun commitCleanupPending(pending: Boolean): Boolean {
            memCleanupPending = pending
            return disk.commitCleanupPending(pending)
        }

        @Synchronized override fun getString(key: String): String? = memStrings[key] ?: disk.getString(key)
        @Synchronized override fun getInt(key: String, defaultValue: Int): Int = disk.getInt(key, defaultValue)
        @Synchronized override fun putStatus(message: String) {
            memStrings["status"] = message
            disk.putStatus(message)
        }
        @Synchronized override fun putLast(timestamp: String) {
            memStrings["last"] = timestamp
            disk.putLast(timestamp)
        }
        @Synchronized override fun commitSnapshotMeta(count: Int, manual: Boolean, id: String, day: String): Boolean {
            if (manual) memStrings["manual"] = id else memStrings["day"] = day
            return disk.commitSnapshotMeta(count, manual, id, day)
        }
    }

    @Test fun uiDisableRequestEnqueuesAndBlocksImmediatelyWhilePriorCommitIsBlockedOnLatch() {
        val root = Files.createTempDirectory("daily-backup-commit-latch-contention").toFile()
        val dir = File(root, "outbox").apply { mkdirs() }
        val prefsFile = File(root, "backup.properties")
        val transitionExec = Executors.newSingleThreadExecutor()
        val releaseCommit = CountDownLatch(1)
        try {
            FileBackedBackupStore(prefsFile).apply {
                commitDisabled("已暂停")
                commitCleanupPending(false)
            }
            val staleRebk = File(dir, "RecordExpenses-20261228-stale.rebk").apply { writeText("stale") }
            val commitEntered = CountDownLatch(1)
            val backing = FileBackedBackupStore(prefsFile)
            val blockingStore = object : DailyBackupCoordinator.Store by backing {
                override fun commitEnabled(initialStatus: String): Boolean {
                    commitEntered.countDown()
                    assertTrue("commit latch timed out", releaseCommit.await(5, TimeUnit.SECONDS))
                    return backing.commitEnabled(initialStatus)
                }
            }

            val coordinator = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = transitionExec
            )
            val enableDone = CountDownLatch(1)
            val disableDone = CountDownLatch(1)
            val enableOutcome = CopyOnWriteArrayList<BackupTransitionOutcome>()
            val disableOutcome = CopyOnWriteArrayList<BackupTransitionOutcome>()
            val scheduleCalls = AtomicInteger(0)
            val cancelCalls = AtomicInteger(0)

            // 1. 发起启用，后台线程进入 commitEnabled 并阻塞在合成门闩上
            coordinator.requestEnable(
                store = blockingStore,
                scheduleWork = { scheduleCalls.incrementAndGet() },
                onResult = {
                    enableOutcome.add(it)
                    enableDone.countDown()
                }
            )
            assertTrue("background transition must enter commitEnabled", commitEntered.await(5, TimeUnit.SECONDS))

            // 2. 在前一次提交仍阻塞于门闩时，发起 UI 停用请求：必须在释放门闩前立即入队返回，且停用阻断即时生效
            val uiReturnedBeforeRelease = CountDownLatch(1)
            coordinator.requestDisable(
                store = blockingStore,
                outboxDir = dir,
                cancelWork = { cancelCalls.incrementAndGet() },
                onResult = {
                    disableOutcome.add(it)
                    disableDone.countDown()
                }
            )
            uiReturnedBeforeRelease.countDown()
            assertEquals(0L, uiReturnedBeforeRelease.count)
            val midState = coordinator.effectiveState(blockingStore)
            assertEquals(BackupTransitionPhase.DISABLING, midState.phase)
            assertFalse("停用阻断必须在慢提交释放前即时生效", midState.workerAllowed)

            // 在慢提交尚未释放时触发 Worker：必须立刻被阻断，0 写入 0 上传
            val uploadsWhileBlocked = AtomicInteger(0)
            assertEquals(
                BackupRunOutcome.SUCCESS,
                coordinator.runWork(
                    store = blockingStore,
                    outboxDir = dir,
                    day = "20261229",
                    manual = false,
                    runId = UUID.randomUUID(),
                    runAttemptCount = 0,
                    isStopped = { false },
                    stampStatusTime = { "12-29 11:00" },
                    stampLastTime = { "2026-12-29 11:00" },
                    writeSnapshot = { error("must be blocked while disable is queued") },
                    uploadFile = { uploadsWhileBlocked.incrementAndGet() }
                )
            )
            assertEquals(0, uploadsWhileBlocked.get())

            // 3. 释放门闩：被覆盖的启用返回 SUPERSEDED 且不调度，随后排队的停用提交完成并清理旧文件
            releaseCommit.countDown()
            assertTrue(enableDone.await(5, TimeUnit.SECONDS))
            assertTrue(disableDone.await(5, TimeUnit.SECONDS))

            assertEquals(listOf(BackupTransitionOutcome.SUPERSEDED), enableOutcome)
            assertEquals(listOf(BackupTransitionOutcome.COMMITTED), disableOutcome)
            assertEquals("被停用覆盖的启用不得触发调度", 0, scheduleCalls.get())
            assertEquals(1, cancelCalls.get())
            val finalState = coordinator.effectiveState(blockingStore)
            assertFalse(finalState.confirmedEnabled)
            assertFalse(finalState.workerAllowed)
            assertEquals(BackupTransitionPhase.IDLE, finalState.phase)
            assertFalse(staleRebk.exists())
            assertFalse(FileBackedBackupStore(prefsFile).isEnabled())
            assertFalse(FileBackedBackupStore(prefsFile).isCleanupPending())
        } finally {
            releaseCommit.countDown()
            transitionExec.shutdownNow()
            root.deleteRecursively()
        }
    }

    @Test fun sharedPrefsDirtyMemoryOnFailedCommitCannotStartBackupOrHideRetryEntryAndRecovers() {
        val root = Files.createTempDirectory("daily-backup-dirty-mem").toFile()
        val dir = File(root, "outbox").apply { mkdirs() }
        val prefsFile = File(root, "backup.properties")
        try {
            FileBackedBackupStore(prefsFile).apply {
                commitDisabled("已暂停")
                commitCleanupPending(false)
            }
            val failEnable = AtomicBoolean(true)
            val failDisable = AtomicBoolean(false)
            val dirtyStore = SharedPrefsDirtyMemoryStore(prefsFile, failEnable = failEnable, failDisable = failDisable)
            val coordinator = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { it.run() }
            )

            // === A. 启用提交失败（模拟 SharedPreferences 内存已变为 true，但磁盘仍为 false） ===
            val scheduleCalls = AtomicInteger(0)
            assertFalse(coordinator.enable(dirtyStore, scheduleWork = { scheduleCalls.incrementAndGet() }))
            assertTrue("验证前置条件：模拟 SharedPreferences 内存已被脏写为 true", dirtyStore.isEnabled())
            assertFalse("磁盘持久状态仍为 false", FileBackedBackupStore(prefsFile).isEnabled())

            val afterEnableFail = coordinator.effectiveState(dirtyStore)
            assertFalse("已确认持久状态不得受脏内存污染", afterEnableFail.confirmedEnabled)
            assertFalse("未确认启用不得允许 Worker 执行", afterEnableFail.workerAllowed)
            assertEquals(BackupTransitionPhase.ENABLE_FAILED, afterEnableFail.phase)
            assertEquals(0, scheduleCalls.get())

            val uploadsAfterEnableFail = AtomicInteger(0)
            coordinator.runWork(
                store = dirtyStore,
                outboxDir = dir,
                day = "20261229",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-29 11:10" },
                stampLastTime = { "2026-12-29 11:10" },
                writeSnapshot = { error("dirty memory must not allow backup write") },
                uploadFile = { uploadsAfterEnableFail.incrementAndGet() }
            )
            assertEquals(0, uploadsAfterEnableFail.get())

            // 磁盘恢复后重试启用 -> 正常确认并上传
            failEnable.set(false)
            assertTrue(coordinator.enable(dirtyStore, scheduleWork = { scheduleCalls.incrementAndGet() }))
            assertEquals(1, scheduleCalls.get())
            val afterEnableRecovery = coordinator.effectiveState(dirtyStore)
            assertTrue(afterEnableRecovery.confirmedEnabled)
            assertTrue(afterEnableRecovery.workerAllowed)
            assertEquals(BackupTransitionPhase.IDLE, afterEnableRecovery.phase)

            val uploadedNames = CopyOnWriteArrayList<String>()
            assertEquals(
                BackupRunOutcome.SUCCESS,
                coordinator.runWork(
                    store = dirtyStore,
                    outboxDir = dir,
                    day = "20261229",
                    manual = false,
                    runId = UUID.randomUUID(),
                    runAttemptCount = 0,
                    isStopped = { false },
                    stampStatusTime = { "12-29 11:12" },
                    stampLastTime = { "2026-12-29 11:12" },
                    writeSnapshot = { tmp -> tmp.writeText("fresh"); 3 },
                    uploadFile = { f -> uploadedNames.add(f.name) }
                )
            )
            assertEquals(1, uploadedNames.size)

            // === B. 停用提交失败（模拟 SharedPreferences 内存已变为 false/cleanup_pending=true，但磁盘仍为 true） ===
            val staleRebk = File(dir, "RecordExpenses-20261229-stale.rebk").apply { writeText("stale") }
            failDisable.set(true)
            val cancelCalls = AtomicInteger(0)
            assertFalse(coordinator.disable(dirtyStore, dir) { cancelCalls.incrementAndGet() })
            assertFalse("验证前置条件：模拟 SharedPreferences 内存已被脏写为 false", dirtyStore.isEnabled())
            assertTrue("磁盘持久状态仍为 true", FileBackedBackupStore(prefsFile).isEnabled())
            assertEquals(1, cancelCalls.get())

            val afterDisableFail = coordinator.effectiveState(dirtyStore)
            assertTrue("已确认持久状态仍为 true，UI 不得隐藏「暂停自动备份」重试入口", afterDisableFail.confirmedEnabled)
            assertFalse("停用失败态必须保守阻断 Worker 与手动备份", afterDisableFail.workerAllowed)
            assertEquals(BackupTransitionPhase.DISABLE_FAILED, afterDisableFail.phase)

            // 保守阻断 Worker：0 写入、0 上传，且不误触发已确认禁用清理
            val uploadsAfterDisableFail = AtomicInteger(0)
            coordinator.runWork(
                store = dirtyStore,
                outboxDir = dir,
                day = "20261230",
                manual = false,
                runId = UUID.randomUUID(),
                runAttemptCount = 0,
                isStopped = { false },
                stampStatusTime = { "12-30 11:15" },
                stampLastTime = { "2026-12-30 11:15" },
                writeSnapshot = { error("must stay blocked after disable commit failure") },
                uploadFile = { uploadsAfterDisableFail.incrementAndGet() }
            )
            assertEquals(0, uploadsAfterDisableFail.get())
            assertTrue(FileBackedBackupStore(prefsFile).isEnabled())

            // 磁盘恢复后重试停用 -> 确认落盘、清理旧文件、恢复 IDLE
            failDisable.set(false)
            assertTrue(coordinator.disable(dirtyStore, dir) { cancelCalls.incrementAndGet() })
            assertEquals(2, cancelCalls.get())
            val afterDisableRecovery = coordinator.effectiveState(dirtyStore)
            assertFalse(afterDisableRecovery.confirmedEnabled)
            assertFalse(afterDisableRecovery.workerAllowed)
            assertEquals(BackupTransitionPhase.IDLE, afterDisableRecovery.phase)
            assertFalse(staleRebk.exists())
            assertFalse(FileBackedBackupStore(prefsFile).isEnabled())
            assertFalse(FileBackedBackupStore(prefsFile).isCleanupPending())
        } finally {
            root.deleteRecursively()
        }
    }

    /**
     * 模拟 Android SharedPreferencesImpl 全量 mMap 刷盘语义的元数据存储：
     * 任何单键写入（putStatus / putLast / commitSnapshotMeta / 外部键）都会把整个内存 map 全量持久化到磁盘，
     * 用于验证即使 SharedPreferences 内存存在脏值并被后续无关成功写入刷盘，独立权威状态文件仍完全不受影响。
     */
    private class FullMapSharedPrefsMetadataStore(private val xmlFile: File) : BackupMetadataStore {
        private val memMap = Properties()

        init {
            if (xmlFile.isFile) {
                FileInputStream(xmlFile).use { memMap.load(it) }
            }
        }

        @Synchronized
        private fun flushFullMap(): Boolean {
            val parent = xmlFile.parentFile ?: return false
            if (!parent.exists() && !parent.mkdirs()) return false
            val tmp = File(parent, xmlFile.name + ".tmp")
            return try {
                FileOutputStream(tmp).use { out ->
                    memMap.store(out, "simulated-shared-prefs-full-map")
                    out.fd.sync()
                }
                Files.move(tmp.toPath(), xmlFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                true
            } catch (_: Exception) {
                tmp.delete()
                false
            }
        }

        /** 模拟内存中残留未确认的旧 SharedPreferences 脏值（尚未刷盘，但会被后续无关写入带盘）。 */
        @Synchronized
        fun injectDirtyMemoryKey(key: String, value: String) {
            memMap.setProperty(key, value)
        }

        @Synchronized override fun getLegacyEnabled(): Boolean = memMap.getProperty("enabled", "false").toBoolean()
        @Synchronized override fun getLegacyCleanupPending(): Boolean = memMap.getProperty("cleanup_pending", "false").toBoolean()
        @Synchronized override fun getString(key: String): String? = memMap.getProperty(key)
        @Synchronized override fun getInt(key: String, defaultValue: Int): Int =
            memMap.getProperty(key)?.toIntOrNull() ?: defaultValue
        @Synchronized override fun putStatus(message: String) {
            memMap.setProperty("status", message)
            flushFullMap()
        }
        @Synchronized override fun putLast(timestamp: String) {
            memMap.setProperty("last", timestamp)
            flushFullMap()
        }
        @Synchronized override fun commitSnapshotMeta(count: Int, manual: Boolean, id: String, day: String): Boolean {
            memMap.setProperty("count", count.toString())
            if (manual) memMap.setProperty("manual", id) else memMap.setProperty("day", day)
            return flushFullMap()
        }
    }

    @Test fun failedStateTransitionFollowedByUnrelatedMetadataFlushCannotActivateOnColdStart() {
        val root = Files.createTempDirectory("daily-backup-cold-start-isolation").toFile()
        val outbox = File(root, "outbox").apply { mkdirs() }
        val stateFile = File(root, "daily-backup-state.properties")
        val prefsXml = File(root, "private_drive_daily.xml")
        try {
            // === A. 失败启用 -> 后续无关元数据成功刷盘（含全量 mMap 脏键） -> 全新冷启动与启动调度 ===
            assertTrue(DurableBackupStateFile(stateFile).commit(enabled = false, cleanupPending = false))

            val failStateWrite = AtomicBoolean(true)
            fun newSplitStore(): Pair<SplitBackupStore, FullMapSharedPrefsMetadataStore> {
                val meta = FullMapSharedPrefsMetadataStore(prefsXml)
                val durable = DurableBackupStateFile(stateFile) { target, props ->
                    if (failStateWrite.get()) false else DurableBackupStateFile.writeAtomically(target, props)
                }
                return SplitBackupStore(durable, meta) to meta
            }

            val (store1, meta1) = newSplitStore()
            val coordinator1 = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { it.run() }
            )
            val scheduleCalls1 = AtomicInteger(0)
            assertFalse(coordinator1.enable(store1, scheduleWork = { scheduleCalls1.incrementAndGet() }))
            assertEquals(0, scheduleCalls1.get())
            assertEquals(BackupTransitionPhase.ENABLE_FAILED, coordinator1.effectiveState(store1).phase)

            // 模拟无关元数据成功写入（例如授权失败状态、时间戳、快照元数据，且 SharedPreferences 内存残留脏 enabled=true 被全量带盘）
            meta1.injectDirtyMemoryKey("enabled", "true")
            store1.putStatus("授权未完成 10")
            store1.putLast("2026-12-28 08:00")
            assertTrue(store1.commitSnapshotMeta(5, false, "run-1", "20261228"))
            // 确认 SharedPreferences 模拟文件确实已被无关写入把脏 enabled=true 刷入磁盘
            assertTrue(FullMapSharedPrefsMetadataStore(prefsXml).getLegacyEnabled())

            // 全新冷启动：全新 Store + 全新 Coordinator + 模拟 Application.onCreate 启动调度
            val (coldStore1, _) = newSplitStore()
            val coldCoordinator1 = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { it.run() }
            )
            val coldState1 = coldCoordinator1.effectiveState(coldStore1)
            assertFalse("未确认的启用绝不能被无关元数据写入带入冷启动有效状态", coldState1.confirmedEnabled)
            assertFalse(coldState1.workerAllowed)
            assertEquals(BackupTransitionPhase.IDLE, coldState1.phase)

            var bootScheduled = 0
            if (coldCoordinator1.effectiveState(coldStore1).workerAllowed) {
                bootScheduled++
            }
            assertEquals("冷启动不得调度未确认启用的备份任务", 0, bootScheduled)

            val coldUploads = AtomicInteger(0)
            assertEquals(
                BackupRunOutcome.SUCCESS,
                coldCoordinator1.runWork(
                    store = coldStore1,
                    outboxDir = outbox,
                    day = "20261229",
                    manual = false,
                    runId = UUID.randomUUID(),
                    runAttemptCount = 0,
                    isStopped = { false },
                    stampStatusTime = { "12-29 12:00" },
                    stampLastTime = { "2026-12-29 12:00" },
                    writeSnapshot = { error("must not write on cold start after failed enable") },
                    uploadFile = { coldUploads.incrementAndGet() }
                )
            )
            assertEquals(0, coldUploads.get())

            // 恢复写盘能力后正式启用 -> 后续冷启动可正常生效并调度
            failStateWrite.set(false)
            assertTrue(coldCoordinator1.enable(coldStore1, scheduleWork = { bootScheduled++ }))
            assertEquals(1, bootScheduled)

            val (coldStoreAfterEnable, _) = newSplitStore()
            val coldCoordinatorAfterEnable = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { it.run() }
            )
            assertTrue(coldCoordinatorAfterEnable.effectiveState(coldStoreAfterEnable).confirmedEnabled)
            assertTrue(coldCoordinatorAfterEnable.effectiveState(coldStoreAfterEnable).workerAllowed)

            // === B. 失败停用 -> 后续无关元数据成功刷盘 -> 全新冷启动 -> 重试停用并完成清理 ===
            val staleRebk = File(outbox, "RecordExpenses-20261229-stale.rebk").apply { writeText("stale") }
            failStateWrite.set(true)
            val (store2, meta2) = newSplitStore()
            val coordinator2 = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { it.run() }
            )
            val cancelCalls = AtomicInteger(0)
            assertFalse(coordinator2.disable(store2, outbox) { cancelCalls.incrementAndGet() })
            assertEquals(1, cancelCalls.get())
            assertEquals(BackupTransitionPhase.DISABLE_FAILED, coordinator2.effectiveState(store2).phase)
            assertFalse(coordinator2.effectiveState(store2).workerAllowed)

            // 即使 SharedPreferences 内存残留脏 enabled=false/cleanup_pending=true 并被无关写入刷盘，独立权威文件仍保持确认态
            meta2.injectDirtyMemoryKey("enabled", "false")
            meta2.injectDirtyMemoryKey("cleanup_pending", "true")
            store2.putStatus("网络波动")

            val (coldStore2, _) = newSplitStore()
            val coldCoordinator2 = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { it.run() }
            )
            assertTrue("权威状态文件未被无关元数据写入篡改", coldCoordinator2.effectiveState(coldStore2).confirmedEnabled)
            assertFalse(coldStore2.isCleanupPending())

            // 恢复写盘能力后重试停用 -> 原子落盘停用与待清理、清理旧快照、后续冷启动保持停用
            failStateWrite.set(false)
            assertTrue(coldCoordinator2.disable(coldStore2, outbox) { cancelCalls.incrementAndGet() })
            assertEquals(2, cancelCalls.get())
            assertFalse(staleRebk.exists())

            val (coldStoreFinal, _) = newSplitStore()
            val coldCoordinatorFinal = DailyBackupCoordinator(
                cleanupExecutor = { it.run() },
                transitionExecutor = { it.run() }
            )
            assertFalse(coldCoordinatorFinal.effectiveState(coldStoreFinal).confirmedEnabled)
            assertFalse(coldCoordinatorFinal.effectiveState(coldStoreFinal).workerAllowed)
            assertFalse(coldStoreFinal.isCleanupPending())
        } finally {
            root.deleteRecursively()
        }
    }
}
