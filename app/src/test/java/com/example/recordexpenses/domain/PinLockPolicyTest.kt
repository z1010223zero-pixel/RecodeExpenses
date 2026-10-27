package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinLockPolicyTest {

    @Test
    fun validatesPinFormat() {
        assertTrue(PinLockPolicy.isValidPin("1234"))
        assertTrue(PinLockPolicy.isValidPin("123456"))
        assertFalse(PinLockPolicy.isValidPin("123"))
        assertFalse(PinLockPolicy.isValidPin("1234567"))
        assertFalse(PinLockPolicy.isValidPin("12a4"))
        assertFalse(PinLockPolicy.isValidPin(null))
        assertFalse(PinLockPolicy.isValidPin(""))
    }

    @Test
    fun hashIsStableAndDistinct() {
        assertEquals(PinLockPolicy.hash("1234"), PinLockPolicy.hash("1234"))
        assertNotEquals(PinLockPolicy.hash("1234"), PinLockPolicy.hash("1235"))
        assertEquals(64, PinLockPolicy.hash("0000").length)
    }

    @Test
    fun verifyMatchesHash() {
        val hash = PinLockPolicy.hash("888888")
        assertTrue(PinLockPolicy.verify("888888", hash))
        assertFalse(PinLockPolicy.verify("888889", hash))
        assertFalse(PinLockPolicy.verify("88", hash))
    }
}
