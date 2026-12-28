package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回归测试（Issue #34）：
 * 1. 重选当前收支类型（支出→支出 / 收入→收入 / 转账→转账）为严格 no-op，草稿全部保留；
 * 2. 切换不同类型时独立保存与恢复草稿，不跨类型串联标签与票据附件；
 * 3. 脏草稿判定覆盖金额/备注/标签/票据以及干净零值；
 * 4. 旋转持久化编解码对换行、冒号、Emoji 等特殊字符 100% 无损。
 */
class RecordDraftPolicyTest {

    @Test
    fun reselectingSameTypeIsStrictNoOpAndPreservesAllDraftFields() {
        val expenseDraft = RecordDraftPolicy.TypeDraft(
            amountText = "18.50",
            noteText = "午餐",
            tagsText = "工作日,报销",
            receiptUris = listOf("file:///receipts/lunch_1.jpg"),
            categoryName = "餐饮",
            categoryLabel = "餐饮",
            targetLedgerId = -1L,
            panelVisible = true
        )

        val result = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_EXPENSE,
            targetType = RecordDraftPolicy.TYPE_EXPENSE,
            currentDraft = expenseDraft,
            storedDrafts = emptyMap(),
            transferDefaultLabel = "选择转入账本"
        )

        assertFalse("同类型重选必须是 no-op", result.changed)
        assertEquals(RecordDraftPolicy.TYPE_EXPENSE, result.activeType)
        assertEquals(expenseDraft, result.activeDraft)
        assertTrue(result.storedDrafts.isEmpty())
    }

    @Test
    fun reselectingSameIncomeOrTransferTypeAlsoNoOp() {
        val transferDraft = RecordDraftPolicy.TypeDraft(
            amountText = "500",
            noteText = "还信用卡",
            tagsText = "",
            receiptUris = emptyList(),
            categoryName = null,
            categoryLabel = "转入：家庭账本",
            targetLedgerId = 42L,
            panelVisible = true
        )

        val result = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_TRANSFER,
            targetType = RecordDraftPolicy.TYPE_TRANSFER,
            currentDraft = transferDraft,
            storedDrafts = emptyMap(),
            transferDefaultLabel = "选择转入账本"
        )

        assertFalse(result.changed)
        assertEquals(transferDraft, result.activeDraft)
    }

    @Test
    fun switchingAcrossTypesIsolatesTagsAndReceiptsAndRestoresOriginalDraft() {
        val expenseDraft = RecordDraftPolicy.TypeDraft(
            amountText = "68.5",
            noteText = "打车去机场",
            tagsText = "出差,可报销",
            receiptUris = listOf("file:///receipts/taxi.jpg"),
            categoryName = "交通",
            categoryLabel = "交通",
            panelVisible = true
        )

        // 1) 支出 -> 收入：收入草稿必须干净，不得带入支出的标签与票据
        val toIncome = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_EXPENSE,
            targetType = RecordDraftPolicy.TYPE_INCOME,
            currentDraft = expenseDraft,
            storedDrafts = emptyMap(),
            transferDefaultLabel = "选择转入账本"
        )
        assertTrue(toIncome.changed)
        assertEquals(RecordDraftPolicy.TYPE_INCOME, toIncome.activeType)
        assertEquals("0", toIncome.activeDraft.amountText)
        assertEquals("", toIncome.activeDraft.noteText)
        assertEquals("", toIncome.activeDraft.tagsText)
        assertTrue(toIncome.activeDraft.receiptUris.isEmpty())
        assertNull(toIncome.activeDraft.categoryName)
        assertFalse(toIncome.activeDraft.panelVisible)
        assertEquals(expenseDraft, toIncome.storedDrafts[RecordDraftPolicy.TYPE_EXPENSE])

        // 2) 在收入页填写独立草稿
        val incomeDraft = RecordDraftPolicy.TypeDraft(
            amountText = "1200",
            noteText = "稿费",
            tagsText = "副业",
            receiptUris = listOf("file:///receipts/invoice.png"),
            categoryName = "兼职",
            categoryLabel = "兼职",
            panelVisible = true
        )

        // 3) 收入 -> 转账：转账草稿干净，默认打开面板与提示文案，不串标签/票据
        val toTransfer = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_INCOME,
            targetType = RecordDraftPolicy.TYPE_TRANSFER,
            currentDraft = incomeDraft,
            storedDrafts = toIncome.storedDrafts,
            transferDefaultLabel = "选择转入账本"
        )
        assertTrue(toTransfer.changed)
        assertEquals(RecordDraftPolicy.TYPE_TRANSFER, toTransfer.activeType)
        assertEquals("0", toTransfer.activeDraft.amountText)
        assertEquals("", toTransfer.activeDraft.tagsText)
        assertTrue(toTransfer.activeDraft.receiptUris.isEmpty())
        assertEquals("选择转入账本", toTransfer.activeDraft.categoryLabel)
        assertTrue(toTransfer.activeDraft.panelVisible)

        // 4) 转账 -> 支出：原支出草稿完整恢复
        val backToExpense = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_TRANSFER,
            targetType = RecordDraftPolicy.TYPE_EXPENSE,
            currentDraft = toTransfer.activeDraft,
            storedDrafts = toTransfer.storedDrafts,
            transferDefaultLabel = "选择转入账本"
        )
        assertTrue(backToExpense.changed)
        assertEquals(RecordDraftPolicy.TYPE_EXPENSE, backToExpense.activeType)
        assertEquals(expenseDraft, backToExpense.activeDraft)

        // 5) 支出 -> 收入：原收入草稿完整恢复
        val backToIncome = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_EXPENSE,
            targetType = RecordDraftPolicy.TYPE_INCOME,
            currentDraft = backToExpense.activeDraft,
            storedDrafts = backToExpense.storedDrafts,
            transferDefaultLabel = "选择转入账本"
        )
        assertEquals(incomeDraft, backToIncome.activeDraft)
    }

    @Test
    fun dirtyDetectionHandlesAmountsNotesTagsReceiptsAndCleanStates() {
        val clean = RecordDraftPolicy.TypeDraft()
        assertFalse(RecordDraftPolicy.isDirty(clean))
        assertFalse(RecordDraftPolicy.isDirty(clean.copy(amountText = "0.")))
        assertFalse(RecordDraftPolicy.isDirty(clean.copy(amountText = "0.00")))
        assertFalse(RecordDraftPolicy.isDirty(clean.copy(amountText = "")))
        assertFalse(RecordDraftPolicy.isDirty(clean.copy(noteText = "   ", tagsText = "  ")))

        assertTrue(RecordDraftPolicy.isDirty(clean.copy(amountText = "18.50")))
        assertTrue(RecordDraftPolicy.isDirty(clean.copy(amountText = "0.01")))
        assertTrue(RecordDraftPolicy.isDirty(clean.copy(noteText = "午餐")))
        assertTrue(RecordDraftPolicy.isDirty(clean.copy(tagsText = "报销")))
        assertTrue(RecordDraftPolicy.isDirty(clean.copy(receiptUris = listOf("content://img/1"))))

        // 当前页干净，但另一收支类型页有未保存草稿时，退出也应识别为脏状态
        val storedWithDirtyExpense = mapOf(
            RecordDraftPolicy.TYPE_EXPENSE to clean.copy(amountText = "25")
        )
        assertTrue(
            RecordDraftPolicy.hasAnyDirtyDraft(
                currentType = RecordDraftPolicy.TYPE_INCOME,
                currentDraft = clean,
                storedDrafts = storedWithDirtyExpense
            )
        )
        assertFalse(
            RecordDraftPolicy.hasAnyDirtyDraft(
                currentType = RecordDraftPolicy.TYPE_INCOME,
                currentDraft = clean,
                storedDrafts = mapOf(RecordDraftPolicy.TYPE_EXPENSE to clean)
            )
        )
    }

    @Test
    fun encodeAndDecodeDraftStoreRoundTripsLosslesslyForRotation() {
        val original = mapOf(
            RecordDraftPolicy.TYPE_EXPENSE to RecordDraftPolicy.TypeDraft(
                amountText = "18.50",
                noteText = "午餐:拉面\n加蛋 🍜",
                tagsText = "报销:差旅,食堂",
                receiptUris = listOf("file:///a:b/1.jpg", "file:///c/2.png"),
                categoryName = "餐饮",
                categoryLabel = "餐饮",
                targetLedgerId = -1L,
                panelVisible = true
            ),
            RecordDraftPolicy.TYPE_TRANSFER to RecordDraftPolicy.TypeDraft(
                amountText = "300",
                noteText = "",
                tagsText = "",
                receiptUris = emptyList(),
                categoryName = null,
                categoryLabel = "转入：储蓄卡",
                targetLedgerId = 7L,
                panelVisible = true
            )
        )

        val encoded = RecordDraftPolicy.encodeDraftStore(original)
        val decoded = RecordDraftPolicy.decodeDraftStore(encoded)
        assertEquals(original, decoded)
        assertTrue(RecordDraftPolicy.decodeDraftStore("").isEmpty())
        assertTrue(RecordDraftPolicy.decodeDraftStore(null).isEmpty())
        assertTrue(RecordDraftPolicy.decodeDraftStore("corrupted:data").isEmpty())
    }
}
