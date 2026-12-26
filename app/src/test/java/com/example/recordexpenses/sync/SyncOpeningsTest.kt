package com.example.recordexpenses.sync

import com.example.recordexpenses.Opening
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SyncOpeningsTest {
    @Test
    fun archiveRoundTripPreservesAssetOpenings() {
        val dir = Files.createTempDirectory("sync-openings-test").toFile()
        try {
            val stage = File(dir, "stage").apply { mkdirs() }
            val images = File(dir, "images").apply { mkdirs() }
            val archive = SyncArchive(stage, images)
            val openings = mapOf(
                "个人账本" to Opening("现金", mapOf("现金" to 10000L, "银行卡" to 250000L))
            )
            val encrypted = archive.pack(emptyMap(), "StrongPassw0rd!2026", openings)
            val payload = archive.unpackPayload(encrypted, "StrongPassw0rd!2026")
            assertEquals(openings, payload.openings)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun mergeAssetOpeningsCombinesDisjointAndRejectsConflict() {
        val local = mapOf("账本A" to Opening("现金", mapOf("现金" to 500L)))
        val remote = mapOf("账本B" to Opening("微信", mapOf("微信" to 800L)))
        val merged = CloudSyncManager.mergeAssetOpenings(local, remote)
        assertEquals(2, merged.size)
        assertEquals(500L, merged.getValue("账本A").cents["现金"])
        assertEquals(800L, merged.getValue("账本B").cents["微信"])

        val conflicting = mapOf("账本A" to Opening("现金", mapOf("现金" to 999L)))
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncManager.mergeAssetOpenings(local, conflicting)
        }
    }
}
