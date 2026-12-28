package com.example.recordexpenses.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回归测试（Issue #34 及复验补充）：
 * 1. 重选当前收支类型（支出→支出 / 收入→收入 / 转账→转账）为严格 no-op，所有草稿字段含账户与日期保持不变；
 * 2. 切换不同类型时按类型独立保存与恢复金额、备注、分类、标签、附件、账户、日期，不跨类型串联；
 * 3. 暂存其他类型脏草稿后保存当前类型并退出，必须拦截静默丢弃并支持切回恢复或明确放弃；
 * 4. 脏草稿判定覆盖金额/备注/标签/票据以及干净零值；
 * 5. 旋转持久化 v2 编解码对账户、日期、换行、冒号、Emoji 等特殊字符 100% 无损。
 */
class RecordDraftPolicyTest {

    @Test
    fun reselectingSameTypeIsStrictNoOpAndPreservesAllDraftFieldsIncludingAccountAndDate() {
        val dateA = 1_766_900_000_000L
        val expenseDraft = RecordDraftPolicy.TypeDraft(
            amountText = "18.50",
            noteText = "午餐",
            tagsText = "工作日,报销",
            receiptUris = listOf("file:///receipts/lunch_1.jpg"),
            categoryName = "餐饮",
            categoryLabel = "餐饮",
            targetLedgerId = -1L,
            panelVisible = true,
            accountIndex = 3,
            dateMillis = dateA
        )

        val result = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_EXPENSE,
            targetType = RecordDraftPolicy.TYPE_EXPENSE,
            currentDraft = expenseDraft,
            storedDrafts = emptyMap(),
            transferDefaultLabel = "选择转入账本",
            defaultDateMillis = dateA + 60_000L
        )

        assertFalse("同类型重选必须是 no-op", result.changed)
        assertEquals(RecordDraftPolicy.TYPE_EXPENSE, result.activeType)
        assertEquals(expenseDraft, result.activeDraft)
        assertTrue(result.storedDrafts.isEmpty())
    }

    @Test
    fun reselectingSameIncomeOrTransferTypeAlsoNoOp() {
        val transferDraft = RecordDraftPolicy.TypeDraft(
            amountText = "500",
            noteText = "还信用卡",
            tagsText = "月度还款",
            receiptUris = emptyList(),
            categoryName = null,
            categoryLabel = "转入：家庭账本",
            targetLedgerId = 42L,
            panelVisible = true,
            accountIndex = 2,
            dateMillis = 1_766_910_000_000L
        )

        val result = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_TRANSFER,
            targetType = RecordDraftPolicy.TYPE_TRANSFER,
            currentDraft = transferDraft,
            storedDrafts = emptyMap(),
            transferDefaultLabel = "选择转入账本"
        )

        assertFalse(result.changed)
        assertEquals(transferDraft, result.activeDraft)
    }

    @Test
    fun switchingAcrossTypesIsolatesAccountDateTagsAndReceiptsVerbatim() {
        val dateA = 1_766_880_000_000L // 日期 A
        val dateB = 1_766_966_400_000L // 日期 B
        val defaultNow = 1_766_920_000_000L

        // 1) 支出：¥18.50 / 现金(3) / 日期 A + 标签与票据
        val expenseDraft = RecordDraftPolicy.TypeDraft(
            amountText = "18.50",
            noteText = "午餐",
            tagsText = "工作日,报销",
            receiptUris = listOf("file:///receipts/lunch.jpg"),
            categoryName = "餐饮",
            categoryLabel = "餐饮",
            panelVisible = true,
            accountIndex = 3, // 现金
            dateMillis = dateA
        )

        // 2) 支出 -> 收入：收入草稿干净，不带入支出的标签/票据/账户/日期
        val toIncome = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_EXPENSE,
            targetType = RecordDraftPolicy.TYPE_INCOME,
            currentDraft = expenseDraft,
            storedDrafts = emptyMap(),
            transferDefaultLabel = "选择转入账本",
            defaultDateMillis = defaultNow
        )
        assertTrue(toIncome.changed)
        assertEquals(RecordDraftPolicy.TYPE_INCOME, toIncome.activeType)
        assertEquals("0", toIncome.activeDraft.amountText)
        assertEquals("", toIncome.activeDraft.noteText)
        assertEquals("", toIncome.activeDraft.tagsText)
        assertTrue(toIncome.activeDraft.receiptUris.isEmpty())
        assertNull(toIncome.activeDraft.categoryName)
        assertEquals(0, toIncome.activeDraft.accountIndex)
        assertEquals(defaultNow, toIncome.activeDraft.dateMillis)
        assertEquals(expenseDraft, toIncome.storedDrafts[RecordDraftPolicy.TYPE_EXPENSE])

        // 3) 收入填写：¥1200 / 银行卡(2) / 日期 B
        val incomeDraft = RecordDraftPolicy.TypeDraft(
            amountText = "1200",
            noteText = "稿费",
            tagsText = "副业",
            receiptUris = listOf("file:///receipts/invoice.png"),
            categoryName = "兼职",
            categoryLabel = "兼职",
            panelVisible = true,
            accountIndex = 2, // 银行卡
            dateMillis = dateB
        )

        // 4) 收入 -> 返回支出：金额、标签、附件、账户、日期逐项等于原支出草稿
        val backToExpense = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_INCOME,
            targetType = RecordDraftPolicy.TYPE_EXPENSE,
            currentDraft = incomeDraft,
            storedDrafts = toIncome.storedDrafts,
            transferDefaultLabel = "选择转入账本",
            defaultDateMillis = defaultNow
        )
        assertTrue(backToExpense.changed)
        assertEquals(RecordDraftPolicy.TYPE_EXPENSE, backToExpense.activeType)
        assertEquals("18.50", backToExpense.activeDraft.amountText)
        assertEquals("工作日,报销", backToExpense.activeDraft.tagsText)
        assertEquals(listOf("file:///receipts/lunch.jpg"), backToExpense.activeDraft.receiptUris)
        assertEquals(3, backToExpense.activeDraft.accountIndex)
        assertEquals(dateA, backToExpense.activeDraft.dateMillis)
        assertEquals(expenseDraft, backToExpense.activeDraft)

        // 5) 支出 -> 回到收入：原收入草稿的银行卡与日期 B 同样完整保留
        val backToIncome = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_EXPENSE,
            targetType = RecordDraftPolicy.TYPE_INCOME,
            currentDraft = backToExpense.activeDraft,
            storedDrafts = backToExpense.storedDrafts,
            transferDefaultLabel = "选择转入账本",
            defaultDateMillis = defaultNow
        )
        assertEquals(incomeDraft, backToIncome.activeDraft)
        assertEquals(2, backToIncome.activeDraft.accountIndex)
        assertEquals(dateB, backToIncome.activeDraft.dateMillis)
    }

    @Test
    fun saveAndExitPromptsWhenAnotherTypeHasUnsavedDirtyDraft() {
        val dirtyExpense = RecordDraftPolicy.TypeDraft(
            amountText = "18.50",
            noteText = "午餐",
            accountIndex = 3,
            dateMillis = 1_766_880_000_000L
        )
        val stored = mapOf(
            RecordDraftPolicy.TYPE_EXPENSE to dirtyExpense,
            RecordDraftPolicy.TYPE_INCOME to RecordDraftPolicy.TypeDraft(amountText = "1200")
        )

        // 保存收入并退出时，暂存的支出草稿不可静默丢失
        val outcome = RecordDraftPolicy.evaluateSaveAndExit(
            savedType = RecordDraftPolicy.TYPE_INCOME,
            storedDrafts = stored
        )
        assertTrue(outcome is RecordDraftPolicy.SaveExitOutcome.PromptOtherDirtyDraft)
        val prompt = outcome as RecordDraftPolicy.SaveExitOutcome.PromptOtherDirtyDraft
        assertEquals(RecordDraftPolicy.TYPE_EXPENSE, prompt.otherType)
        assertFalse(prompt.remainingStoredDrafts.containsKey(RecordDraftPolicy.TYPE_INCOME))
        assertEquals(dirtyExpense, prompt.remainingStoredDrafts[RecordDraftPolicy.TYPE_EXPENSE])

        // 若用户选择切回继续编辑支出，支出草稿完整恢复
        val switched = RecordDraftPolicy.switchType(
            currentType = RecordDraftPolicy.TYPE_INCOME,
            targetType = prompt.otherType,
            currentDraft = RecordDraftPolicy.emptyDraft(RecordDraftPolicy.TYPE_INCOME),
            storedDrafts = prompt.remainingStoredDrafts,
            preserveCurrentDraft = false,
            restoreTargetDraft = true
        )
        assertEquals(RecordDraftPolicy.TYPE_EXPENSE, switched.activeType)
        assertEquals(dirtyExpense, switched.activeDraft)

        // 若无其他脏草稿，则直接退出
        val cleanExit = RecordDraftPolicy.evaluateSaveAndExit(
            savedType = RecordDraftPolicy.TYPE_EXPENSE,
            storedDrafts = mapOf(RecordDraftPolicy.TYPE_INCOME to RecordDraftPolicy.TypeDraft())
        )
        assertEquals(RecordDraftPolicy.SaveExitOutcome.ExitImmediately, cleanExit)
    }

    @Test
    fun dirtyDetectionHandlesAmountsNotesTagsReceiptsAndCleanStates() {
        val clean = RecordDraftPolicy.TypeDraft()
        assertFalse(RecordDraftPolicy.isDirty(clean))
        assertFalse(RecordDraftPolicy.isDirty(clean.copy(amountText = "0.")))
        assertFalse(RecordDraftPolicy.isDirty(clean.copy(amountText = "0.00")))
        assertFalse(RecordDraftPolicy.isDirty(clean.copy(amountText = "")))
        assertFalse(RecordDraftPolicy.isDirty(clean.copy(noteText = "   ", tagsText = "  ")))

        assertTrue(RecordDraftPolicy.isDirty(clean.copy(amountText = "18.50")))
        assertTrue(RecordDraftPolicy.isDirty(clean.copy(amountText = "0.01")))
        assertTrue(RecordDraftPolicy.isDirty(clean.copy(noteText = "午餐")))
        assertTrue(RecordDraftPolicy.isDirty(clean.copy(tagsText = "报销")))
        assertTrue(RecordDraftPolicy.isDirty(clean.copy(receiptUris = listOf("content://img/1"))))

        val storedWithDirtyExpense = mapOf(
            RecordDraftPolicy.TYPE_EXPENSE to clean.copy(amountText = "25")
        )
        assertTrue(
            RecordDraftPolicy.hasAnyDirtyDraft(
                currentType = RecordDraftPolicy.TYPE_INCOME,
                currentDraft = clean,
                storedDrafts = storedWithDirtyExpense
            )
        )
        assertFalse(
            RecordDraftPolicy.hasAnyDirtyDraft(
                currentType = RecordDraftPolicy.TYPE_INCOME,
                currentDraft = clean,
                storedDrafts = mapOf(RecordDraftPolicy.TYPE_EXPENSE to clean)
            )
        )
    }

    @Test
    fun encodeAndDecodeDraftStoreRoundTripsAccountAndDateLosslesslyForRotation() {
        val original = mapOf(
            RecordDraftPolicy.TYPE_EXPENSE to RecordDraftPolicy.TypeDraft(
                amountText = "18.50",
                noteText = "午餐:拉面\n加蛋 🍜",
                tagsText = "报销:差旅,食堂",
                receiptUris = listOf("file:///a:b/1.jpg", "file:///c/2.png"),
                categoryName = "餐饮",
                categoryLabel = "餐饮",
                targetLedgerId = -1L,
                panelVisible = true,
                accountIndex = 3,
                dateMillis = 1_766_880_000_000L
            ),
            RecordDraftPolicy.TYPE_TRANSFER to RecordDraftPolicy.TypeDraft(
                amountText = "300",
                noteText = "",
                tagsText = "",
                receiptUris = emptyList(),
                categoryName = null,
                categoryLabel = "转入：储蓄卡",
                targetLedgerId = 7L,
                panelVisible = true,
                accountIndex = 2,
                dateMillis = 1_766_966_400_000L
            )
        )

        val encoded = RecordDraftPolicy.encodeDraftStore(original)
        val decoded = RecordDraftPolicy.decodeDraftStore(encoded)
        assertEquals(original, decoded)
        assertTrue(RecordDraftPolicy.decodeDraftStore("").isEmpty())
        assertTrue(RecordDraftPolicy.decodeDraftStore(null).isEmpty())
        assertTrue(RecordDraftPolicy.decodeDraftStore("corrupted:data").isEmpty())
    }

    @Test
    fun outOfOrderCategoryLoadsPreserveSelectedCategoryAcrossRapidTypeSwitches() {
        val expenseCategories = listOf("餐饮", "交通", "购物")
        val incomeCategories = listOf("工资", "兼职", "理财")
        val coordinator = RecordDraftPolicy.CategoryLoadCoordinator()

        var currentType = RecordDraftPolicy.TYPE_EXPENSE
        var draftStore = emptyMap<Int, RecordDraftPolicy.TypeDraft>()
        var categories = expenseCategories
        var selectedCategory: String? = "餐饮"
        var selectedLabel = "餐饮"
        var pendingCategoryName: String? = null
        var amountText = "28.50"

        fun switchFormType(targetType: Int): RecordDraftPolicy.CategoryLoadRequest? {
            val currentDraft = RecordDraftPolicy.TypeDraft(
                amountText = amountText,
                categoryName = selectedCategory ?: pendingCategoryName,
                categoryLabel = selectedLabel,
                panelVisible = true
            )
            val result = RecordDraftPolicy.switchType(
                currentType = currentType,
                targetType = targetType,
                currentDraft = currentDraft,
                storedDrafts = draftStore,
                transferDefaultLabel = "选择转入账本"
            )
            if (!result.changed) return null
            draftStore = result.storedDrafts
            currentType = result.activeType
            amountText = result.activeDraft.amountText
            selectedCategory = null
            selectedLabel = result.activeDraft.categoryLabel
            pendingCategoryName = result.activeDraft.categoryName
            return if (targetType == RecordDraftPolicy.TYPE_TRANSFER) {
                coordinator.invalidate()
                null
            } else {
                coordinator.nextRequest(currentType)
            }
        }

        fun deliver(req: RecordDraftPolicy.CategoryLoadRequest, loaded: List<String>): Boolean {
            val outcome = coordinator.onLoaded(
                request = req,
                activeType = currentType,
                loaded = loaded,
                currentCategories = categories,
                currentSelected = selectedCategory,
                currentLabel = selectedLabel,
                pendingCategoryName = pendingCategoryName,
                nameOf = { it }
            )
            if (!outcome.applied) return false
            categories = outcome.categories
            selectedCategory = outcome.selectedCategory
            selectedLabel = outcome.selectedCategoryLabel
            pendingCategoryName = outcome.pendingCategoryName
            return true
        }

        // 场景 1：支出(餐饮) → 收入(查询1未返回) → 快速切回支出(查询2)
        // 查询1(收入列表)迟到但早于查询2到达：必须被忽略且保留 pendingCategoryName="餐饮"
        val reqIncome1 = requireNotNull(switchFormType(RecordDraftPolicy.TYPE_INCOME))
        val reqExpense2 = requireNotNull(switchFormType(RecordDraftPolicy.TYPE_EXPENSE))
        assertEquals("餐饮", pendingCategoryName)

        assertFalse("过期的收入列表回调必须被丢弃", deliver(reqIncome1, incomeCategories))
        assertEquals("丢弃过期回调后待恢复分类名不可被清空", "餐饮", pendingCategoryName)
        assertNull(selectedCategory)

        assertTrue("最新支出列表到达后应恢复原分类", deliver(reqExpense2, expenseCategories))
        assertEquals("餐饮", selectedCategory)
        assertEquals("餐饮", selectedLabel)
        assertNull(pendingCategoryName)
        assertEquals(expenseCategories, categories)

        // 场景 2：切到收入选「兼职」→ 快速切到支出(查询3) → 立刻切回收入(查询4)
        // 查询4(收入)先完成，查询3(支出)后迟到：不得覆盖已恢复的「兼职」或列表
        val reqIncomeSetup = requireNotNull(switchFormType(RecordDraftPolicy.TYPE_INCOME))
        assertTrue(deliver(reqIncomeSetup, incomeCategories))
        selectedCategory = "兼职"
        selectedLabel = "兼职"
        amountText = "1200"

        val reqExpense3 = requireNotNull(switchFormType(RecordDraftPolicy.TYPE_EXPENSE))
        val reqIncome4 = requireNotNull(switchFormType(RecordDraftPolicy.TYPE_INCOME))

        assertTrue(deliver(reqIncome4, incomeCategories))
        assertEquals("兼职", selectedCategory)
        assertEquals(incomeCategories, categories)

        assertFalse("迟到的支出列表回调不得覆盖当前收入分类", deliver(reqExpense3, expenseCategories))
        assertEquals("兼职", selectedCategory)
        assertEquals("兼职", selectedLabel)
        assertEquals(incomeCategories, categories)

        // 场景 3：切到转账会作废未完成的分类查询，迟到回调不得污染状态
        val reqExpense5 = requireNotNull(switchFormType(RecordDraftPolicy.TYPE_EXPENSE))
        assertNull(switchFormType(RecordDraftPolicy.TYPE_TRANSFER))
        assertFalse(deliver(reqExpense5, expenseCategories))
        assertEquals(RecordDraftPolicy.TYPE_TRANSFER, currentType)
        assertNull(selectedCategory)
    }

    @Test
    fun rotationWhileCategoryOrTransferQueryPendingPreservesSelectionForSave() {
        val expenseCategories = listOf(
            com.example.recordexpenses.model.Category("餐饮", RecordDraftPolicy.TYPE_EXPENSE, 0),
            com.example.recordexpenses.model.Category("交通", RecordDraftPolicy.TYPE_EXPENSE, 0)
        )
        // 1) 分类路径：切回支出后查询挂起（selected=null, pending="餐饮"），此时旋转保存实例状态
        val savedCategoryForBundle = RecordDraftPolicy.effectiveCategoryNameForInstanceState(
            selectedName = null,
            pendingName = "餐饮"
        )
        assertEquals("餐饮", savedCategoryForBundle)

        // 重建后使用 Bundle 恢复 pendingSelectedCategoryName，并重新发起查询
        val recreatedCoordinator = RecordDraftPolicy.CategoryLoadCoordinator()
        val req = recreatedCoordinator.nextRequest(RecordDraftPolicy.TYPE_EXPENSE)
        val outcome = recreatedCoordinator.onLoaded(
            request = req,
            activeType = RecordDraftPolicy.TYPE_EXPENSE,
            loaded = expenseCategories,
            currentCategories = emptyList(),
            currentSelected = null,
            currentLabel = "餐饮",
            pendingCategoryName = savedCategoryForBundle,
            nameOf = { it.name }
        )
        assertTrue(outcome.applied)
        assertEquals("餐饮", outcome.selectedCategory?.name)
        assertEquals("餐饮", outcome.selectedCategoryLabel)
        assertNull(outcome.pendingCategoryName)
        assertTrue(
            RecordDraftPolicy.isCategoryOwnedByActiveType(
                categoryType = outcome.selectedCategory!!.type,
                categoryName = outcome.selectedCategory!!.name,
                activeType = RecordDraftPolicy.TYPE_EXPENSE,
                loadedNames = outcome.categories.map { it.name }
            )
        )

        // 2) 转账目标路径：切回转账后查询挂起（selectedTargetLedger=null, pendingTargetLedgerId=7L），此时旋转
        val savedTargetLedgerId = RecordDraftPolicy.effectiveTargetLedgerIdForInstanceState(
            selectedId = null,
            pendingId = 7L
        )
        assertEquals(7L, savedTargetLedgerId)
        val targets = listOf(
            com.example.recordexpenses.model.Ledger("家庭账本", 0, "2026-01-01", "2026-01-01").apply { id = 2L },
            com.example.recordexpenses.model.Ledger("储蓄卡", 0, "2026-01-01", "2026-01-01").apply { id = 7L }
        )
        val restoredTarget = targets.firstOrNull { it.id == savedTargetLedgerId }
        assertEquals(7L, restoredTarget?.id)
        assertEquals("储蓄卡", restoredTarget?.name)
    }

    @Test
    fun staleListClearedDuringTypeSwitchAndOwnershipValidatedOnLoadAndSave() {
        val staleExpense = com.example.recordexpenses.model.Category("餐饮", RecordDraftPolicy.TYPE_EXPENSE, 0)
        val incomeCategories = listOf(
            com.example.recordexpenses.model.Category("工资", RecordDraftPolicy.TYPE_INCOME, 0),
            com.example.recordexpenses.model.Category("兼职", RecordDraftPolicy.TYPE_INCOME, 0)
        )

        // 1) 切换到收入后，在收入列表尚未到达（列表已清空）期间，旧支出分类不可被点击选中，也不可直接保存
        assertFalse(
            RecordDraftPolicy.isCategoryOwnedByActiveType(
                categoryType = staleExpense.type,
                categoryName = staleExpense.name,
                activeType = RecordDraftPolicy.TYPE_INCOME,
                loadedNames = emptyList()
            )
        )

        // 2) 即便无 pending 时内存残留旧类型选中项，最新收入列表到达后也必须校验归属并剔除旧选项与旧标签
        val coordinator = RecordDraftPolicy.CategoryLoadCoordinator()
        val reqIncome = coordinator.nextRequest(RecordDraftPolicy.TYPE_INCOME)
        val sanitized = coordinator.onLoaded(
            request = reqIncome,
            activeType = RecordDraftPolicy.TYPE_INCOME,
            loaded = incomeCategories,
            currentCategories = emptyList(),
            currentSelected = staleExpense,
            currentLabel = staleExpense.name,
            pendingCategoryName = null,
            nameOf = { it.name }
        )
        assertTrue(sanitized.applied)
        assertNull("旧类型分类不得保留在收入表单中", sanitized.selectedCategory)
        assertEquals("", sanitized.selectedCategoryLabel)
        assertEquals(incomeCategories, sanitized.categories)

        // 3) 保存前校验拒绝跨类型分类，重新选择合法收入分类后允许保存
        assertFalse(
            RecordDraftPolicy.isCategoryOwnedByActiveType(
                categoryType = staleExpense.type,
                categoryName = staleExpense.name,
                activeType = RecordDraftPolicy.TYPE_INCOME,
                loadedNames = sanitized.categories.map { it.name }
            )
        )
        val validIncome = incomeCategories[1]
        assertTrue(
            RecordDraftPolicy.isCategoryOwnedByActiveType(
                categoryType = validIncome.type,
                categoryName = validIncome.name,
                activeType = RecordDraftPolicy.TYPE_INCOME,
                loadedNames = sanitized.categories.map { it.name }
            )
        )
    }
}
