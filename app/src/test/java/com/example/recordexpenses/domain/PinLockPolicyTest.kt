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
    fun hashIsSaltedAndDistinct() {
        val first = PinLockPolicy.hash("1234")
        val second = PinLockPolicy.hash("1234")
        // 随机盐：同一 PIN 两次哈希结果不同，但都可通过校验
        assertNotEquals(first, second)
        assertTrue(PinLockPolicy.verify("1234", first))
        assertTrue(PinLockPolicy.verify("1234", second))
        assertFalse(PinLockPolicy.verify("1235", first))
        assertTrue(PinLockPolicy.hasSaltedFormat(first))
    }

    @Test
    fun verifyMatchesHash() {
        val hash = PinLockPolicy.hash("888888")
        assertTrue(PinLockPolicy.verify("888888", hash))
        assertFalse(PinLockPolicy.verify("888889", hash))
        assertFalse(PinLockPolicy.verify("88", hash))
        assertFalse(PinLockPolicy.verify("888888", ""))
        assertFalse(PinLockPolicy.verify("888888", "v2:zz:not-hex"))
    }

    @Test
    fun verifyLegacyUnsaltedSha256() {
        // 历史版本的存储格式：无盐 SHA-256 十六进制摘要
        val legacy = java.security.MessageDigest.getInstance("SHA-256")
            .digest("246810".toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format("%02x", it) }
        assertFalse(PinLockPolicy.hasSaltedFormat(legacy))
        assertTrue(PinLockPolicy.verify("246810", legacy))
        assertFalse(PinLockPolicy.verify("246811", legacy))
    }

    @Test
    fun lockoutBacksOffExponentially() {
        assertEquals(0L, PinLockPolicy.lockoutMillisFor(0))
        assertEquals(0L, PinLockPolicy.lockoutMillisFor(2))
        assertEquals(30_000L, PinLockPolicy.lockoutMillisFor(3))
        assertEquals(60_000L, PinLockPolicy.lockoutMillisFor(4))
        assertEquals(120_000L, PinLockPolicy.lockoutMillisFor(5))
        assertEquals(15 * 60 * 1000L, PinLockPolicy.lockoutMillisFor(8))
        assertEquals(15 * 60 * 1000L, PinLockPolicy.lockoutMillisFor(50))
    }
}
