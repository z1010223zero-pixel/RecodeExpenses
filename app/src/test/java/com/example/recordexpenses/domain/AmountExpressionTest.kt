package com.example.recordexpenses.domain

import com.example.recordexpenses.ui.record.enterAmountKey
import com.example.recordexpenses.ui.record.deleteAmountCharacter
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
}
