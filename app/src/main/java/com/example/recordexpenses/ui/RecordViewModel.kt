package com.example.recordexpenses.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.domain.AnomalyPolicy
import com.example.recordexpenses.domain.CategoryLearningPolicy
import com.example.recordexpenses.domain.MoneyMath
import com.example.recordexpenses.domain.RecordTransactionUseCase
import com.example.recordexpenses.domain.SaveResult
import com.example.recordexpenses.domain.TransactionDraft
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import kotlinx.coroutines.launch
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

    fun loadAccounts(onLoaded: (Long, List<String>) -> Unit, onError: Consumer<Throwable>) {
        launchIo(onError, {
            val id = repository.resolveWriteLedgerId()
            id to repository.getAccountNames(id)
        }) { (id, names) -> onLoaded(id, names) }
    }

    fun loadCategories(
        type: Int,
        onLoaded: Consumer<List<Category>>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val categories = repository.getCategoriesByType(type)
            val recent = repository.recentUsedCategories(
                repository.resolveWriteLedgerId(), type, RECENT_CATEGORY_LIMIT)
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
            val ledgerId = repository.resolveWriteLedgerId()
            val history = repository.recentNoteCategoryPairs(ledgerId, type, HISTORY_LIMIT)
                .map { CategoryLearningPolicy.HistoryEntry(it.note, it.category) }
            CategoryLearningPolicy.recommendCategory(note, history)
        }) { onResult.accept(it) }
    }

    fun loadFrequentNotes(
        type: Int,
        onLoaded: (List<com.example.recordexpenses.domain.NoteSuggestionPolicy.NoteStat>) -> Unit
    ) {
        launchIo(Consumer { error ->
            Log.w("RecordViewModel", "loadFrequentNotes failed", error)
        }, {
            val ledgerId = repository.resolveWriteLedgerId()
            repository.frequentNotes(ledgerId, type, FREQUENT_NOTE_LIMIT).map {
                com.example.recordexpenses.domain.NoteSuggestionPolicy.NoteStat(
                    it.note.orEmpty(),
                    it.category.orEmpty(),
                    it.useCount,
                    it.lastUsedAt
                )
            }
        }) { onLoaded(it) }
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

    /** 即时撤销已保存的账单（PRD §5.1.3.2）：移入 7 天回收站。 */
    fun undoSave(expense: Expense, onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { repository.deleteExpense(expense) }) { onDone.run() }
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

    /** 转账可选的转入账本：当前写入账本之外的全部账本。 */
    fun loadTransferTargets(onLoaded: Consumer<List<com.example.recordexpenses.model.Ledger>>,
                            onError: Consumer<Throwable>) {
        launchIo(onError, {
            val current = repository.resolveWriteLedgerId()
            repository.getAllLedgers().filter { it.getId() != current }
        }) { onLoaded.accept(it) }
    }

    fun saveTransfer(
        toLedgerId: Long,
        amount: Double,
        note: String,
        onResult: Consumer<SaveResult>,
        onError: Consumer<Throwable>
    ) {
        saveTransfer(toLedgerId, amount, Date(), note, "", "", onResult, onError)
    }

    fun saveTransfer(
        toLedgerId: Long,
        amount: Double,
        occurredAt: Date,
        note: String,
        accountName: String = "",
        tags: String = "",
        onResult: Consumer<SaveResult>,
        onError: Consumer<Throwable>,
        expectedLedger: Long? = null
    ) {
        launchIo(onError, {
            val fromLedgerId = repository.resolveWriteLedgerId()
            if (expectedLedger != null && expectedLedger != fromLedgerId) {
                return@launchIo SaveResult.Invalid("账本已切换，请返回原账本重新转账")
            }
            val exactAmount = MoneyMath.roundToCents(amount)
            when {
                exactAmount <= 0 -> SaveResult.Invalid("请补充：金额")
                toLedgerId == fromLedgerId -> SaveResult.Invalid("转入账本不能与当前账本相同")
                else -> {
                    val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                        .format(java.util.Date())
                    val expense = com.example.recordexpenses.model.Expense(
                        fromLedgerId, "转账", exactAmount, TYPE_TRANSFER, occurredAt, note,
                        accountName.trim(), "manual", "confirmed", now, now
                    )
                    expense.setToLedgerId(toLedgerId)
                    expense.setTags(tags.trim())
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
        save(type, amount, categoryName, Date(), note, tags, "", onResult, onError)
    }

    fun save(
        type: Int,
        amount: Double,
        categoryName: String,
        occurredAt: Date,
        note: String,
        tags: String,
        accountName: String = "",
        onResult: Consumer<SaveResult>,
        onError: Consumer<Throwable>,
        expectedLedger: Long? = null
    ) {
        launchIo(onError, {
            val ledgerId = repository.resolveWriteLedgerId()
            if (expectedLedger != null && ledgerId != expectedLedger) {
                return@launchIo SaveResult.Invalid("账本已切换，请返回原账本重新记账")
            }
            val draft = TransactionDraft.manual(
                type, amount, categoryName, occurredAt, note, tags, accountName
            )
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
            val ledgerId = repository.resolveWriteLedgerId()
            val dayRange = ExpenseRepository.createDayRange(Date())
            val windowStart = Calendar.getInstance().apply {
                time = dayRange.start
                add(Calendar.DAY_OF_YEAR, -(AnomalyPolicy.WINDOW_DAYS - 1))
            }
            val todayTotal = repository.sumCategoryAmountInRange(
                ledgerId, ExpenseRepository.TYPE_EXPENSE, categoryName,
                dayRange.start, dayRange.end
            )
            val windowTotal = repository.sumCategoryAmountInRange(
                ledgerId, ExpenseRepository.TYPE_EXPENSE, categoryName,
                windowStart.time, dayRange.end
            )
            val priorAvg = AnomalyPolicy.priorDailyAvg(windowTotal, todayTotal)
            val anomaly = AnomalyPolicy.isAnomaly(todayTotal, windowTotal, AnomalyPolicy.DEFAULT_THRESHOLD)
            AnomalyOutcome(anomaly, todayTotal, priorAvg)
        }) { onResult.accept(it) }
    }

    private companion object {
        const val RECENT_CATEGORY_LIMIT = 8
        const val FREQUENT_NOTE_LIMIT = 120
        const val TYPE_TRANSFER = 2
        const val HISTORY_LIMIT = 200
    }
}
