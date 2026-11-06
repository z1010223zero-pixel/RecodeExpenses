package com.example.recordexpenses.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.domain.AnomalyPolicy
import com.example.recordexpenses.domain.CategoryLearningPolicy
import com.example.recordexpenses.domain.RecordTransactionUseCase
import com.example.recordexpenses.domain.SaveResult
import com.example.recordexpenses.domain.TransactionDraft
import com.example.recordexpenses.model.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Date
import java.util.function.Consumer

/** 异常消费检测结果：是否触发 + 当日合计 + 前期日均（通知文案用）。 */
class AnomalyOutcome(
    val anomaly: Boolean,
    val todayTotal: Double,
    val priorDailyAvg: Double
)

class RecordViewModel(
    private val repository: ExpenseRepository,
    private val recordTransaction: RecordTransactionUseCase
) : ViewModel() {

    fun loadCategories(
        type: Int,
        onLoaded: Consumer<List<Category>>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val categories = repository.getCategoriesByType(type)
            val recent = repository.recentUsedCategories(
                repository.resolveActiveLedgerId(), type, RECENT_CATEGORY_LIMIT)
            // 稳定排序：最近用过的前置，其余保持原相对顺序（PRD §5.1.2.2）
            if (recent.isEmpty()) categories else {
                val recentOrder = recent.withIndex().associate { (index, name) -> name to index }
                categories.sortedBy { recentOrder[it.getName()] ?: Int.MAX_VALUE }
            }
        }) { onLoaded.accept(it) }
    }

    /** 自动分类推荐（PRD V1.5）：基于历史「备注-分类」记录给出推荐，无依据回调 null。 */
    fun recommendCategory(note: String?, type: Int, onResult: Consumer<String?>) {
        launchIo(Consumer { error ->
            Log.e("RecordViewModel", "recommendCategory failed", error)
        }, {
            val ledgerId = repository.resolveActiveLedgerId()
            val history = repository.recentNoteCategoryPairs(ledgerId, type, HISTORY_LIMIT)
                .map { CategoryLearningPolicy.HistoryEntry(it.note, it.category) }
            CategoryLearningPolicy.recommendCategory(note, history)
        }) { onResult.accept(it) }
    }

    /** 保存账单票据图片（P5-4）：NonCancellable——记账成功即返回首页，Activity 销毁后仍需完成写入。 */
    fun saveReceipts(expenseId: Long, uris: List<String>, onDone: Runnable, onError: Consumer<Throwable>) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            try {
                repository.saveExpenseImages(expenseId, uris)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onDone.run() }
            } catch (error: Throwable) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onError.accept(error)
                }
            }
        }
    }

    /** 大模型自动记账（P6-2，DraftSource.AI_TEXT）：文本经 chat/completions 解析为草稿。 */
    fun aiDraft(
        endpoint: String,
        model: String,
        apiKey: String,
        userText: String,
        type: Int,
        onResult: Consumer<com.example.recordexpenses.domain.AiEntryPolicy.AiDraft?>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            // 汇总支出与收入全量分类传给大模型，避免在支出 tab 粘贴收入账单时因候选分类缺失而无法匹配
            val expenseNames = repository.getCategoriesByType(ExpenseRepository.TYPE_EXPENSE).map { it.getName() }
            val incomeNames = repository.getCategoriesByType(ExpenseRepository.TYPE_INCOME).map { it.getName() }
            val categoryNames = (expenseNames + incomeNames).distinct()
            val prompt = com.example.recordexpenses.domain.AiEntryPolicy.buildPrompt(userText, categoryNames)
            val response = com.example.recordexpenses.AiChatClient.chatCompletion(
                endpoint, model, apiKey, prompt,
                com.example.recordexpenses.domain.AiEntryPolicy.DEFAULT_TIMEOUT_MILLIS
            )
            val content = com.example.recordexpenses.domain.AiEntryPolicy.extractContent(response)
                ?: throw IllegalStateException("AI 返回内容无法解析")
            val rawDraft = com.example.recordexpenses.domain.AiEntryPolicy.extractDraftFromContent(content, categoryNames)
                ?: return@launchIo null
            // 按解析出的实际收支方向二次校验分类，确保落入对应类型的分类集合
            val targetCategories = if (rawDraft.type == ExpenseRepository.TYPE_INCOME) incomeNames else expenseNames
            com.example.recordexpenses.domain.AiEntryPolicy.normalizeDraft(
                if (rawDraft.type == ExpenseRepository.TYPE_INCOME) "income" else "expense",
                rawDraft.amount,
                rawDraft.category,
                rawDraft.note,
                targetCategories
            )
        }) { onResult.accept(it) }
    }

    /** 转账可选的转入账本：当前活动账本之外的全部账本。 */
    fun loadTransferTargets(onLoaded: Consumer<List<com.example.recordexpenses.model.Ledger>>,
                            onError: Consumer<Throwable>) {
        launchIo(onError, {
            val current = repository.resolveActiveLedgerId()
            repository.getAllLedgers().filter { it.getId() != current }
        }) { onLoaded.accept(it) }
    }

    /**
     * 转账（PRD §2.1/§5.1.4）：type=2 单笔落库，从当前账本转入目标账本，
     * 不计入任何收入/支出统计（现有汇总查询按 type 过滤天然排除）。
     */
    fun saveTransfer(
        toLedgerId: Long,
        amount: Double,
        note: String,
        onResult: Consumer<SaveResult>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val fromLedgerId = repository.resolveActiveLedgerId()
            when {
                amount <= 0 -> SaveResult.Invalid("请补充：金额")
                toLedgerId == fromLedgerId -> SaveResult.Invalid("转入账本不能与当前账本相同")
                else -> {
                    val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                        .format(java.util.Date())
                    val expense = com.example.recordexpenses.model.Expense(
                        fromLedgerId, "转账", amount, TYPE_TRANSFER, Date(), note,
                        "", "manual", "confirmed", now, now
                    )
                    expense.setToLedgerId(toLedgerId)
                    repository.insertExpense(expense)
                    SaveResult.Success(expense)
                }
            }
        }) { onResult.accept(it) }
    }

    fun save(
        type: Int,
        amount: Double,
        categoryName: String,
        note: String,
        tags: String,
        onResult: Consumer<SaveResult>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val ledgerId = repository.resolveActiveLedgerId()
            val draft = TransactionDraft.manual(type, amount, categoryName, Date(), note, tags)
            recordTransaction.execute(draft, ledgerId)
        }) { onResult.accept(it) }
    }

    /**
     * 记账成功后检查该类目当日消费是否异常（PRD §5.4）。
     * 检测失败只打日志，不影响记账主流程。
     */
    fun checkAnomaly(categoryName: String, onResult: Consumer<AnomalyOutcome>) {
        launchIo(Consumer { error ->
            Log.e("RecordViewModel", "checkAnomaly failed", error)
        }, {
            val ledgerId = repository.resolveActiveLedgerId()
            val dayStart = (Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            })
            val dayEnd = (dayStart.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            val windowStart = (dayStart.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -(AnomalyPolicy.WINDOW_DAYS - 1))
            }
            val todayTotal = repository.sumCategoryAmountInRange(
                ledgerId, ExpenseRepository.TYPE_EXPENSE, categoryName,
                dayStart.time, dayEnd.time
            )
            val windowTotal = repository.sumCategoryAmountInRange(
                ledgerId, ExpenseRepository.TYPE_EXPENSE, categoryName,
                windowStart.time, dayEnd.time
            )
            // 与策略判定共用同一日均口径，避免两处实现漂移
            val priorAvg = AnomalyPolicy.priorDailyAvg(windowTotal, todayTotal)
            val anomaly = AnomalyPolicy.isAnomaly(todayTotal, windowTotal, AnomalyPolicy.DEFAULT_THRESHOLD)
            AnomalyOutcome(anomaly, todayTotal, priorAvg)
        }) { onResult.accept(it) }
    }

    private companion object {
        const val RECENT_CATEGORY_LIMIT = 8
        const val TYPE_TRANSFER = 2
        const val HISTORY_LIMIT = 200
    }
}
