package com.example.recordexpenses

import com.example.recordexpenses.sync.DailyBackup
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class DailyBackupTest {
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
}
