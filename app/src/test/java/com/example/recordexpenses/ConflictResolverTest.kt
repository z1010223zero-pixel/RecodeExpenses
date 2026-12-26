package com.example.recordexpenses

import com.example.recordexpenses.sync.ConflictDecision
import com.example.recordexpenses.sync.ConflictResolver
import com.example.recordexpenses.sync.SyncConflict
import com.example.recordexpenses.sync.VersionChoice
import org.junit.Assert.*
import org.junit.Test

class ConflictResolverTest {
    private val keys = (1..12).map { "j:$it" }
    private val local = keys.associateWith { """[[],"2026-12-12","diary","好","local-$it","",""]""" }
    private val remote = keys.associateWith { if (it == "j:1") "" else local.getValue(it).replace("local", "remote") }
    private val choices = keys.associateWith { if (it == "j:2") VersionChoice.LOCAL else VersionChoice.CLOUD }

    private fun request() = assertThrows(SyncConflict::class.java) {
        ConflictResolver.resolve("scope", keys, local, remote, null)
    }

    @Test fun allConflictsVisibleAndMixedSelectionSurvivesReordering() {
        val prompt = request()
        assertEquals(12, prompt.items.size)
        assertEquals("已删除", prompt.items.first().remote)
        assertTrue(prompt.items.last().remote.contains("remote-j:12"))
        val merged = ConflictResolver.resolve("scope", keys.reversed(), local, remote,
            ConflictDecision(prompt.token, choices))
        assertEquals("", merged["j:1"])
        assertEquals(local["j:2"], merged["j:2"])
        assertEquals(remote["j:12"], merged["j:12"])
    }

    @Test fun incompleteOrStaleDecisionsNeverApply() {
        val decision = ConflictDecision(request().token, choices)
        for (changed in listOf(choices - "j:1", choices + ("extra" to VersionChoice.CLOUD))) {
            assertThrows(SyncConflict::class.java) {
                ConflictResolver.resolve("scope", keys, local, remote, decision.copy(choices = changed))
            }
        }
        assertThrows(SyncConflict::class.java) {
            ConflictResolver.resolve("other", keys, local, remote, decision)
        }
        assertThrows(SyncConflict::class.java) {
            ConflictResolver.resolve("scope", keys, local, remote + ("j:2" to ""), decision)
        }
        assertThrows(IllegalStateException::class.java) {
            ConflictResolver.resolve("scope", emptyList(), local, remote, decision)
        }
    }
}
