package com.example.recordexpenses.domain

import org.junit.Assert.*
import org.junit.Test

class AccountChoicesTest {
    @Test fun preservesDraftPositionsAndDropsDuplicates() {
        val original = AccountChoices.defaults + listOf("", "通勤卡")
        val updated = AccountChoices.append(original, listOf(" 微信", "通勤卡", " ", "工资卡", "工资卡"))
        assertEquals(original + "工资卡", updated)
        assertEquals("通勤卡", updated[5])
    }

    @Test fun rejectsEmptyReservedAndControlNames() {
        listOf("  ", " 未指定 ", "卡\n号", "A".repeat(31)).forEach {
            assertFalse(AccountChoices.validNewName(it))
        }
        assertTrue(AccountChoices.validNewName(" 交通卡 "))
    }
}
