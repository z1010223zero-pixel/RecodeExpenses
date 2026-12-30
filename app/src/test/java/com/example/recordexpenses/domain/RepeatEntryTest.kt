package com.example.recordexpenses.domain

import com.example.recordexpenses.model.Expense
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeatEntryTest {
    private val original = Expense(7, "交通", 12.30, 0, Date(0), "乘车", "通勤卡",
        "import", "confirmed", null, null).apply {
        id = 33
        tags = "#出差"
    }

    @Test fun copiesEditableValuesWithoutRetainingIdentityOrDate() {
        val copy = requireNotNull(RepeatEntry.from(original, 7))
        assertEquals(RepeatEntry(7, 0, "12.3", "交通", "通勤卡", "乘车", "#出差"), copy)
        assertEquals(33L, original.id)
        assertEquals(Date(0), original.date)
        assertEquals(1230L, original.amountCents)
    }

    @Test fun respectsCentsAndBlankAccountsOnIncome() {
        original.type = 1
        original.amountCents = 1
        original.accountName = null
        val copy = requireNotNull(RepeatEntry.from(original, 7))
        assertEquals("0.01", copy.amount)
        assertEquals(1, copy.type)
        assertEquals("", copy.account)
        original.amountCents = 10000
        assertEquals("100", RepeatEntry.from(original, 7)?.amount)
    }

    @Test fun rejectsAggregateCrossLedgerTransferAndInvalidAmounts() {
        assertNull(RepeatEntry.from(original, -1))
        assertNull(RepeatEntry.from(original, 8))
        original.type = 2
        assertNull(RepeatEntry.from(original, 7))
        original.type = 0
        original.amountCents = 0
        assertNull(RepeatEntry.from(original, 7))
    }
}
