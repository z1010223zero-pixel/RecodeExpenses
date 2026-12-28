package com.example.recordexpenses

import com.example.recordexpenses.sync.BackupRunOutcome
import com.example.recordexpenses.sync.DailyBackup
import com.example.recordexpenses.sync.DailyBackupCoordinator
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
}
