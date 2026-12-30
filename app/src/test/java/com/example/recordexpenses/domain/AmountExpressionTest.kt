package com.example.recordexpenses.domain

import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.ui.details.LedgerMonth
import com.example.recordexpenses.ui.details.SpendingReport
import com.example.recordexpenses.ui.record.enterAmountKey
import com.example.recordexpenses.ui.record.deleteAmountCharacter
import java.util.GregorianCalendar
import org.junit.Assert.*
import org.junit.Test

class AmountExpressionTest {
    @Test fun largePrefillStaysEditable() {
        val input = AmountExpression.prefill(12345678.09)
        assertEquals("12345678.09", input)
        assertEquals("12345679.09", AmountExpression.result(input + "+1")?.toPlainString())
    }

    @Test fun calculatesExactCents() {
        assertEquals("0.01", AmountExpression.result("0.1+0.2-0.29")?.toPlainString())
        assertEquals("-2", AmountExpression.result("3-5")?.toPlainString())
    }

    @Test fun rejectsIncompleteOrOversizedAmounts() {
        for (input in listOf("", "1+", "3--1", "1.123", "999999999999.99+0.01", "1e3", "+1")) {
            assertNull(input, AmountExpression.result(input))
        }
    }

    @Test fun editsOnlyCurrentOperand() {
        val input = listOf("1", "00", "+", "-", ".", "2", "6", "8").fold("0", ::enterAmountKey)
        assertEquals("100-0.26", input)
        assertEquals("100-0.2", deleteAmountCharacter(input))
        assertEquals("100", deleteAmountCharacter("100-"))
    }

    @Test fun preservesUnfinishedCalculationInDraft() {
        val draft = RecordDraftPolicy.TypeDraft(amountText = "25.6-")
        assertTrue(RecordDraftPolicy.isDirty(draft))
        val encoded = RecordDraftPolicy.encodeDraftStore(mapOf(0 to draft))
        assertEquals(draft, RecordDraftPolicy.decodeDraftStore(encoded)[0])
    }

    @Test fun expressionSurvivesTypeSwitchAndMatchesMonthlyReport() {
        val expr = listOf("2", "5", ".", "8", "-", "3", "+", "0", ".", "2", "5")
            .fold("0", ::enterAmountKey)
        assertEquals("25.8-3+0.25", expr)
        val result = requireNotNull(AmountExpression.result(expr))
        assertEquals("23.05", result.toPlainString())

        val expenseDraft = RecordDraftPolicy.TypeDraft(
            amountText = expr,
            categoryName = "餐饮",
            categoryLabel = "餐饮",
            panelVisible = true
        )
        val toIncome = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_EXPENSE,
            targetType = RecordDraftPolicy.TYPE_INCOME,
            currentDraft = expenseDraft,
            storedDrafts = emptyMap(),
            preserveCurrentDraft = true,
            restoreTargetDraft = true
        )
        assertEquals(RecordDraftPolicy.TYPE_INCOME, toIncome.activeType)
        assertEquals("0", toIncome.activeDraft.amountText)

        // Simulate process/configuration round-trip of stored drafts
        val persisted = RecordDraftPolicy.decodeDraftStore(
            RecordDraftPolicy.encodeDraftStore(toIncome.storedDrafts)
        )
        val backToExpense = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_INCOME,
            targetType = RecordDraftPolicy.TYPE_EXPENSE,
            currentDraft = toIncome.activeDraft,
            storedDrafts = persisted,
            preserveCurrentDraft = true,
            restoreTargetDraft = true
        )
        assertEquals(expr, backToExpense.activeDraft.amountText)
        assertEquals("23.05", AmountExpression.result(backToExpense.activeDraft.amountText)?.toPlainString())

        val single = Expense("餐饮", result.toDouble(), 0, GregorianCalendar(2026, 11, 15).time, "测试")
        val report = SpendingReport(LedgerMonth(2026, 11, listOf(single)))
        assertEquals(2305L, report.total)
        assertEquals(1, report.count)
    }
}
