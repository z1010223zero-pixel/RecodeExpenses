package com.example.recordexpenses.database

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验 5→6 迁移补建的索引与 Room 导出的 v6 schema 完全一致，
 * 避免「新装库（Room 建表）与升级库（迁移 SQL）」结构漂移。
 */
class Migration5To6Test {

    private val schemaIndexPattern =
        Regex("""CREATE INDEX IF NOT EXISTS `([^`]+)` ON `\$\{TABLE_NAME\}` \(([^)]*)\)""")

    private val migrationIndexPattern =
        Regex("""CREATE INDEX IF NOT EXISTS (\w+) ON (\w+)\(([^)]*)\)""")

    private val destructiveKeywordPattern =
        Regex("""\b(ALTER|DROP|INSERT|UPDATE|DELETE|REFERENCES)\b""")

    @Test
    fun schemaIndicesMatchMigrationStatements() {
        val schemaIndices = exportedSchemaIndices()
        val migrationIndices = migrationIndices()

        assertEquals(5, schemaIndices.size)
        assertEquals(schemaIndices, migrationIndices)
    }

    @Test
    fun migrationStatementsAreIdempotentAndNonDestructive() {
        val statements = DatabaseProvider.migration5To6Statements()
        assertEquals(5, statements.size)
        for (statement in statements) {
            val normalized = statement.replace(Regex("""\s+"""), " ").trim().uppercase()
            assertTrue(statement, normalized.startsWith("CREATE INDEX IF NOT EXISTS "))
            assertFalse(statement, destructiveKeywordPattern.containsMatchIn(normalized))
        }
    }

    /** Room 导出 schema 位于 app/schemas，单测工作目录为模块目录 app/。 */
    private fun schemaFile(): File {
        val relative = "com.example.recordexpenses.database.AppDatabase/6.json"
        val candidates = listOf(File("schemas/" + relative), File("app/schemas/" + relative))
        return candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("找不到 Room 导出的 v6 schema，请检查 exportSchema 与 room.schemaLocation")
    }

    /** 索引名 -> 列顺序，取自 schema JSON 中 Room 生成的 createSql。 */
    private fun exportedSchemaIndices(): Map<String, List<String>> {
        return schemaIndexPattern.findAll(schemaFile().readText()).map { match ->
            match.groupValues[1] to parseColumns(match.groupValues[2])
        }.toMap()
    }

    /** 索引名 -> 列顺序，并校验迁移语句中的表名与索引名命名规则一致。 */
    private fun migrationIndices(): Map<String, List<String>> {
        return DatabaseProvider.migration5To6Statements().map { statement ->
            val match = migrationIndexPattern.find(statement)
                ?: throw AssertionError("无法解析迁移语句: " + statement)
            val name = match.groupValues[1]
            val table = match.groupValues[2]
            val columns = parseColumns(match.groupValues[3])
            assertEquals(
                "索引名与表/列不匹配: " + statement,
                "index_" + table + "_" + columns.joinToString("_"),
                name
            )
            name to columns
        }.toMap()
    }

    private fun parseColumns(raw: String): List<String> {
        return raw.split(",").map { it.trim().removeSurrounding("`") }
    }
}
