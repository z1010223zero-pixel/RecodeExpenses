package com.example.recordexpenses

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.ui.DetailsViewModel
import com.example.recordexpenses.ui.details.DetailsScreen
import com.example.recordexpenses.ui.details.ExpenseDetailUi
import com.example.recordexpenses.ui.details.ExpenseEditorState
import com.example.recordexpenses.ui.details.groupDetailsRows
import com.example.recordexpenses.ui.record.formatAmountTextForDisplay
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 明细 tab（Compose 迁移版）：Fragment 壳保留，原 DetailsScreenController 逻辑并入此处。 */
class DetailsFragment : Fragment() {

    private var viewModel: DetailsViewModel? = null
    private var profileStore: ProfileStore? = null

    private var selectedYear by mutableIntStateOf(0)
    private var selectedMonth by mutableIntStateOf(0)
    private var refreshGeneration = 0

    private var income by mutableStateOf(0.0)
    private var expense by mutableStateOf(0.0)
    private var expenses by mutableStateOf<List<Expense>>(emptyList())
    private var amountsHidden by mutableStateOf(false)

    // 弹窗状态
    private var editorState by mutableStateOf<ExpenseEditorState?>(null)
    private var detailState by mutableStateOf<ExpenseDetailUi?>(null)
    private var actionsExpense by mutableStateOf<Expense?>(null)
    private var deleteTarget by mutableStateOf<Expense?>(null)
    private var editorNoteVisible by mutableStateOf(false)

    override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
    ): View {
        val appContainer = (requireActivity().application as RecordExpensesApp).container
        viewModel = ViewModelProvider(requireActivity(), appContainer.viewModelFactory)
                .get(DetailsViewModel::class.java)
        profileStore = ProfileStore(requireContext())
        amountsHidden = profileStore?.isDetailsAmountHidden() ?: false

        val calendar = Calendar.getInstance()
        if (savedInstanceState != null) {
            selectedYear = savedInstanceState.getInt(KEY_SELECTED_YEAR, calendar.get(Calendar.YEAR))
            selectedMonth = savedInstanceState.getInt(KEY_SELECTED_MONTH, calendar.get(Calendar.MONTH))
        } else {
            selectedYear = calendar.get(Calendar.YEAR)
            selectedMonth = calendar.get(Calendar.MONTH)
        }

        return ComposeView(requireContext()).apply {
            setContent {
                RecordExpensesTheme {
                    // 分组计算 O(n)+日期格式化，只在账单列表变化时重算，
                    // 避免任何弹窗开关/金额可见性切换都触发整表重建
                    val groupedRows = androidx.compose.runtime.remember(expenses) {
                        groupDetailsRows(expenses)
                    }
                    DetailsScreen(
                            year = selectedYear,
                            month = selectedMonth,
                            income = income,
                            expense = expense,
                            amountsHidden = amountsHidden,
                            rows = groupedRows,
                            editorState = editorState,
                            detail = detailState,
                            actionsExpense = actionsExpense,
                            deleteTarget = deleteTarget,
                            editorNoteVisible = editorNoteVisible,
                            onSelectMonth = ::showMonthPicker,
                            onToggleVisibility = ::toggleAmountsHidden,
                            onOpenBill = { startActivity(Intent(requireContext(), BillActivity::class.java)) },
                            onOpenCharts = {
                                val openCharts = Intent(requireContext(), NavigationActivity::class.java)
                                openCharts.addFlags(
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                openCharts.putExtra(NavigationActivity.EXTRA_OPEN_TAB_CHARTS, true)
                                startActivity(openCharts)
                            },
                            onOpenRecord = { startActivity(Intent(requireContext(), RecordActivity::class.java)) },
                            onOpenMore = { startActivity(Intent(requireContext(), BillActivity::class.java)) },
                            onItemClick = ::showQuickAmountEditDialog,
                            onItemLongClick = { actionsExpense = it },
                            onSwipePreviousMonth = ::showPreviousMonth,
                            onSwipeNextMonth = ::showNextMonth,
                            onEdgeHint = { previous ->
                                val message = if (previous) "继续上滑查看上个月账单" else "继续下滑查看下个月账单"
                                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                            },
                            onEditorDismiss = { editorState = null },
                            onEditorCategoryClick = { category ->
                                editorState?.categoryName = category.name
                            },
                            onEditorPickTime = ::pickEditorDateTime,
                            onEditorEditNote = { editorNoteVisible = true },
                            onEditorNoteConfirm = { text ->
                                editorState?.note = text
                                editorNoteVisible = false
                            },
                            onEditorNoteDismiss = { editorNoteVisible = false },
                            onEditorDone = ::onEditorDone,
                            onDetailDismiss = { detailState = null },
                            onActionsDismiss = { actionsExpense = null },
                            onActionSelected = { target, index ->
                                actionsExpense = null
                                when (index) {
                                    0 -> showExpenseDetail(target)
                                    1 -> showEditExpenseDialog(target)
                                    2 -> deleteTarget = target
                                }
                            },
                            onDeleteDismiss = { deleteTarget = null },
                            onDeleteConfirm = {
                                val target = deleteTarget
                                deleteTarget = null
                                target?.let(::deleteExpense)
                            }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SELECTED_YEAR, selectedYear)
        outState.putInt(KEY_SELECTED_MONTH, selectedMonth)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        // 代际标记去重：快速连续切月时旧响应直接丢弃，避免旧数据覆盖新月份
        val generation = ++refreshGeneration
        viewModel?.loadMonth(selectedYear, selectedMonth, { overview ->
            if (generation != refreshGeneration) {
                return@loadMonth
            }
            income = overview.income
            expense = overview.expense
            expenses = overview.expenses
        }, { error ->
            Log.e(TAG, "refresh failed", error)
        })
    }

    private fun toggleAmountsHidden() {
        amountsHidden = !amountsHidden
        profileStore?.setDetailsAmountHidden(amountsHidden)
    }

    private fun showMonthPicker() {
        val calendar = Calendar.getInstance()
        DatePickerDialogs.showMonthPicker(
                requireActivity(),
                selectedYear,
                selectedMonth,
                2020,
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                { year, month ->
                    selectedYear = year
                    selectedMonth = month
                    refresh()
                }
        )
    }

    private fun showPreviousMonth() {
        val calendar = Calendar.getInstance()
        calendar.set(selectedYear, selectedMonth, 1)
        calendar.add(Calendar.MONTH, -1)
        selectedYear = calendar.get(Calendar.YEAR)
        selectedMonth = calendar.get(Calendar.MONTH)
        refresh()
    }

    private fun showNextMonth() {
        val calendar = Calendar.getInstance()
        calendar.set(selectedYear, selectedMonth, 1)
        calendar.add(Calendar.MONTH, 1)
        // 只允许浏览到当前月为止，滑向未来月份一律拦截
        // （原实现比较「恰好等于当前月」，导致从上月无法滑回本月、反而能滑进未来空月）
        val targetYear = calendar.get(Calendar.YEAR)
        val targetMonth = calendar.get(Calendar.MONTH)
        val now = Calendar.getInstance()
        val isFutureMonth = targetYear > now.get(Calendar.YEAR)
                || (targetYear == now.get(Calendar.YEAR) && targetMonth > now.get(Calendar.MONTH))
        if (isFutureMonth) {
            return
        }
        selectedYear = targetYear
        selectedMonth = targetMonth
        refresh()
    }

    private fun showEditExpenseDialog(expense: Expense) {
        // 转账记录无分类语义，编辑入口降级为快速金额编辑
        if (expense.type == ExpenseRepository.TYPE_TRANSFER) {
            showQuickAmountEditDialog(expense)
            return
        }
        viewModel?.loadCategories(expense.type, { categories ->
            openEditor(expense, categories, fullEdit = true)
        }, ::onLoadCategoriesFailed)
    }

    private fun showQuickAmountEditDialog(expense: Expense) {
        if (expense.type == ExpenseRepository.TYPE_TRANSFER) {
            openEditor(expense, emptyList(), fullEdit = false)
            return
        }
        viewModel?.loadCategories(expense.type, { categories ->
            openEditor(expense, categories, fullEdit = false)
        }, ::onLoadCategoriesFailed)
    }

    private fun openEditor(expense: Expense, categories: List<com.example.recordexpenses.model.Category>, fullEdit: Boolean) {
        if (!isAdded) {
            return
        }
        if (fullEdit && categories.isEmpty()) {
            Toast.makeText(requireContext(), "当前类型没有可用分类", Toast.LENGTH_SHORT).show()
            return
        }
        editorState = ExpenseEditorState(
                expense = expense,
                categories = categories,
                fullEdit = fullEdit,
                initialCategory = expense.category,
                initialAmount = ExpenseEditorState.normalizeAmountText(expense.amount),
                initialDate = expense.date ?: Date(),
                initialNote = expense.note ?: ""
        )
    }

    private fun onLoadCategoriesFailed(error: Throwable) {
        Log.e(TAG, "loadCategories failed", error)
        if (isAdded) {
            Toast.makeText(requireContext(), "分类加载失败，请重试", Toast.LENGTH_SHORT).show()
        }
    }

    private fun onEditorDone(state: ExpenseEditorState) {
        val amount = try {
            formatAmountTextForDisplay(state.amountText).toDouble()
        } catch (exception: NumberFormatException) {
            null
        }
        if (amount == null) {
            Toast.makeText(requireContext(), "金额格式不正确", Toast.LENGTH_SHORT).show()
            return
        }
        if (amount <= 0.0) {
            Toast.makeText(requireContext(), "金额必须大于 0", Toast.LENGTH_SHORT).show()
            return
        }
        editorState = null
        saveEditedExpense(state.expense, state.categoryName, amount, state.date, state.note)
    }

    private fun pickEditorDateTime() {
        val state = editorState ?: return
        val calendar = Calendar.getInstance()
        calendar.time = state.date
        DatePickerDialog(
                requireActivity(),
                { _, year, month, dayOfMonth ->
                    TimePickerDialog(
                            requireActivity(),
                            { _, hourOfDay, minute ->
                                val picked = Calendar.getInstance().apply {
                                    time = editorState?.date ?: state.date
                                    set(Calendar.YEAR, year)
                                    set(Calendar.MONTH, month)
                                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                    set(Calendar.HOUR_OF_DAY, hourOfDay)
                                    set(Calendar.MINUTE, minute)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }
                                editorState?.date = picked.time
                            },
                            calendar.get(Calendar.HOUR_OF_DAY),
                            calendar.get(Calendar.MINUTE),
                            true
                    ).show()
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun saveEditedExpense(expense: Expense, categoryName: String, amount: Double, date: Date, note: String) {
        val updatedExpense = copyExpense(expense)
        updatedExpense.setCategory(categoryName)
        updatedExpense.setAmount(amount)
        updatedExpense.setDate(date)
        updatedExpense.setNote(note)
        updatedExpense.setUpdatedAt(
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        )
        viewModel?.updateExpense(updatedExpense, {
            if (isAdded) {
                Toast.makeText(requireContext(), "账单已更新", Toast.LENGTH_SHORT).show()
            }
            refresh()
        }, { error ->
            Log.e(TAG, "updateExpense failed", error)
            if (isAdded) {
                Toast.makeText(requireContext(), "账单更新失败，请重试", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun showExpenseDetail(expense: Expense) {
        detailState = ExpenseDetailUi(expense, emptyList())
        viewModel?.loadReceipts(expense.id, { images ->
            if (isAdded) {
                detailState = detailState
                        ?.takeIf { it.expense.id == expense.id }
                        ?.copy(receipts = images)
            }
        }, { error -> Log.e(TAG, "loadReceipts failed", error) })
    }

    private fun deleteExpense(expense: Expense) {
        viewModel?.deleteExpense(expense, {
            if (isAdded) {
                Toast.makeText(requireContext(), "账单已删除", Toast.LENGTH_SHORT).show()
            }
            refresh()
        }, { error ->
            Log.e(TAG, "deleteExpense failed", error)
            if (isAdded) {
                Toast.makeText(requireContext(), "账单删除失败，请重试", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun copyExpense(source: Expense): Expense {
        val copy = Expense(
                source.ledgerId,
                source.category,
                source.amount,
                source.type,
                source.date,
                source.note,
                source.accountName,
                source.source,
                source.status,
                source.createdAt,
                source.updatedAt
        )
        copy.setId(source.id)
        copy.setToLedgerId(source.toLedgerId)
        copy.setTags(source.tags)
        return copy
    }

    companion object {
        private const val TAG = "DetailsScreen"
        private const val KEY_SELECTED_YEAR = "details_selected_year"
        private const val KEY_SELECTED_MONTH = "details_selected_month"
    }
}
