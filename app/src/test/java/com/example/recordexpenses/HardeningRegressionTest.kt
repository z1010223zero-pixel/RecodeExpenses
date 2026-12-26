package com.example.recordexpenses

import com.example.recordexpenses.domain.PinLockPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class HardeningRegressionTest {

    @Test
    fun pinLockoutPrefersMonotonicClockEvenWhenWallClockJumpsForward() {
        val nowElapsed = 500_000L
        val elapsedUntil = nowElapsed + 60_000L
        // Wall clock jumped 2 hours ahead so wallUntil < nowWall, but monotonic clock still has 60s left.
        val effective = PinLockPolicy.resolveEffectiveLockoutUntilElapsedMs(
            wallLockoutUntilMs = 1_000_000L,
            elapsedLockoutUntilMs = elapsedUntil,
            nowWallMs = 8_200_000L,
            nowElapsedMs = nowElapsed
        )
        assertEquals(elapsedUntil, effective)
    }

    @Test
    fun pinLockoutClampsRemainingDurationAfterRebootOrWallRollback() {
        val nowElapsed = 10_000L
        val maxLockout = 15 * 60 * 1000L
        // Stale elapsedLockout from previous boot (exceeds maxLockout ahead) + wall clock rolled back 10 hours.
        val effective = PinLockPolicy.resolveEffectiveLockoutUntilElapsedMs(
            wallLockoutUntilMs = 40_000_000L,
            elapsedLockoutUntilMs = 99_000_000L,
            nowWallMs = 1_000_000L,
            nowElapsedMs = nowElapsed,
            maxLockoutMs = maxLockout
        )
        assertEquals(nowElapsed + maxLockout, effective)
    }

    @Test
    fun pinLockoutMigratesLegacyWallClockWhenElapsedMissing() {
        val nowElapsed = 20_000L
        val effective = PinLockPolicy.resolveEffectiveLockoutUntilElapsedMs(
            wallLockoutUntilMs = 1_045_000L,
            elapsedLockoutUntilMs = 0L,
            nowWallMs = 1_000_000L,
            nowElapsedMs = nowElapsed
        )
        assertEquals(nowElapsed + 45_000L, effective)
    }

    @Test
    fun csvExportGuardsFormulasOnlyWhenEnabled() {
        assertEquals("'=SUM(A1:A2)", DataTransferManager.escapeCsv("=SUM(A1:A2)", true))
        assertEquals("'+cmd|' /C calc'!A0", DataTransferManager.escapeCsv("+cmd|' /C calc'!A0", true))
        assertEquals("'-1+1", DataTransferManager.escapeCsv("-1+1", true))
        assertEquals("'@HYPERLINK", DataTransferManager.escapeCsv("@HYPERLINK", true))
        assertEquals("\"'=A1,B1\"", DataTransferManager.escapeCsv("=A1,B1", true))

        // Internal ZIP backup must stay lossless for round-trip restore
        assertEquals("=SUM(A1:A2)", DataTransferManager.escapeCsv("=SUM(A1:A2)", false))
        assertEquals("-50", DataTransferManager.escapeCsv("-50", false))
        assertEquals("普通备注", DataTransferManager.escapeCsv("普通备注", true))
    }
}
