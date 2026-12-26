package com.example.recordexpenses

import com.example.recordexpenses.model.JournalImage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JournalIntegrityTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun chunksAndDeduplicatesAcrossSqliteLimit() {
        val sizes = mutableListOf<Int>()
        val grouped = JournalRepository.loadImages((1L..1801L).toList() + 2L) { ids ->
            sizes.add(ids.size)
            ids.map { JournalImage(it, "file:///$it", 0, "") }
        }
        assertEquals(listOf(900, 900, 1), sizes)
        assertEquals(1801, grouped.size)
        assertEquals(1, grouped.getValue(2L).size)
        assertEquals("file:///1801", grouped.getValue(1801L).single().uri)
        assertTrue(JournalRepository.loadImages(emptyList()) { error("unexpected query") }.isEmpty())
    }

    @Test fun onlyReclaimsUnsharedCommittedCandidates() {
        val dir = folder.newFolder("images")
        val files = (0..5).map { File(dir, "$it.jpg").apply { writeText("image") } }
        val uris = files.map { it.toURI().toString() }
        val snapshot = JSONObject().put("receiptUris", JSONArray(listOf(uris[3]))).toString()
        val candidates = uris.take(4) + "file:///external/4.jpg" + "content://picker/5.jpg"
        ImageReclaimer.reclaim(dir, candidates, listOf(uris[1]), listOf(uris[2]), listOf(snapshot))
        assertFalse(files.first().exists())
        assertTrue(files.drop(1).all { it.exists() })
        ImageReclaimer.reclaim(dir, candidates, emptyList(), emptyList(), emptyList())
        assertTrue(files.take(4).none { it.exists() })
        assertTrue(files.takeLast(2).all { it.exists() })
    }

    @Test fun invalidSnapshotPreventsCleanup() {
        val dir = folder.newFolder("images")
        val image = File(dir, "a.jpg").apply { writeText("keep") }
        assertThrows(org.json.JSONException::class.java) {
            ImageReclaimer.reclaim(dir, listOf(image.toURI().toString()), emptyList(), emptyList(), listOf("{"))
        }
        assertTrue(image.exists())
    }
}
