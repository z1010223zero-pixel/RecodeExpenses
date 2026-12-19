package com.example.recordexpenses

import com.example.recordexpenses.model.Expense
import java.util.Date
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ExpenseSnapshotTest {
    @Test fun exactAmountAndTransferMetadataSurviveRoundTrip() {
        val original = Expense().apply {
            id = 9
            ledgerId = 2
            toLedgerId = 3L
            amountCents = 9007199254740993L
            date = Date(12345)
            type = ExpenseRepository.TYPE_TRANSFER
            source = "csv"
            status = "confirmed"
            tags = "holiday"
            createdAt = "2026-01-02"
            updatedAt = "2026-01-03"
        }
        val files = listOf("file:///images/a.jpg", "file:///images/b.jpg")
        val data = JSONObject(ExpenseSnapshot.encode(original, files))
        val restored = ExpenseSnapshot.decode(data)
        assertEquals(original.id, restored.id)
        assertEquals(original.amountCents, restored.amountCents)
        assertEquals(original.ledgerId, restored.ledgerId)
        assertEquals(original.toLedgerId, restored.toLedgerId)
        assertEquals(original.type, restored.type)
        assertEquals(original.date, restored.date)
        assertEquals(original.tags, restored.tags)
        assertEquals(original.source, restored.source)
        assertEquals(original.createdAt, restored.createdAt)
        assertEquals(original.updatedAt, restored.updatedAt)
        assertEquals(files, ExpenseSnapshot.receipts(data))
    }

    @Test fun restoresLegacyYuanSnapshotsWithoutInventingReferences() {
        val data = JSONObject("""{"id":42,"amount":1.005,"date":0}""")
        val row = ExpenseSnapshot.decode(data)
        assertEquals(101L, row.amountCents)
        assertEquals(42L, row.id)
        assertEquals(Date(0), row.date)
        assertNull(row.toLedgerId)
        assertTrue(ExpenseSnapshot.receipts(data).isEmpty())
    }

    @Test fun invalidCentsCannotSilentlyFallBackToZero() {
        assertThrows(org.json.JSONException::class.java) {
            ExpenseSnapshot.decode(JSONObject("""{"amountCents":"oops","amount":0}"""))
        }
    }
}
