package com.example.recordexpenses.database

import org.junit.Assert.assertTrue
import org.junit.Test

class Migration9To10Test {
    @Test
    fun migration9To10CreatesAssetOpeningsTable() {
        val statements = DatabaseProvider.migration9To10Statements()
        assertTrue(statements.isNotEmpty())
        val sql = statements.joinToString("\n")
        assertTrue(sql.contains("asset_openings"))
        assertTrue(sql.contains("ledgerId"))
        assertTrue(sql.contains("cents"))
        assertTrue(sql.contains("fallback"))
        assertTrue(sql.contains("PRIMARY KEY"))
    }
}
