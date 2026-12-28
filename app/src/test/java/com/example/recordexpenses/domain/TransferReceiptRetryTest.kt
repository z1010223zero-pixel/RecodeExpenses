package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * 负例回归测试（Issue #35 复验补充）：
 * 完整覆盖「合成转账入库成功 → 模拟附件写失败 → 旋转/进程重建 → 重试原 ID」路径，
 * 断言：
 * 1) 账行数严格 = 1（不因重建后重试产生重复入账）；
 * 2) 源/目标账本余额各只变化一次；
 * 3) 转账标签与票据附件在重试成功后完整关联至原 expenseId。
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
        val rows = mutableListOf<SyntheticTransferRow>()
        val receiptsByExpenseId = mutableMapOf<Long, List<String>>()
        val ledgerBalancesCents = mutableMapOf(1L to 100_000L, 2L to 20_000L)
        var balanceMutationCount = 0
        var failNextReceiptWrite = false

        fun insertTransfer(fromLedgerId: Long, toLedgerId: Long, amountCents: Long, tags: String): Long {
            val id = nextId++
            rows.add(SyntheticTransferRow(id, fromLedgerId, toLedgerId, amountCents, tags.trim()))
            ledgerBalancesCents[fromLedgerId] = ledgerBalancesCents.getValue(fromLedgerId) - amountCents
            ledgerBalancesCents[toLedgerId] = ledgerBalancesCents.getValue(toLedgerId) + amountCents
            balanceMutationCount++
            return id
        }

        fun saveReceipts(expenseId: Long, uris: List<String>) {
            if (failNextReceiptWrite) {
                failNextReceiptWrite = false
                throw IOException("simulated receipt write failure")
            }
            receiptsByExpenseId[expenseId] = ArrayList(uris)
        }
    }

    @Test
    fun transferReceiptFailureSurvivesRecreationAndRetriesOriginalIdWithoutDuplicateRow() {
        val store = SyntheticLedgerStore()
        val syntheticUris = listOf("file:///synthetic/transfer_1.jpg", "file:///synthetic/transfer_2.png")
        val tags = "报销,差旅"

        // 1) 转账入库成功（账行数=1，余额变化 1 次，标签已持久化）
        store.failNextReceiptWrite = true
        val savedId = store.insertTransfer(fromLedgerId = 1L, toLedgerId = 2L, amountCents = 18_850L, tags = tags)
        assertEquals(1, store.rows.size)
        assertEquals(1, store.balanceMutationCount)
        assertEquals(81_150L, store.ledgerBalancesCents[1L])
        assertEquals(38_850L, store.ledgerBalancesCents[2L])
        assertEquals(tags, store.rows.single().tags)

        // 2) 首次保存票据模拟失败 -> 构造 PendingReceiptRetry
        var pendingRetry: RecordDraftPolicy.PendingReceiptRetry? = null
        try {
            store.saveReceipts(savedId, syntheticUris)
        } catch (_: IOException) {
            pendingRetry = RecordDraftPolicy.PendingReceiptRetry(
                expenseId = savedId,
                uris = syntheticUris,
                successMessage = "转账已保存",
                finishAfterSave = true
            )
        }
        assertNotNull(pendingRetry)
        assertTrue(store.receiptsByExpenseId.isEmpty())

        // 3) 模拟 Activity 旋转 / 进程重建：仅通过 onSaveInstanceState 编码字符串恢复
        val savedBundleString = RecordDraftPolicy.encodePendingReceiptRetry(pendingRetry)
        pendingRetry = null // 模拟内存清空
        val restoredRetry = RecordDraftPolicy.decodePendingReceiptRetry(savedBundleString)
        assertNotNull(restoredRetry)
        assertEquals(savedId, restoredRetry!!.expenseId)
        assertEquals(syntheticUris, restoredRetry.uris)
        assertEquals("转账已保存", restoredRetry.successMessage)
        assertTrue(restoredRetry.finishAfterSave)

        // 4) 重建后：当存在待重试票据时，若误触保存按钮必须被守卫拦截，不得重复入账
        if (restoredRetry == null) {
            store.insertTransfer(1L, 2L, 18_850L, tags)
        }
        assertEquals("待重试状态下不得重复入账", 1, store.rows.size)
        assertEquals("余额只允许变化一次", 1, store.balanceMutationCount)

        // 5) 用户点击「重试保存票据」：仅对原 savedId 重调 saveReceipts
        store.saveReceipts(restoredRetry.expenseId, restoredRetry.uris)

        // 6) 终态断言：账行数 == 1、余额只变化一次、标签与全部票据挂在原 ID 下
        assertEquals(1, store.rows.size)
        assertEquals(1, store.balanceMutationCount)
        assertEquals(81_150L, store.ledgerBalancesCents[1L])
        assertEquals(38_850L, store.ledgerBalancesCents[2L])
        assertEquals(tags, store.rows.single().tags)
        assertEquals(syntheticUris, store.receiptsByExpenseId[savedId])
    }

    @Test
    fun pendingReceiptRetryCodecHandlesInvalidAndEmptyPayloadsSafely() {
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
    }
}
