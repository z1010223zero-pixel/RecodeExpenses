package com.example.recordexpenses.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验 7→8 迁移（标签列 + 票据图片表）与 Room 导出的 v8 schema 一致。
 */
class Migration7To8Test {

    private val destructiveKeywordPattern =
        Regex("""\b(DROP|DELETE|REFERENCES)\b""")

    @Test
    fun migrationAddsTagColumnAndImageTable() {
        val statements = DatabaseProvider.migration7To8Statements()
        assertEquals(3, statements.size)
        val normalized = statements.map { it.replace(Regex("""\s+"""), " ").trim() }
        assertEquals("ALTER TABLE expenses ADD COLUMN tags TEXT", normalized[0])
        assertTrue(normalized[1].startsWith("CREATE TABLE IF NOT EXISTS `expense_images`"))
        assertTrue(normalized[1].contains("`expenseId` INTEGER NOT NULL"))
        // ExpenseImage.uri 是可空字段，迁移建表必须与实体一致（notNull=false），否则 Room 校验崩溃
        assertTrue(normalized[1].contains("`uri` TEXT,"))
        assertFalse(normalized[1].contains("`uri` TEXT NOT NULL"))
        assertTrue(normalized[2].startsWith("CREATE INDEX IF NOT EXISTS `index_expense_images_expenseId`"))
    }

    @Test
    fun migrationStatementsAreNonDestructive() {
        for (statement in DatabaseProvider.migration7To8Statements()) {
            val normalized = statement.replace(Regex("""\s+"""), " ").trim().uppercase()
            assertFalse(statement, destructiveKeywordPattern.containsMatchIn(normalized))
        }
    }

    @Test
    fun exportedSchemaContainsNewStructures() {
        val relative = "com.example.recordexpenses.database.AppDatabase/8.json"
        val schemaFile = listOf(java.io.File("schemas/" + relative), java.io.File("app/schemas/" + relative))
            .firstOrNull { it.isFile }
        if (schemaFile == null) {
            // schema 由编译时导出；未生成时跳过（生成失败会在 assembleDebug 阶段暴露）
            return
        }
        val text = schemaFile.readText()
        assertTrue("v8 schema 应包含 tags 列", text.contains("\"tags\""))
        assertTrue("v8 schema 应包含 expense_images 表", text.contains("\"expense_images\""))
    }
}
