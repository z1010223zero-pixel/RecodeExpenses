package com.example.recordexpenses.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.domain.AnomalyPolicy
import com.example.recordexpenses.domain.RecordTransactionUseCase
import com.example.recordexpenses.domain.SaveResult
import com.example.recordexpenses.domain.TransactionDraft
import com.example.recordexpenses.model.Category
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

    /** 撤销刚保存的一笔：删除走回收站快照链路（PRD §5.1.3.2/§5.1.3.3）。 */
    fun undoSave(expense: com.example.recordexpenses.model.Expense,
                 onDone: Runnable,
                 onError: Consumer<Throwable>) {
        launchIo(onError, { repository.deleteExpense(expense) }) { onDone.run() }
    }

    fun save(
        type: Int,
        amount: Double,
        categoryName: String,
        note: String,
        onResult: Consumer<SaveResult>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val ledgerId = repository.resolveActiveLedgerId()
            val draft = TransactionDraft.manual(type, amount, categoryName, Date(), note)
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
            val priorAvg = (windowTotal - todayTotal) / AnomalyPolicy.WINDOW_DAYS
            val anomaly = AnomalyPolicy.isAnomaly(todayTotal, windowTotal, AnomalyPolicy.DEFAULT_THRESHOLD)
            AnomalyOutcome(anomaly, todayTotal, priorAvg)
        }) { onResult.accept(it) }
    }

    private companion object {
        const val RECENT_CATEGORY_LIMIT = 8
    }
}
