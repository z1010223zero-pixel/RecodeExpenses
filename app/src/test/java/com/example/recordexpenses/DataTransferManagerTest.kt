package com.example.recordexpenses

import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.ui.ImportReview
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Calendar
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DataTransferManager 纯 JVM 单元测试：
 * 覆盖转账行字段保真、批量/单行重试失败语义、时间与账本范围导出筛选、SHA-256 重复导入判定及导出/导入往返。
 */
class DataTransferManagerTest {
    @Test fun restoredDraftRetriesOnlySelectedRowInOriginalLedger() {
        val store = FakeTransferStore()
        val rows = listOf(CsvRetryEngine.FailedRow(3, "bad"), CsvRetryEngine.FailedRow(5, "other"))
        val original = ImportReview("report", rows, listOf("a", "b"), 1L).select(rows.last())
            .copy(editedLine = "2026-04-01 09:00:00,餐饮,支出,18.5,早饭")
        val state = requireNotNull(ImportReview.restore(original.snapshot()))
        assertEquals(listOf(3, 5), state.rows.map { it.lineNo })
        assertEquals(original.errors, state.errors)
        assertEquals(original.editedLine, state.editedLine)
        val manager = DataTransferManager(null, store)
        fun retry() = manager.retrySnapshot(state.rows, state.selectedLineNo, state.editedLine, state.ledgerId)
        store.activeWriteLedgerId = 2L
        org.junit.Assert.assertThrows(IllegalStateException::class.java) { retry() }
        assertTrue(store.expenses.isEmpty())
        store.activeWriteLedgerId = 1L
        assertEquals(3, retry().remainingRows.single().lineNo)
        assertEquals(1850L, store.expenses.single().amountCents)
    }

    @Test fun noPartialOrInterruptedRetryCanBeReplayed() {
        val review = ImportReview("report", listOf(CsvRetryEngine.FailedRow(9, "a")), listOf("b"), 1L)
        for (snapshot in listOf(review.copy(submitting = true).snapshot(),
                review.copy(editedLine = "x".repeat(25000)).snapshot(), "bad-json")) {
            val restored = requireNotNull(ImportReview.restore(snapshot))
            assertTrue(restored.rows.isEmpty())
            assertFalse(restored.submitting)
            assertTrue(restored.message.isNotBlank())
        }
    }


    private class FakeTransferStore(
        initialLedgers: List<Pair<Long, String>> = listOf(1L to "个人账本", 2L to "家庭账本"),
        var activeWriteLedgerId: Long = 1L
    ) : DataTransferManager.Store {

        val expenses = mutableListOf<Expense>()
        val ledgers = mutableListOf<Ledger>()
        val importedHashes = mutableSetOf<String>()
        var failOnInsert = false
        private var nextLedgerId = 1L
        private var nextExpenseId = 1L

        init {
            for ((id, name) in initialLedgers) {
                val ledger = Ledger(name, if (id == 1L) 1 else 0, "2026-01-01 00:00:00", "2026-01-01 00:00:00")
                ledger.id = id
                ledgers += ledger
                if (id >= nextLedgerId) {
                    nextLedgerId = id + 1
                }
            }
        }

        override fun getAllExpenses(): List<Expense> = expenses.toList()

        override fun getAllLedgers(): List<Ledger> = ledgers.toList()

        override fun createLedger(name: String): Long {
            val id = nextLedgerId++
            val ledger = Ledger(name, 0, "2026-01-01 00:00:00", "2026-01-01 00:00:00")
            ledger.id = id
            ledgers += ledger
            return id
        }

        override fun resolveWriteLedgerId(): Long = activeWriteLedgerId

        override fun insertExpense(expense: Expense) {
            if (failOnInsert) {
                throw IllegalStateException("simulated insert error")
            }
            if (expense.id == 0L) {
                expense.id = nextExpenseId++
            }
            expenses += expense
        }

        override fun insertExpensesInTransaction(expenses: List<Expense>) {
            runInTransaction {
                for (expense in expenses) {
                    insertExpense(expense)
                }
            }
        }

        override fun runInTransaction(action: Runnable) {
            val savedExpenses = expenses.toList()
            val savedLedgers = ledgers.toList()
            val savedNextLedgerId = nextLedgerId
            val savedNextExpenseId = nextExpenseId
            try {
                action.run()
            } catch (t: Throwable) {
                expenses.clear()
                expenses.addAll(savedExpenses)
                ledgers.clear()
                ledgers.addAll(savedLedgers)
                nextLedgerId = savedNextLedgerId
                nextExpenseId = savedNextExpenseId
                throw t
            }
        }

        override fun hasImportedCsvHash(sha256: String): Boolean = importedHashes.contains(sha256)

        override fun recordImportedCsvHash(sha256: String) {
            importedHashes += sha256
        }
    }

    @Test
    fun buildExpenseForInsertPreservesTransferTargetNoteLedgerAndTags() {
        val store = FakeTransferStore(
            initialLedgers = listOf(1L to "个人账本", 2L to "家庭账本", 3L to "目标 2026")
        )
        val manager = DataTransferManager(null, store)
        val date = Date(1712000000000L)

        val transferWithNote = manager.buildExpenseForInsert(
            CsvExpenseParser.ParsedRow(
                "转账", 500.25, CsvExpenseParser.TYPE_TRANSFER, date,
                "转入:家庭账本 积蓄搬家", "个人账本", "储蓄,调拨"
            ),
            1L
        )
        assertNotNull(transferWithNote)
        assertEquals(CsvExpenseParser.TYPE_TRANSFER, transferWithNote!!.type)
        assertEquals("转账", transferWithNote.category)
        assertEquals(1L, transferWithNote.ledgerId)
        assertEquals(2L, transferWithNote.toLedgerId)
        assertEquals("积蓄搬家", transferWithNote.note)
        assertEquals("储蓄,调拨", transferWithNote.tags)
        assertEquals(50025L, transferWithNote.amountCents)

        val transferSpaceName = manager.buildExpenseForInsert(
            CsvExpenseParser.ParsedRow(
                "转账", 88.0, CsvExpenseParser.TYPE_TRANSFER, date,
                "转入:目标 2026", "个人账本", ""
            ),
            1L
        )
        assertNotNull(transferSpaceName)
        assertEquals(3L, transferSpaceName!!.toLedgerId)
        assertEquals("", transferSpaceName.note)
    }

    @Test
    fun buildExpenseForInsertRejectsInvalidOrSelfTransfers() {
        val store = FakeTransferStore()
        val manager = DataTransferManager(null, store)
        val date = Date(1712000000000L)

        // 缺少转入:前缀
        assertNull(
            manager.buildExpenseForInsert(
                CsvExpenseParser.ParsedRow("转账", 100.0, CsvExpenseParser.TYPE_TRANSFER, date, "家庭账本", "个人账本", ""),
                1L
            )
        )
        // 目标账本不存在
        assertNull(
            manager.buildExpenseForInsert(
                CsvExpenseParser.ParsedRow("转账", 100.0, CsvExpenseParser.TYPE_TRANSFER, date, "转入:不存在账本", "个人账本", ""),
                1L
            )
        )
        // 转入与转出账本相同
        assertNull(
            manager.buildExpenseForInsert(
                CsvExpenseParser.ParsedRow("转账", 100.0, CsvExpenseParser.TYPE_TRANSFER, date, "转入:个人账本", "个人账本", ""),
                1L
            )
        )
    }

    @Test
    fun importAndRetryPreservesFailedRowsAndRecoversTransferAfterTargetLedgerExists() {
        val store = FakeTransferStore()
        val manager = DataTransferManager(null, store)
        val csv = """
            日期,分类,类型,金额,备注,账本,标签
            2026-04-01 09:00:00,餐饮,支出,18.5,早饭,个人账本,日常
            2026-04-01 10:00:00,餐饮,支出,abc,坏金额
            2026-04-01 11:00:00,转账,转账,200.0,转入:养老金 月度定投,个人账本,储蓄
        """.trimIndent()

        assertEquals(1, manager.importFromCsvBytes(csv.toByteArray()))
        assertEquals(1, store.expenses.size)
        assertEquals(2, manager.failedRows.size)
        assertEquals(2, manager.lastImportErrors.size)
        assertEquals(3, manager.failedRows[0].lineNo)
        assertEquals(4, manager.failedRows[1].lineNo)

        // 首次重试：第 3 行仍不可解析，第 4 行目标账本仍不存在（写入抛出异常），均保留在失败列表中
        val firstRetry = manager.retryFailedRows()
        assertEquals(0, firstRetry.successCount)
        assertEquals(2, firstRetry.failedErrors.size)
        assertEquals("原第3行重试失败: 字段格式不合法", firstRetry.failedErrors[0])
        assertEquals("原第4行重试失败: 写入失败", firstRetry.failedErrors[1])
        assertEquals(2, manager.failedRows.size)

        // 补建「养老金」账本后批量重试：转账行应成功落库并保持 type=2 与目标账本 ID
        val pensionId = store.createLedger("养老金")
        val secondRetry = manager.retryFailedRows()
        assertEquals(1, secondRetry.successCount)
        assertEquals(listOf("原第3行重试失败: 字段格式不合法"), secondRetry.failedErrors)
        assertEquals(1, manager.failedRows.size)
        assertEquals(3, manager.failedRows.single().lineNo)

        val recovered = store.expenses.single { it.type == CsvExpenseParser.TYPE_TRANSFER }
        assertEquals(1L, recovered.ledgerId)
        assertEquals(pensionId, recovered.toLedgerId)
        assertEquals("月度定投", recovered.note)
        assertEquals("储蓄", recovered.tags)
        assertEquals(20000L, recovered.amountCents)
    }

    @Test
    fun retryCorrectedRowHandlesInvalidEditStoreFailureAndEventualSuccess() {
        val store = FakeTransferStore()
        val manager = DataTransferManager(null, store)
        val csv = """
            日期,分类,类型,金额,备注,账本,标签
            2026-04-01 09:00:00,餐饮,支出,bad,早饭
            2026-04-01 10:00:00,转账,转账,100.0,无目标前缀,个人账本,
        """.trimIndent()

        assertEquals(0, manager.importFromCsvBytes(csv.toByteArray()))
        assertEquals(2, manager.failedRows.size)

        // 修正后仍解析失败：保留修正后的行内容，不丢失用户编辑
        val stillInvalid = manager.retryCorrectedRow(2, "2026-04-01 09:00:00,餐饮,支出,still-bad,早饭")
        assertEquals(0, stillInvalid.successCount)
        assertEquals("原第2行重试失败: 字段格式不合法", stillInvalid.failedErrors.single())
        assertEquals("2026-04-01 09:00:00,餐饮,支出,still-bad,早饭", manager.failedRows[0].rawLine)

        // 解析通过但写入异常：同样保留修正后的行内容
        store.failOnInsert = true
        val sinkFailed = manager.retryCorrectedRow(2, "2026-04-01 09:00:00,餐饮,支出,28.5,早饭")
        assertEquals(0, sinkFailed.successCount)
        assertEquals("原第2行重试失败: 写入失败", sinkFailed.failedErrors.single())
        assertEquals("2026-04-01 09:00:00,餐饮,支出,28.5,早饭", manager.failedRows[0].rawLine)

        // 恢复存储后直接批量重试第 2 行成功，再单行修正第 3 行转账成功
        store.failOnInsert = false
        val line2Ok = manager.retryFailedRows()
        assertEquals(1, line2Ok.successCount)
        assertEquals(1, manager.failedRows.size)
        assertEquals(3, manager.failedRows.single().lineNo)

        val line3Ok = manager.retryCorrectedRow(
            3,
            "2026-04-01 10:00:00,转账,转账,100.0,转入:家庭账本 每月定投,个人账本,储蓄"
        )
        assertEquals(1, line3Ok.successCount)
        assertTrue(line3Ok.failedErrors.isEmpty())
        assertTrue(manager.failedRows.isEmpty())

        // 空失败列表再次重试返回 0
        val emptyRetry = manager.retryFailedRows()
        assertEquals(0, emptyRetry.successCount)
        assertTrue(emptyRetry.failedErrors.isEmpty())

        assertEquals(2, store.expenses.size)
        val transfer = store.expenses.single { it.type == CsvExpenseParser.TYPE_TRANSFER }
        assertEquals(2L, transfer.toLedgerId)
        assertEquals("每月定投", transfer.note)
        assertEquals("储蓄", transfer.tags)
    }

    @Test
    fun exportAndImportRoundTripPreservesMultilineNotesTagsLedgersAndTransfers() {
        val sourceStore = FakeTransferStore(
            initialLedgers = listOf(1L to "个人账本", 2L to "家庭账本", 3L to "旅行账本")
        )
        val t1 = Date(1712030400000L)
        val t2 = Date(1712034000000L)
        val t3 = Date(1712037600000L)

        val e1 = Expense("餐饮", 18.75, ExpenseRepository.TYPE_EXPENSE, t1, "下午茶,咖啡\n第二杯\"半价\"").apply {
            ledgerId = 3L
            tags = "报销,团建"
        }
        val e2 = Expense("工资", 2500.50, ExpenseRepository.TYPE_INCOME, t2, "发薪").apply {
            ledgerId = 1L
        }
        val e3 = Expense("转账", 500.00, CsvExpenseParser.TYPE_TRANSFER, t3, "生活费").apply {
            ledgerId = 1L
            toLedgerId = 2L
            tags = "家庭,固定"
        }
        sourceStore.expenses.addAll(listOf(e1, e2, e3))

        val exporter = DataTransferManager(null, sourceStore)
        val out = ByteArrayOutputStream()
        val exportedCount = exporter.exportToStream(out, DataTransferManager.SCOPE_ALL_TIME, false)
        assertEquals(3, exportedCount)
        val exportedCsv = out.toString("UTF-8")
        assertTrue(exportedCsv.startsWith("日期,分类,类型,金额,备注,账本,标签"))

        // 导入到仅含默认两个账本的新仓库：应自动创建「旅行账本」并完整还原三笔记录
        val destStore = FakeTransferStore(initialLedgers = listOf(1L to "个人账本", 2L to "家庭账本"))
        val importer = DataTransferManager(null, destStore)
        val importedCount = importer.importFromCsvBytes(out.toByteArray())

        assertEquals(3, importedCount)
        assertTrue(importer.failedRows.isEmpty())
        assertTrue(importer.lastImportErrors.isEmpty())

        val travelLedger = destStore.ledgers.firstOrNull { it.name == "旅行账本" }
        assertNotNull(travelLedger)

        val importedExpense = destStore.expenses[0]
        assertEquals("餐饮", importedExpense.category)
        assertEquals(ExpenseRepository.TYPE_EXPENSE, importedExpense.type)
        assertEquals(1875L, importedExpense.amountCents)
        assertEquals(t1.time / 1000L, importedExpense.date.time / 1000L)
        assertEquals("下午茶,咖啡\n第二杯\"半价\"", importedExpense.note)
        assertEquals(travelLedger!!.id, importedExpense.ledgerId)
        assertEquals("报销,团建", importedExpense.tags)

        val importedIncome = destStore.expenses[1]
        assertEquals(ExpenseRepository.TYPE_INCOME, importedIncome.type)
        assertEquals(250050L, importedIncome.amountCents)
        assertEquals(1L, importedIncome.ledgerId)
        assertEquals("发薪", importedIncome.note)

        val importedTransfer = destStore.expenses[2]
        assertEquals(CsvExpenseParser.TYPE_TRANSFER, importedTransfer.type)
        assertEquals(50000L, importedTransfer.amountCents)
        assertEquals(1L, importedTransfer.ledgerId)
        assertEquals(2L, importedTransfer.toLedgerId)
        assertEquals("生活费", importedTransfer.note)
        assertEquals("家庭,固定", importedTransfer.tags)
    }

    @Test
    fun scopedExportFiltersByLedgerAndTimeScopeAndSkipsNullDates() {
        val store = FakeTransferStore(activeWriteLedgerId = 1L)
        val now = Calendar.getInstance()
        val currentMonthDate = now.time

        val otherMonthSameYear = Calendar.getInstance().apply {
            set(Calendar.YEAR, now.get(Calendar.YEAR))
            set(Calendar.MONTH, if (now.get(Calendar.MONTH) == Calendar.JANUARY) Calendar.FEBRUARY else Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.time

        val previousYearDate = Calendar.getInstance().apply {
            set(Calendar.YEAR, now.get(Calendar.YEAR) - 1)
            set(Calendar.MONTH, Calendar.JUNE)
            set(Calendar.DAY_OF_MONTH, 15)
        }.time

        store.expenses += Expense("餐饮", 10.0, 0, currentMonthDate, "本月本账本").apply { ledgerId = 1L }
        store.expenses += Expense("餐饮", 20.0, 0, currentMonthDate, "本月他账本").apply { ledgerId = 2L }
        store.expenses += Expense("交通", 30.0, 0, otherMonthSameYear, "本年非本月").apply { ledgerId = 1L }
        store.expenses += Expense("购物", 40.0, 0, previousYearDate, "去年").apply { ledgerId = 1L }
        store.expenses += Expense("空日期", 50.0, 0, null, "应跳过").apply { ledgerId = 1L }

        val manager = DataTransferManager(null, store)

        val monthOut = ByteArrayOutputStream()
        assertEquals(1, manager.exportToStream(monthOut, DataTransferManager.SCOPE_CURRENT_MONTH, true))
        val monthCsv = monthOut.toString("UTF-8")
        assertTrue(monthCsv.contains("本月本账本"))
        assertFalse(monthCsv.contains("本月他账本"))
        assertFalse(monthCsv.contains("本年非本月"))

        val yearOut = ByteArrayOutputStream()
        assertEquals(2, manager.exportToStream(yearOut, DataTransferManager.SCOPE_CURRENT_YEAR, true))
        val yearCsv = yearOut.toString("UTF-8")
        assertTrue(yearCsv.contains("本月本账本"))
        assertTrue(yearCsv.contains("本年非本月"))
        assertFalse(yearCsv.contains("去年"))

        val allOut = ByteArrayOutputStream()
        assertEquals(4, manager.exportToStream(allOut, DataTransferManager.SCOPE_ALL_TIME, false))
        assertFalse(allOut.toString("UTF-8").contains("应跳过"))
    }

    @Test
    fun analyzeCsvBytesDetectsDuplicatesOnlyAfterSuccessfulImportAndSupportsGbk() {
        val store = FakeTransferStore()
        val manager = DataTransferManager(null, store)

        val allBadBytes = "日期,分类,类型,金额,备注\n2026-04-01,餐饮,支出,bad,错行\n".toByteArray()
        assertEquals(0, manager.importFromCsvBytes(allBadBytes))
        assertFalse(manager.analyzeCsvBytes(allBadBytes).duplicateFile)

        val mixedGbkBytes = ("日期,分类,类型,金额,备注\n" +
            "2026-04-01,餐饮,支出,12.5,中文午饭\n" +
            "2026-04-02,餐饮,支出,0,无效金额\n").toByteArray(Charset.forName("GBK"))

        val beforeStats = manager.analyzeCsvBytes(mixedGbkBytes)
        assertFalse(beforeStats.duplicateFile)
        assertEquals(2, beforeStats.totalLines)
        assertEquals(1, beforeStats.validCount)
        assertEquals(1, beforeStats.failedCount)
        assertTrue(beforeStats.fileHash.length == 64)

        assertEquals(1, manager.importFromCsvBytes(mixedGbkBytes))
        assertEquals("中文午饭", store.expenses.single().note)

        val afterStats = manager.analyzeCsvBytes(mixedGbkBytes)
        assertTrue(afterStats.duplicateFile)
        assertEquals(beforeStats.fileHash, afterStats.fileHash)
    }

    @Test
    fun invalidRowsMixedBatchAndTransactionFailureLeaveNoOrphanLedgers() {
        val store = FakeTransferStore(initialLedgers = listOf(1L to "个人账本", 2L to "家庭账本"))
        val manager = DataTransferManager(null, store)

        // 1. 全无效输入（包含新账本名的坏金额行 + 无效转账目标行）-> 不得创建任何空账本
        val allInvalidCsv = """
            日期,分类,类型,金额,备注,账本,标签
            2026-04-01 09:00:00,餐饮,支出,bad,坏金额,幽灵账本A,
            2026-04-01 10:00:00,转账,转账,100.0,转入:不存在的目标,幽灵账本B,
        """.trimIndent()
        assertEquals(0, manager.importFromCsvBytes(allInvalidCsv.toByteArray()))
        assertEquals(listOf("个人账本", "家庭账本"), store.ledgers.map { it.name })
        assertTrue(store.expenses.isEmpty())

        // 2. 模拟事务失败：合法行指向新账本，但入库抛异常 -> 事务整体回滚，不得遗留空账本
        val validNewLedgerCsv = """
            日期,分类,类型,金额,备注,账本,标签
            2026-04-01 09:00:00,餐饮,支出,35.0,午饭,事务回滚账本,工作
        """.trimIndent()
        store.failOnInsert = true
        org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            manager.importFromCsvBytes(validNewLedgerCsv.toByteArray())
        }
        assertEquals(listOf("个人账本", "家庭账本"), store.ledgers.map { it.name })
        assertTrue(store.expenses.isEmpty())
        assertFalse(manager.analyzeCsvBytes(validNewLedgerCsv.toByteArray()).duplicateFile)

        // 3. 有效/无效混合：仅为有效并提交的记录创建新账本
        store.failOnInsert = false
        val mixedCsv = """
            日期,分类,类型,金额,备注,账本,标签
            2026-04-01 09:00:00,餐饮,支出,42.0,有效记录,有效新账本,日常
            2026-04-01 10:00:00,转账,转账,88.0,转入:仍不存在的目标,无效转账账本,
        """.trimIndent()
        assertEquals(1, manager.importFromCsvBytes(mixedCsv.toByteArray()))
        assertEquals(listOf("个人账本", "家庭账本", "有效新账本"), store.ledgers.map { it.name })
        val validLedger = store.ledgers.single { it.name == "有效新账本" }
        assertEquals(validLedger.id, store.expenses.single().ledgerId)

        // 4. 修订重试：失败时不创建空账本；修正并成功提交时才原子创建新账本
        store.failOnInsert = true
        val failedRetry = manager.retryCorrectedRow(
            3,
            "2026-04-01 10:00:00,转账,转账,88.0,转入:家庭账本 修正后但入库失败,重试新账本,调拨"
        )
        assertEquals(0, failedRetry.successCount)
        assertEquals(listOf("个人账本", "家庭账本", "有效新账本"), store.ledgers.map { it.name })

        store.failOnInsert = false
        val okRetry = manager.retryFailedRows()
        assertEquals(1, okRetry.successCount)
        assertEquals(listOf("个人账本", "家庭账本", "有效新账本", "重试新账本"), store.ledgers.map { it.name })
        val retryLedger = store.ledgers.single { it.name == "重试新账本" }
        val transfer = store.expenses.single { it.type == CsvExpenseParser.TYPE_TRANSFER }
        assertEquals(retryLedger.id, transfer.ledgerId)
        assertEquals(2L, transfer.toLedgerId)
        assertEquals("修正后但入库失败", transfer.note)
    }

    @Test
    fun forwardTransferReferencesResolveIndependentlyOfRowOrder() {
        val header = "日期,分类,类型,金额,备注,账本,标签"
        val transferRow = "2026-04-01 09:00:00,转账,转账,500.0,转入:旅游账本 预算,个人账本,#旅行"
        val expenseRow = "2026-04-01 12:00:00,交通,支出,120.0,高铁票,旅游账本,#旅行"

        val forwardStore = FakeTransferStore(initialLedgers = listOf(1L to "个人账本"))
        val forwardMgr = DataTransferManager(null, forwardStore)
        assertEquals(2, forwardMgr.importFromCsvBytes("$header\n$transferRow\n$expenseRow".toByteArray()))

        val reverseStore = FakeTransferStore(initialLedgers = listOf(1L to "个人账本"))
        val reverseMgr = DataTransferManager(null, reverseStore)
        assertEquals(2, reverseMgr.importFromCsvBytes("$header\n$expenseRow\n$transferRow".toByteArray()))

        assertEquals(setOf("个人账本", "旅游账本"), forwardStore.ledgers.map { it.name }.toSet())
        assertEquals(setOf("个人账本", "旅游账本"), reverseStore.ledgers.map { it.name }.toSet())
        val fwdTransfer = forwardStore.expenses.single { it.type == CsvExpenseParser.TYPE_TRANSFER }
        val revTransfer = reverseStore.expenses.single { it.type == CsvExpenseParser.TYPE_TRANSFER }
        assertEquals(1L, fwdTransfer.ledgerId)
        assertEquals(1L, revTransfer.ledgerId)
        assertEquals(forwardStore.ledgers.single { it.name == "旅游账本" }.id, fwdTransfer.toLedgerId)
        assertEquals(reverseStore.ledgers.single { it.name == "旅游账本" }.id, revTransfer.toLedgerId)
    }

    @Test
    fun chainedForwardTransfersAndUndeclaredCyclesBehaveConsistently() {
        val header = "日期,分类,类型,金额,备注,账本,标签"
        // 链式转账：新账本A -> 新账本B -> 个人账本（倒序放置）
        val hop1 = "2026-04-02 09:00:00,转账,转账,100.0,转入:新账本B,新账本A,"
        val hop2 = "2026-04-02 10:00:00,转账,转账,100.0,转入:个人账本,新账本B,"
        val chainStore = FakeTransferStore(initialLedgers = listOf(1L to "个人账本"))
        val chainMgr = DataTransferManager(null, chainStore)
        assertEquals(2, chainMgr.importFromCsvBytes("$header\n$hop1\n$hop2".toByteArray()))
        assertEquals(setOf("个人账本", "新账本A", "新账本B"), chainStore.ledgers.map { it.name }.toSet())

        // 无效非转账行不能作为新账本声明来源；纯未锚定环（幽灵A <-> 幽灵B）必须全部拒绝且不建空账本
        val invalidAndCycleCsv = """
            $header
            2026-04-03 09:00:00,转账,转账,50.0,转入:幽灵账本,个人账本,
            2026-04-03 10:00:00,餐饮,支出,bad_amt,坏金额,幽灵账本,
            2026-04-03 11:00:00,转账,转账,30.0,转入:幽灵B,幽灵A,
            2026-04-03 12:00:00,转账,转账,30.0,转入:幽灵A,幽灵B,
        """.trimIndent()
        val rejectStore = FakeTransferStore(initialLedgers = listOf(1L to "个人账本"))
        val rejectMgr = DataTransferManager(null, rejectStore)
        assertEquals(0, rejectMgr.importFromCsvBytes(invalidAndCycleCsv.toByteArray()))
        assertEquals(4, rejectMgr.lastImportErrors.size)
        assertEquals(listOf("个人账本"), rejectStore.ledgers.map { it.name })
        assertTrue(rejectStore.expenses.isEmpty())
    }
}
