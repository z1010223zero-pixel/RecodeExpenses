package com.example.recordexpenses.domain

import com.example.recordexpenses.model.Expense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class RecordTransactionUseCaseTest {

    private class FakeTransactionStore : TransactionStore {
        val inserted = mutableListOf<Expense>()
        private var nextId = 100L

        override fun insert(expense: Expense) {
            if (expense.id == 0L) {
                expense.id = nextId++
            }
            inserted.add(expense)
        }
    }

    private val store = FakeTransactionStore()
    private val useCase = RecordTransactionUseCase(store)

    @Test
    fun validManualDraftSavesWithLedgerAndSource() {
        val draft = TransactionDraft.manual(0, 12.5, " 午餐 ", Date(1_000L), " 公司食堂 ")

        val result = useCase.execute(draft, ledgerId = 7L)

        assertTrue(result is SaveResult.Success)
        assertEquals(1, store.inserted.size)
        val saved = (result as SaveResult.Success).expense
        assertEquals(100L, saved.id)
        assertEquals(7L, saved.ledgerId)
        assertEquals("午餐", saved.category)
        assertEquals(12.5, saved.amount, 0.0)
        assertEquals(0, saved.type)
        assertEquals("公司食堂", saved.note)
        assertEquals("manual", saved.source)
        assertEquals("confirmed", saved.status)
        assertFalse(saved.createdAt.isNullOrBlank())
    }

    @Test
    fun aiDraftPreservesWireSource() {
        val draft = TransactionDraft(
            source = DraftSource.AI_TEXT,
            type = TransactionType.INCOME,
            amount = 200.0,
            category = "工资",
            occurredAt = Date(2_000L),
            rawInput = "今天发工资 200"
        )

        useCase.execute(draft, ledgerId = 1L)

        assertEquals("ai_text", store.inserted.single().source)
        assertEquals(1, store.inserted.single().type)
    }

    @Test
    fun zeroAmountIsRejectedWithoutWriting() {
        val draft = TransactionDraft.manual(0, 0.0, "午餐", Date(1_000L), "")

        val result = useCase.execute(draft, ledgerId = 1L)

        assertTrue(result is SaveResult.Invalid)
        assertEquals("请补充：金额", (result as SaveResult.Invalid).message)
        assertTrue(store.inserted.isEmpty())
    }

    @Test
    fun blankCategoryIsRejected() {
        val draft = TransactionDraft.manual(0, 8.0, "   ", Date(1_000L), "")

        val result = useCase.execute(draft, ledgerId = 1L)

        assertTrue(result is SaveResult.Invalid)
        assertTrue((result as SaveResult.Invalid).message.contains("分类"))
        assertTrue(store.inserted.isEmpty())
    }

    @Test
    fun missingDateIsRejected() {
        val draft = TransactionDraft(
            source = DraftSource.VOICE,
            type = TransactionType.EXPENSE,
            amount = 8.0,
            category = "交通"
        )

        val result = useCase.execute(draft, ledgerId = 1L)

        assertTrue(result is SaveResult.Invalid)
        assertTrue((result as SaveResult.Invalid).message.contains("时间"))
        assertTrue(store.inserted.isEmpty())
    }
}
