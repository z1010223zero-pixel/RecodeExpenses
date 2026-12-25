package com.example.recordexpenses.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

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

    @Test
    fun hashAndVerifyMatchCompatDerivationByteForByte() {
        val stored = PinLockPolicy.hash("135790")
        val parts = stored.split(":")
        assertEquals(3, parts.size)
        assertEquals("v2", parts[0])
        assertEquals(32, parts[1].length)
        assertEquals(64, parts[2].length)

        val salt = hexToBytes(parts[1])
        val expectedKey = hexToBytes(parts[2])
        val compatKey = Pbkdf2Sha256.deriveCompat("135790", salt, 60_000, 256)
        assertArrayEquals(expectedKey, compatKey)

        // Android 7 compat-derived v2 hash verifies cleanly via standard verify()
        val compatSalt = ByteArray(16) { (it + 10).toByte() }
        val compatHash = Pbkdf2Sha256.deriveCompat("2468", compatSalt, 60_000, 256)
        val compatStored = "v2:${toHex(compatSalt)}:${toHex(compatHash)}"
        assertTrue(PinLockPolicy.verify("2468", compatStored))
        assertFalse(PinLockPolicy.verify("2469", compatStored))
    }

    @Test
    fun evaluateAttemptEnforcesLockoutAndUpgradesLegacyHashOnlyOnSuccess() {
        val legacy = MessageDigest.getInstance("SHA-256")
            .digest("246810".toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format("%02x", it) }

        val firstFail = PinLockPolicy.evaluateAttempt("000000", legacy, 0, 0L, 1_000L)
        assertFalse(firstFail.outcome.success)
        assertFalse(firstFail.blockedByLockout)
        assertEquals(1, firstFail.outcome.failCount)
        assertEquals(0L, firstFail.outcome.lockoutUntilMs)
        assertNull(firstFail.upgradedPinHash)

        val thirdFail = PinLockPolicy.evaluateAttempt("000000", legacy, 2, 0L, 2_000L)
        assertFalse(thirdFail.outcome.success)
        assertFalse(thirdFail.blockedByLockout)
        assertEquals(3, thirdFail.outcome.failCount)
        assertEquals(32_000L, thirdFail.outcome.lockoutUntilMs)
        assertNull(thirdFail.upgradedPinHash)

        // Even the right PIN is blocked without double-counting while locked out
        val duringLockout = PinLockPolicy.evaluateAttempt("246810", legacy, 3, 32_000L, 31_999L)
        assertFalse(duringLockout.outcome.success)
        assertTrue(duringLockout.blockedByLockout)
        assertEquals(3, duringLockout.outcome.failCount)
        assertEquals(32_000L, duringLockout.outcome.lockoutUntilMs)
        assertNull(duringLockout.upgradedPinHash)

        // After lockout expires, another failure steps up to 60s
        val fourthFail = PinLockPolicy.evaluateAttempt("000000", legacy, 3, 32_000L, 32_000L)
        assertFalse(fourthFail.outcome.success)
        assertFalse(fourthFail.blockedByLockout)
        assertEquals(4, fourthFail.outcome.failCount)
        assertEquals(92_000L, fourthFail.outcome.lockoutUntilMs)
        assertNull(fourthFail.upgradedPinHash)

        // Success upgrades legacy hash and resets fail count & lockout
        val success = PinLockPolicy.evaluateAttempt("246810", legacy, 4, 92_000L, 92_000L)
        assertTrue(success.outcome.success)
        assertFalse(success.blockedByLockout)
        assertEquals(0, success.outcome.failCount)
        assertEquals(0L, success.outcome.lockoutUntilMs)
        assertNotNull(success.upgradedPinHash)
        assertTrue(PinLockPolicy.hasSaltedFormat(success.upgradedPinHash!!))
        assertTrue(PinLockPolicy.verify("246810", success.upgradedPinHash!!))
    }

    @Test
    fun verifyGuardPreventsConcurrentDuplicateAndPostUnlockSubmissions() {
        val guard = PinVerifyGuard()
        assertFalse(guard.isInFlight())
        assertFalse(guard.isUnlocked())

        val firstToken = guard.tryAcquire()
        assertTrue(firstToken > 0L)
        assertTrue(guard.isInFlight())
        assertEquals(0L, guard.tryAcquire())

        // Stale or zero tokens cannot release the active attempt
        guard.release(0L, succeeded = true)
        guard.release(firstToken + 42L, succeeded = true)
        assertTrue(guard.isInFlight())
        assertFalse(guard.isUnlocked())

        // Error/failure/cancellation release allows retrying
        guard.release(firstToken, succeeded = false)
        assertFalse(guard.isInFlight())
        assertFalse(guard.isUnlocked())

        val secondToken = guard.tryAcquire()
        assertTrue(secondToken > firstToken)
        guard.release(secondToken, succeeded = true)
        assertFalse(guard.isInFlight())
        assertTrue(guard.isUnlocked())

        // Once unlocked, no more attempts are admitted (no duplicate finish())
        assertEquals(0L, guard.tryAcquire())
    }

    @Test
    fun concurrentDoubleTapRaceNeverDoubleCountsOrUnlocksTwice() {
        val stored = PinLockPolicy.hash("654321")
        val guard = PinVerifyGuard()
        val failCount = AtomicInteger(0)
        val lockoutUntilMs = AtomicLong(0L)
        val executor = Executors.newFixedThreadPool(16)
        try {
            // Simulate 3 rapid double-tap bursts (16 threads per burst) with a wrong PIN
            for (round in 1..3) {
                val ready = CountDownLatch(16)
                val start = CountDownLatch(1)
                val done = CountDownLatch(16)
                val admitted = AtomicInteger(0)
                val nowMs = 100_000L + round * 1_000L
                repeat(16) {
                    executor.execute {
                        ready.countDown()
                        start.await()
                        val token = guard.tryAcquire()
                        if (token != 0L) {
                            admitted.incrementAndGet()
                            try {
                                val eval = PinLockPolicy.evaluateAttempt(
                                    pin = "111111",
                                    storedHash = stored,
                                    currentFailCount = failCount.get(),
                                    currentLockoutUntilMs = lockoutUntilMs.get(),
                                    nowMs = nowMs
                                )
                                if (!eval.blockedByLockout && !eval.outcome.success) {
                                    failCount.set(eval.outcome.failCount)
                                    lockoutUntilMs.set(eval.outcome.lockoutUntilMs)
                                }
                            } finally {
                                guard.release(token, succeeded = false)
                            }
                        }
                        done.countDown()
                    }
                }
                assertTrue(ready.await(5, TimeUnit.SECONDS))
                start.countDown()
                assertTrue(done.await(5, TimeUnit.SECONDS))
                assertEquals(1, admitted.get())
                assertEquals(round, failCount.get())
            }
            assertTrue(lockoutUntilMs.get() > 103_000L)

            // After lockout expires, 16 threads race with the correct PIN -> only 1 unlocks
            val unlockReady = CountDownLatch(16)
            val unlockStart = CountDownLatch(1)
            val unlockDone = CountDownLatch(16)
            val unlockCount = AtomicInteger(0)
            val afterLockoutMs = lockoutUntilMs.get() + 1L
            repeat(16) {
                executor.execute {
                    unlockReady.countDown()
                    unlockStart.await()
                    val token = guard.tryAcquire()
                    if (token != 0L) {
                        var ok = false
                        try {
                            val eval = PinLockPolicy.evaluateAttempt(
                                pin = "654321",
                                storedHash = stored,
                                currentFailCount = failCount.get(),
                                currentLockoutUntilMs = lockoutUntilMs.get(),
                                nowMs = afterLockoutMs
                            )
                            ok = eval.outcome.success
                            if (ok) {
                                failCount.set(0)
                                lockoutUntilMs.set(0L)
                                unlockCount.incrementAndGet()
                            }
                        } finally {
                            guard.release(token, succeeded = ok)
                        }
                    }
                    unlockDone.countDown()
                }
            }
            assertTrue(unlockReady.await(5, TimeUnit.SECONDS))
            unlockStart.countDown()
            assertTrue(unlockDone.await(5, TimeUnit.SECONDS))
            assertEquals(1, unlockCount.get())
            assertEquals(0, failCount.get())
            assertEquals(0L, lockoutUntilMs.get())
            assertTrue(guard.isUnlocked())
        } finally {
            executor.shutdownNow()
        }
    }

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { String.format("%02x", it) }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            out[i] = ((Character.digit(hex[i * 2], 16) shl 4) + Character.digit(hex[i * 2 + 1], 16)).toByte()
        }
        return out
    }
}
