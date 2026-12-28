package com.example.recordexpenses.domain

import com.example.recordexpenses.TransactionRepository
import com.example.recordexpenses.TransactionRunner
import com.example.recordexpenses.dao.ExpenseDao
import com.example.recordexpenses.dao.ExpenseImageDao
import com.example.recordexpenses.model.ExpenseImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 负例与异步重建窗口回归测试（Issue #35）：
 * 使用可控阻塞（CountDownLatch）覆盖：
 * 1) 「保存」(finishAfterSave=true) 与 「再记一笔」(finishAfterSave=false) 两种按钮；
 * 2) 首次票据写入进行中发生旋转/进程重建，重建后误触两种保存按钮；
 * 3) 票据重试进行中发生旋转/进程重建，重建后误触两种保存按钮；
 * 4) 后台旧写入与重建后重试叠加时的幂等性（TransactionRepository.saveExpenseImages 去重覆写）；
 * 统一断言：账行数严格 == 1、余额只变更 1 次、所有小票无重复且挂在原 expenseId 下。
 */
class TransferReceiptRetryTest {

    private data class SyntheticTransferRow(
        val id: Long,
        val fromLedgerId: Long,
        val toLedgerId: Long,
        val amountCents: Long,
        val tags: String
    )

    private class SyntheticLedgerStore {
        private var nextId = 101L
        val rows = CopyOnWriteArrayList<SyntheticTransferRow>()
        val imageRows = CopyOnWriteArrayList<ExpenseImage>()
        val ledgerBalancesCents = mutableMapOf(1L to 100_000L, 2L to 20_000L)
        var balanceMutationCount = 0

        private val fakeExpenseDao: ExpenseDao = Proxy.newProxyInstance(
            ExpenseDao::class.java.classLoader,
            arrayOf(ExpenseDao::class.java)
        ) { _, _, _ -> throw UnsupportedOperationException() } as ExpenseDao

        private val fakeImageDao: ExpenseImageDao = Proxy.newProxyInstance(
            ExpenseImageDao::class.java.classLoader,
            arrayOf(ExpenseImageDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "deleteByExpenseId" -> {
                    val id = args[0] as Long
                    imageRows.removeAll { it.expenseId == id }
                    Unit
                }
                "insertExpenseImages" -> {
                    @Suppress("UNCHECKED_CAST")
                    imageRows.addAll(args[0] as List<ExpenseImage>)
                    Unit
                }
                "getByExpenseId" -> {
                    val id = args[0] as Long
                    imageRows.filter { it.expenseId == id }
                }
                else -> throw UnsupportedOperationException(method.name)
            }
        } as ExpenseImageDao

        private val txRepo = TransactionRepository(
            TransactionRunner { action -> synchronized(this@SyntheticLedgerStore) { action.run() } },
            fakeExpenseDao,
            fakeImageDao
        )

        @Synchronized
        fun insertTransfer(fromLedgerId: Long, toLedgerId: Long, amountCents: Long, tags: String): Long {
            val id = nextId++
            rows.add(SyntheticTransferRow(id, fromLedgerId, toLedgerId, amountCents, tags.trim()))
            ledgerBalancesCents[fromLedgerId] = ledgerBalancesCents.getValue(fromLedgerId) - amountCents
            ledgerBalancesCents[toLedgerId] = ledgerBalancesCents.getValue(toLedgerId) + amountCents
            balanceMutationCount++
            return id
        }

        fun saveReceiptsIdempotent(expenseId: Long, uris: List<String>) {
            txRepo.saveExpenseImages(expenseId, uris)
        }
    }

    @Test
    fun recreationDuringFirstReceiptWriteBlocksBothSaveButtonsAndRetriesIdempotently() {
        for (finishAfterSave in listOf(true, false)) {
            val store = SyntheticLedgerStore()
            val uris = listOf("file:///synthetic/first_1.jpg", "file:///synthetic/first_2.png")
            val tags = "报销,差旅"
            val io = Executors.newSingleThreadExecutor()
            try {
                // 1) 主账单入库后立即进入 ReceiptSaveSession.beginFirstWrite（写入前即锁定原 ID）
                var session = RecordDraftPolicy.ReceiptSaveSession()
                assertTrue(session.canSubmitNewExpense())
                val savedId = store.insertTransfer(1L, 2L, 18_850L, tags)
                session = session.beginFirstWrite(savedId, uris, "转账已保存", finishAfterSave)
                assertFalse(session.canSubmitNewExpense())
                assertTrue(session.inFlight)
                assertFalse("首次写入进行中不应弹出失败框", session.showRetryDialog)

                // 2) 使用可控延迟暂停首次异步票据写入
                val enteredWrite = CountDownLatch(1)
                val releaseWrite = CountDownLatch(1)
                val firstWriteFuture = io.submit {
                    enteredWrite.countDown()
                    assertTrue(releaseWrite.await(5, TimeUnit.SECONDS))
                    // 即使旧写入最终完成，也不应破坏重建后重试的幂等性
                    store.saveReceiptsIdempotent(savedId, uris)
                }
                assertTrue(enteredWrite.await(5, TimeUnit.SECONDS))

                // 3) 首次写入尚未结束时发生旋转/进程重建
                val bundleState = session.saveToBundleString()
                assertTrue("进行中窗口必须持久化原 expenseId", bundleState.isNotEmpty())
                var recreated = RecordDraftPolicy.ReceiptSaveSession.restoreFromBundleString(bundleState)
                assertFalse("重建后必须继续拦截重复保存", recreated.canSubmitNewExpense())
                assertTrue("重建后应展示重试入口", recreated.showRetryDialog)
                assertEquals(savedId, recreated.pending!!.expenseId)
                assertEquals(finishAfterSave, recreated.pending!!.finishAfterSave)

                // 4) 重建后分别尝试「保存」和「再记一笔」均被守卫拦截，绝不新增第二行
                for (ignoredButton in listOf(true, false)) {
                    if (recreated.canSubmitNewExpense()) {
                        store.insertTransfer(1L, 2L, 18_850L, tags)
                    }
                }
                assertEquals(1, store.rows.size)
                assertEquals(1, store.balanceMutationCount)

                // 5) 放行旧写入并执行重建后的重试 -> TransactionRepository 保证票据不重复
                releaseWrite.countDown()
                firstWriteFuture.get(5, TimeUnit.SECONDS)

                recreated = recreated.beginRetry()
                assertFalse(recreated.canSubmitNewExpense())
                store.saveReceiptsIdempotent(recreated.pending!!.expenseId, recreated.pending!!.uris)
                recreated = recreated.onWriteSucceeded()
                assertTrue(recreated.canSubmitNewExpense())

                assertEquals(1, store.rows.size)
                assertEquals(1, store.balanceMutationCount)
                assertEquals(81_150L, store.ledgerBalancesCents[1L])
                assertEquals(38_850L, store.ledgerBalancesCents[2L])
                assertEquals(tags, store.rows.single().tags)
                assertEquals(uris, store.imageRows.filter { it.expenseId == savedId }.map { it.uri })
            } finally {
                io.shutdownNow()
            }
        }
    }

    @Test
    fun recreationDuringInFlightRetryRetainsOriginalIdAndPreventsDuplicateInsert() {
        for (finishAfterSave in listOf(true, false)) {
            val store = SyntheticLedgerStore()
            val uris = listOf("file:///synthetic/retry_1.jpg", "file:///synthetic/retry_2.png")
            val tags = "交通,出差"
            val io = Executors.newSingleThreadExecutor()
            try {
                // 1) 转账入库成功 + 首次票据写入失败 -> 进入失败弹窗态
                val savedId = store.insertTransfer(1L, 2L, 9_900L, tags)
                var session = RecordDraftPolicy.ReceiptSaveSession()
                    .beginFirstWrite(savedId, uris, "转账已保存", finishAfterSave)
                    .onWriteFailed()
                assertTrue(session.showRetryDialog)
                assertFalse(session.canSubmitNewExpense())

                // 2) 点击重试：beginRetry() 不再清空 pending，而是保持原 ID 且 inFlight=true
                session = session.beginRetry()
                assertTrue(session.inFlight)
                assertFalse(session.showRetryDialog)
                assertFalse(session.canSubmitNewExpense())
                assertEquals(savedId, session.pending!!.expenseId)

                val enteredRetry = CountDownLatch(1)
                val releaseRetry = CountDownLatch(1)
                val retryFuture = io.submit {
                    enteredRetry.countDown()
                    assertTrue(releaseRetry.await(5, TimeUnit.SECONDS))
                    throw IOException("simulated mid-retry IO failure")
                }
                assertTrue(enteredRetry.await(5, TimeUnit.SECONDS))

                // 3) 重试进行中发生旋转/进程重建 -> 序列化必须保留原 expenseId
                val bundleState = session.saveToBundleString()
                assertTrue("重试进行中窗口必须持久化原 expenseId", bundleState.isNotEmpty())
                var recreated = RecordDraftPolicy.ReceiptSaveSession.restoreFromBundleString(bundleState)
                assertFalse(recreated.canSubmitNewExpense())
                assertTrue(recreated.showRetryDialog)
                assertEquals(savedId, recreated.pending!!.expenseId)
                assertEquals(finishAfterSave, recreated.pending!!.finishAfterSave)

                // 放行旧重试（失败）
                releaseRetry.countDown()
                try {
                    retryFuture.get(5, TimeUnit.SECONDS)
                } catch (_: Exception) {
                    // expected simulated IOException
                }

                // 4) 重建后误触两种保存按钮均拦截
                for (ignoredButton in listOf(true, false)) {
                    if (recreated.canSubmitNewExpense()) {
                        store.insertTransfer(1L, 2L, 9_900L, tags)
                    }
                }
                assertEquals(1, store.rows.size)
                assertEquals(1, store.balanceMutationCount)

                // 5) 再次按原 ID 重试成功
                recreated = recreated.beginRetry()
                store.saveReceiptsIdempotent(recreated.pending!!.expenseId, recreated.pending!!.uris)
                recreated = recreated.onWriteSucceeded()
                assertTrue(recreated.canSubmitNewExpense())

                assertEquals(1, store.rows.size)
                assertEquals(1, store.balanceMutationCount)
                assertEquals(90_100L, store.ledgerBalancesCents[1L])
                assertEquals(29_900L, store.ledgerBalancesCents[2L])
                assertEquals(tags, store.rows.single().tags)
                assertEquals(uris, store.imageRows.filter { it.expenseId == savedId }.map { it.uri })
            } finally {
                io.shutdownNow()
            }
        }
    }

    @Test
    fun explicitSkipReleasesGuardAndCodecHandlesInvalidPayloadsSafely() {
        val skipped = RecordDraftPolicy.ReceiptSaveSession()
            .beginFirstWrite(201L, listOf("file:///a.jpg"), "已保存", false)
            .onWriteFailed()
            .onSkip()
        assertTrue(skipped.canSubmitNewExpense())
        assertFalse(skipped.showRetryDialog)
        assertEquals("", skipped.saveToBundleString())

        assertEquals("", RecordDraftPolicy.encodePendingReceiptRetry(null))
        assertEquals(
            "",
            RecordDraftPolicy.encodePendingReceiptRetry(
                RecordDraftPolicy.PendingReceiptRetry(0L, listOf("a"), "ok", true)
            )
        )
        assertNull(RecordDraftPolicy.decodePendingReceiptRetry(null))
        assertNull(RecordDraftPolicy.decodePendingReceiptRetry(""))
        assertNull(RecordDraftPolicy.decodePendingReceiptRetry("corrupted"))
        assertNotNull(
            RecordDraftPolicy.ReceiptSaveSession.restoreFromBundleString("corrupted").also {
                assertTrue(it.canSubmitNewExpense())
            }
        )
    }
}
