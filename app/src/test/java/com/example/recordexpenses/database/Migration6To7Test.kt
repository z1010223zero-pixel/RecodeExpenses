package com.example.recordexpenses.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验 6→7 迁移（转账 toLedgerId 列）与 Room 导出的 v7 schema 一致。
 */
class Migration6To7Test {

    private val destructiveKeywordPattern =
        Regex("""\b(DROP|DELETE|REFERENCES)\b""")

    @Test
    fun migrationAddsSingleNullableColumn() {
        val statements = DatabaseProvider.migration6To7Statements()
        assertEquals(1, statements.size)
        val normalized = statements[0].replace(Regex("""\s+"""), " ").trim()
        assertEquals("ALTER TABLE expenses ADD COLUMN toLedgerId INTEGER", normalized)
    }

    @Test
    fun migrationStatementsAreNonDestructive() {
        for (statement in DatabaseProvider.migration6To7Statements()) {
            val normalized = statement.replace(Regex("""\s+"""), " ").trim().uppercase()
            assertFalse(statement, destructiveKeywordPattern.containsMatchIn(normalized))
        }
    }

    @Test
    fun exportedSchemaContainsToLedgerIdColumn() {
        val schemaFile = schemaFile()
        assertTrue("找不到 Room 导出的 v7 schema: " + schemaFile.path, schemaFile.isFile)
        val text = schemaFile.readText()
        assertTrue("v7 schema 应包含 toLedgerId 列", text.contains("\"toLedgerId\""))
    }

    /** Room 导出 schema 位于 app/schemas，单测工作目录为模块目录 app/。 */
    private fun schemaFile(): java.io.File {
        val relative = "com.example.recordexpenses.database.AppDatabase/7.json"
        val candidates = listOf(java.io.File("schemas/" + relative), java.io.File("app/schemas/" + relative))
        return candidates.firstOrNull { it.isFile }
            ?: java.io.File("schemas/" + relative)
    }
}
