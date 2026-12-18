package com.example.recordexpenses.database

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteStatement
import java.io.File
import java.lang.reflect.Proxy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验 8→9 迁移（expenses.amount → amountCents 整数分回填、重建索引与 sync_checkpoint 表）
 * 与 Room 导出的 v9 schema 一致，并在纯 JVM 下覆盖舍入回填与非法金额拦截。
 */
class Migration8To9Test {

    private data class ColumnSpec(
        val name: String,
        val affinity: String,
        val notNull: Boolean
    )

    private val createIndexPattern =
        Regex("""CREATE INDEX (\w+) ON (\w+)\(([^)]*)\)""")

    private val createTablePattern =
        Regex("""CREATE TABLE (\w+)\s*\((.+)\)""")

    @Test
    fun exportedSchemaMatchesMigrationTablesColumnsAndIndices() {
        val root = JSONObject(schemaFile().readText()).getJSONObject("database")
        assertEquals(9, root.getInt("version"))

        val entities = entitiesByTable(root.getJSONArray("entities"))
        val statements = DatabaseProvider.migration8To9Statements()
        assertEquals(6, statements.size)

        val expensesEntity = entities.getValue("expenses")
        val expensesColumns = parseSchemaFields(expensesEntity.getJSONArray("fields"))
        assertEquals(
            listOf(
                "id", "ledgerId", "category", "amountCents", "type", "date", "note",
                "accountName", "source", "status", "createdAt", "updatedAt", "toLedgerId", "tags"
            ),
            expensesColumns.map { it.name }
        )
        assertFalse("v9 expenses 不应再保留浮点 amount 列", expensesColumns.any { it.name == "amount" })
        assertEquals(ColumnSpec("amountCents", "INTEGER", true), expensesColumns[3])

        val expensesPk = expensesEntity.getJSONObject("primaryKey")
        assertTrue(expensesPk.getBoolean("autoGenerate"))
        assertEquals(listOf("id"), jsonStringList(expensesPk.getJSONArray("columnNames")))

        val (rebuildTable, rebuildColumns) = parseCreateTable(statements[0])
        assertEquals("expenses_v9", rebuildTable)
        assertEquals(expensesColumns, rebuildColumns)
        assertTrue(statements[0].contains("id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"))

        assertEquals("DROP TABLE expenses", normalizeSql(statements[1]))
        assertEquals("ALTER TABLE expenses_v9 RENAME TO expenses", normalizeSql(statements[2]))

        val schemaIndices = parseSchemaIndices(expensesEntity.getJSONArray("indices"))
        val migrationIndices = listOf(statements[3], statements[4]).associate { sql ->
            val match = createIndexPattern.find(normalizeSql(sql))
                ?: throw AssertionError("无法解析索引语句: $sql")
            val indexName = match.groupValues[1]
            val tableName = match.groupValues[2]
            val columns = match.groupValues[3].split(",").map { it.trim() }
            assertEquals("expenses", tableName)
            assertEquals("index_${tableName}_${columns.joinToString("_")}", indexName)
            indexName to columns
        }
        assertEquals(
            mapOf(
                "index_expenses_ledgerId_date" to listOf("ledgerId", "date"),
                "index_expenses_ledgerId_type_date" to listOf("ledgerId", "type", "date")
            ),
            schemaIndices
        )
        assertEquals(schemaIndices, migrationIndices)

        val checkpointEntity = entities.getValue("sync_checkpoint")
        val checkpointColumns = parseSchemaFields(checkpointEntity.getJSONArray("fields"))
        assertEquals(
            listOf(
                ColumnSpec("scope", "TEXT", true),
                ColumnSpec("state", "TEXT", true)
            ),
            checkpointColumns
        )
        val checkpointPk = checkpointEntity.getJSONObject("primaryKey")
        assertFalse(checkpointPk.getBoolean("autoGenerate"))
        assertEquals(listOf("scope"), jsonStringList(checkpointPk.getJSONArray("columnNames")))
        assertEquals(0, checkpointEntity.getJSONArray("indices").length())

        val (checkpointTable, migratedCheckpointColumns) = parseCreateTable(statements[5])
        assertEquals("sync_checkpoint", checkpointTable)
        assertEquals(checkpointColumns, migratedCheckpointColumns)
        assertTrue(normalizeSql(statements[5]).contains("scope TEXT NOT NULL PRIMARY KEY"))
    }

    @Test
    fun migrationStatementsOnlyDropLegacyExpensesDuringRebuild() {
        val migration = DatabaseProvider.migration8To9()
        assertEquals(8, migration.startVersion)
        assertEquals(9, migration.endVersion)

        val statements = DatabaseProvider.migration8To9Statements()
        val forbidden = Regex("""\b(DELETE|REFERENCES)\b""")
        for (sql in statements) {
            val upper = normalizeSql(sql).uppercase()
            assertFalse(sql, forbidden.containsMatchIn(upper))
            if (upper.startsWith("DROP ")) {
                assertEquals("DROP TABLE EXPENSES", upper)
            }
        }
    }

    @Test
    fun migrateBackfillsAmountCentsHalfUpAndPreservesAllColumns() {
        val db = RecordingMigrationDb(
            legacyRows = listOf(
                1L to 1.005,
                2L to 2.675,
                3L to 18.5,
                4L to (0.1 + 0.2),
                5L to 999999.99
            )
        )

        DatabaseProvider.migration8To9().migrate(db.asSupportDb())

        val expectedStatements = DatabaseProvider.migration8To9Statements().map(::normalizeSql)
        assertEquals(expectedStatements, db.executedSql.map(::normalizeSql))
        assertEquals(listOf("SELECT id, amount FROM expenses"), db.queries)
        assertEquals(1, db.compiledSql.size)

        val insertSql = normalizeSql(db.compiledSql.single())
        assertEquals(
            "INSERT INTO expenses_v9 SELECT id, ledgerId, category, ?, type, date, note, " +
                "accountName, source, status, createdAt, updatedAt, toLedgerId, tags FROM expenses WHERE id=?",
            insertSql
        )
        assertEquals(
            listOf(
                101L to 1L,
                268L to 2L,
                1850L to 3L,
                30L to 4L,
                99999999L to 5L
            ),
            db.insertedCentsAndIds
        )
        assertTrue(db.cursorClosed)
        assertTrue(db.statementClosed)
    }

    @Test
    fun migrateRejectsNonFiniteAmountBeforeDroppingExpenses() {
        for (badAmount in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            val db = RecordingMigrationDb(legacyRows = listOf(42L to badAmount))
            val error = assertThrows(IllegalStateException::class.java) {
                DatabaseProvider.migration8To9().migrate(db.asSupportDb())
            }
            assertEquals("无法迁移无效金额", error.message)
            assertFalse(db.executedSql.any { normalizeSql(it).equals("DROP TABLE expenses", ignoreCase = true) })
            assertTrue(db.cursorClosed)
            assertTrue(db.statementClosed)
        }
    }

    private fun schemaFile(): File {
        val relative = "com.example.recordexpenses.database.AppDatabase/9.json"
        val candidates = listOf(File("schemas/$relative"), File("app/schemas/$relative"))
        return candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("找不到 Room 导出的 v9 schema，请检查 exportSchema 与 room.schemaLocation")
    }

    private fun entitiesByTable(array: JSONArray): Map<String, JSONObject> {
        val result = linkedMapOf<String, JSONObject>()
        for (i in 0 until array.length()) {
            val entity = array.getJSONObject(i)
            result[entity.getString("tableName")] = entity
        }
        return result
    }

    private fun parseSchemaFields(fields: JSONArray): List<ColumnSpec> {
        val result = mutableListOf<ColumnSpec>()
        for (i in 0 until fields.length()) {
            val field = fields.getJSONObject(i)
            result += ColumnSpec(
                name = field.getString("columnName"),
                affinity = field.getString("affinity"),
                notNull = field.getBoolean("notNull")
            )
        }
        return result
    }

    private fun parseSchemaIndices(indices: JSONArray): Map<String, List<String>> {
        val result = linkedMapOf<String, List<String>>()
        for (i in 0 until indices.length()) {
            val idx = indices.getJSONObject(i)
            result[idx.getString("name")] = jsonStringList(idx.getJSONArray("columnNames"))
        }
        return result
    }

    private fun jsonStringList(array: JSONArray): List<String> =
        List(array.length()) { array.getString(it) }

    private fun parseCreateTable(sql: String): Pair<String, List<ColumnSpec>> {
        val match = createTablePattern.find(normalizeSql(sql))
            ?: throw AssertionError("无法解析建表语句: $sql")
        val table = match.groupValues[1]
        val columns = match.groupValues[2].split(",").map { raw ->
            val tokens = raw.trim().split(Regex("""\s+"""))
            val name = tokens[0].removeSurrounding("`")
            val affinity = tokens[1].uppercase()
            val notNull = raw.uppercase().contains("NOT NULL")
            ColumnSpec(name, affinity, notNull)
        }
        return table to columns
    }

    private fun normalizeSql(sql: String): String =
        sql.replace(Regex("""\s+"""), " ").trim()

    private class RecordingMigrationDb(private val legacyRows: List<Pair<Long, Double>>) {
        val executedSql = mutableListOf<String>()
        val queries = mutableListOf<String>()
        val compiledSql = mutableListOf<String>()
        val insertedCentsAndIds = mutableListOf<Pair<Long, Long>>()
        var cursorClosed = false
        var statementClosed = false

        fun asSupportDb(): SupportSQLiteDatabase {
            val loader = SupportSQLiteDatabase::class.java.classLoader
            val cursor = Proxy.newProxyInstance(loader, arrayOf(Cursor::class.java)) { proxy, method, args ->
                handleCursor(proxy, method.name, args)
            } as Cursor
            val statement = Proxy.newProxyInstance(
                loader,
                arrayOf(SupportSQLiteStatement::class.java)
            ) { proxy, method, args ->
                handleStatement(proxy, method.name, args)
            } as SupportSQLiteStatement
            return Proxy.newProxyInstance(loader, arrayOf(SupportSQLiteDatabase::class.java)) { proxy, method, args ->
                when (method.name) {
                    "execSQL" -> {
                        executedSql += args!![0] as String
                        null
                    }
                    "query" -> {
                        queries += args!![0] as String
                        cursor
                    }
                    "compileStatement" -> {
                        compiledSql += args!![0] as String
                        statement
                    }
                    "equals" -> proxy === args?.get(0)
                    "hashCode" -> System.identityHashCode(proxy)
                    "toString" -> "RecordingMigrationDb"
                    else -> throw UnsupportedOperationException("Unexpected db call: ${method.name}")
                }
            } as SupportSQLiteDatabase
        }

        private var cursorIndex = -1
        private val boundLongs = mutableMapOf<Int, Long>()

        private fun handleCursor(proxy: Any, methodName: String, args: Array<Any?>?): Any? = when (methodName) {
            "moveToNext" -> {
                cursorIndex++
                cursorIndex < legacyRows.size
            }
            "getLong" -> {
                require((args!![0] as Int) == 0)
                legacyRows[cursorIndex].first
            }
            "getDouble" -> {
                require((args!![0] as Int) == 1)
                legacyRows[cursorIndex].second
            }
            "close" -> {
                cursorClosed = true
                null
            }
            "equals" -> proxy === args?.get(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "RecordingCursor"
            else -> throw UnsupportedOperationException("Unexpected cursor call: $methodName")
        }

        private fun handleStatement(proxy: Any, methodName: String, args: Array<Any?>?): Any? = when (methodName) {
            "bindLong" -> {
                boundLongs[args!![0] as Int] = args[1] as Long
                null
            }
            "executeInsert" -> {
                val cents = boundLongs.getValue(1)
                val id = boundLongs.getValue(2)
                insertedCentsAndIds += cents to id
                boundLongs.clear()
                id
            }
            "close" -> {
                statementClosed = true
                null
            }
            "equals" -> proxy === args?.get(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "RecordingStatement"
            else -> throw UnsupportedOperationException("Unexpected statement call: $methodName")
        }
    }
}
