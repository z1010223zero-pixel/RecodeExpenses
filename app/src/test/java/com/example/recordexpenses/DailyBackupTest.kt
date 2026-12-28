package com.example.recordexpenses

import com.example.recordexpenses.sync.BackupRunOutcome
import com.example.recordexpenses.sync.DailyBackup
import com.example.recordexpenses.sync.DailyBackupCoordinator
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DailyBackupTest {
    private class FakeBackupStore(initialEnabled: Boolean = true) : DailyBackupCoordinator.Store {
        @Volatile private var enabled: Boolean = initialEnabled
        private val strings = mutableMapOf<String, String>()
        private val ints = mutableMapOf<String, Int>()
        val statusHistory = CopyOnWriteArrayList<String>()

        @Synchronized override fun isEnabled(): Boolean = enabled
        @Synchronized override fun setEnabled(enabled: Boolean) { this.enabled = enabled }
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
}
