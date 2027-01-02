package com.example.recordexpenses

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.domain.NoteSuggestionPolicy
import com.example.recordexpenses.ui.DetailsViewModel
import com.example.recordexpenses.ui.common.DateTimePickerSheet
import com.example.recordexpenses.ui.common.MonthPickerSheet
import com.example.recordexpenses.ui.details.DetailsScreen
import com.example.recordexpenses.ui.details.ExpenseDetailUi
import com.example.recordexpenses.ui.details.ExpenseEditorState

import com.example.recordexpenses.ui.record.formatAmountTextForDisplay
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import com.example.recordexpenses.widget.QuickRecordWidgetProvider
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 明细 tab（Compose 迁移版）：支持月度预算进度监控、一键切换账本/全账本汇总、实时搜索过滤、标签与支付账户编辑。 */
class DetailsFragment : Fragment() {

    private var viewModel: DetailsViewModel? = null
    private var profileStore: ProfileStore? = null

    private var selectedYear by mutableIntStateOf(0)
    private val billLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data ?: return@registerForActivityResult
        if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
        val month = data.getIntExtra(BillActivity.MONTH, -1)
        if (month !in 0..11) return@registerForActivityResult
        selectedYear = data.getIntExtra(BillActivity.YEAR, selectedYear)
        selectedMonth = month
        refresh()
    }
    private var selectedMonth by mutableIntStateOf(0)

    internal fun chartMonthOffset(): Int {
        val now = Calendar.getInstance()
        return ((selectedYear - now[Calendar.YEAR]) * 12 + selectedMonth - now[Calendar.MONTH])
            .coerceAtMost(0)
    }
    private var refreshGeneration = 0

    private var income by mutableStateOf(0.0)
    private var expense by mutableStateOf(0.0)
    private var monthlyBudget by mutableStateOf(0.0)
    private var expenses by mutableStateOf<List<Expense>>(emptyList())
    private var amountsHidden by mutableStateOf(false)
    private var activeLedgerId by mutableLongStateOf(1L)
    private var activeLedgerName by mutableStateOf("个人账本")
    private var ledgers by mutableStateOf<List<Ledger>>(emptyList())

    // 搜索与弹窗状态
    private var searchVisible by mutableStateOf(false)
    private var searchKeyword by mutableStateOf("")
    private var allLedgerExpenses by mutableStateOf<List<Expense>?>(null)
    private var searchGeneration by mutableStateOf(0)
    private var searchRequest = 0
    private var searchFailed by mutableStateOf(false)
    private var ledgerPickerVisible by mutableStateOf(false)
    private var monthPickerVisible by mutableStateOf(false)
    private var editorDateTimePickerVisible by mutableStateOf(false)
    private var budgetDialogVisible by mutableStateOf(false)
    private var editorState by mutableStateOf<ExpenseEditorState?>(null)
    private var editorNoteStats by mutableStateOf<List<NoteSuggestionPolicy.NoteStat>>(emptyList())
    private var hiddenNotes by mutableStateOf<Set<String>>(emptySet())
    private var detailState by mutableStateOf<ExpenseDetailUi?>(null)
    private var actionsExpense by mutableStateOf<Expense?>(null)
    private var deleteTarget by mutableStateOf<Expense?>(null)
    private var editorNoteVisible by mutableStateOf(false)
    private var editorTagsVisible by mutableStateOf(false)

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
        hiddenNotes = profileStore?.getHiddenNoteSuggestions() ?: emptySet()

        val calendar = Calendar.getInstance()
        if (savedInstanceState != null) {
            selectedYear = savedInstanceState.getInt(KEY_SELECTED_YEAR, calendar.get(Calendar.YEAR))
            selectedMonth = savedInstanceState.getInt(KEY_SELECTED_MONTH, calendar.get(Calendar.MONTH))
            searchVisible = savedInstanceState.getBoolean(KEY_SEARCH_VISIBLE, false)
            searchKeyword = savedInstanceState.getString(KEY_SEARCH_KEYWORD, "") ?: ""
        } else {
            selectedYear = calendar.get(Calendar.YEAR)
            selectedMonth = calendar.get(Calendar.MONTH)
        }

        return ComposeView(requireContext()).apply {
            setContent {
                RecordExpensesTheme {
                    val searching = searchKeyword.isNotBlank()
                    androidx.compose.runtime.LaunchedEffect(searching, searchGeneration) {
                        if (searching && allLedgerExpenses == null) {
                            val generation = searchGeneration
                            val request = ++searchRequest
                            searchFailed = false
                            viewModel?.loadAllExpenses(activeLedgerId, { list ->
                                if (generation == searchGeneration && request == searchRequest) allLedgerExpenses = list
                            }, {
                                if (generation == searchGeneration && request == searchRequest) searchFailed = true
                            })
                        }
                    }
                    val filteredExpenses = androidx.compose.runtime.remember(expenses, allLedgerExpenses, searchKeyword) {
                        val kw = searchKeyword.trim().lowercase(Locale.getDefault())
                        if (kw.isEmpty()) {
                            expenses
                        } else {
                            val source = allLedgerExpenses.orEmpty()
                            source.filter { item ->
                                val group = com.example.recordexpenses.domain.CategoryHierarchy.groupOf(
                                    item.category, item.type
                                )
                                item.category?.lowercase(Locale.getDefault())?.contains(kw) == true ||
                                    group.lowercase(Locale.getDefault()).contains(kw) ||
                                    item.note?.lowercase(Locale.getDefault())?.contains(kw) == true ||
                                    item.tags?.lowercase(Locale.getDefault())?.contains(kw) == true ||
                                    item.accountName?.lowercase(Locale.getDefault())?.contains(kw) == true ||
                                    String.format(Locale.US, "%.2f", item.amount).contains(kw)
                            }
                        }
                    }
                    val editorNoteSuggestions = androidx.compose.runtime.remember(
                        editorState, editorState?.categoryName, editorState?.note, editorNoteStats, hiddenNotes
                    ) {
                        val current = editorState ?: return@remember emptyList()
                        NoteSuggestionPolicy.suggest(
                            stats = editorNoteStats,
                            selectedCategory = if (current.expense.type == ExpenseRepository.TYPE_TRANSFER) null else current.categoryName,
                            query = current.note,
                            hiddenNotes = hiddenNotes
                        )
                    }
                    DetailsScreen(
                            year = selectedYear,
                            month = selectedMonth,
                            income = income,
                            expense = expense,
                            monthlyBudget = monthlyBudget,
                            amountsHidden = amountsHidden,
                            activeLedgerId = activeLedgerId,
                            activeLedgerName = activeLedgerName,
                            ledgers = ledgers,
                            ledgerPickerVisible = ledgerPickerVisible,
                            budgetDialogVisible = budgetDialogVisible,
                            searchVisible = searchVisible,
                            searchKeyword = searchKeyword,
                            entries = filteredExpenses,
                            searchPending = searching && allLedgerExpenses == null,
                            searchFailed = searchFailed,
                            retrySearch = { searchGeneration++ },
                            editorState = editorState,
                            detail = detailState,
                            actionsExpense = actionsExpense,
                            deleteTarget = deleteTarget,
                            editorNoteVisible = editorNoteVisible,
                            editorNoteSuggestions = editorNoteSuggestions,
                            editorTagsVisible = editorTagsVisible,
                            onSelectMonth = { monthPickerVisible = true },
                            onOpenLedgerPicker = { ledgerPickerVisible = true },
                            onDismissLedgerPicker = { ledgerPickerVisible = false },
                            onSwitchLedger = ::switchLedger,
                            onOpenLedgerManage = {
                                ledgerPickerVisible = false
                                startActivity(Intent(requireContext(), LedgerManagementActivity::class.java))
                            },
                            onOpenBudgetDialog = { budgetDialogVisible = true },
                            onDismissBudgetDialog = { budgetDialogVisible = false },
                            onSaveBudget = ::saveMonthlyBudget,
                            onToggleVisibility = ::toggleAmountsHidden,
                            onOpenBill = {
                                billLauncher.launch(Intent(requireContext(), BillActivity::class.java)
                                    .putExtra(BillActivity.YEAR, selectedYear))
                            },
                            onOpenCharts = {
                                val openCharts = Intent(requireContext(), NavigationActivity::class.java)
                                openCharts.addFlags(
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                openCharts.putExtra(NavigationActivity.EXTRA_OPEN_TAB_CHARTS, true)
                                startActivity(openCharts)
                            },
                            onOpenRecord = { startActivity(Intent(requireContext(), RecordActivity::class.java)) },
                            onRecordDate = { time ->
                                startActivity(RecordActivity.datedIntent(requireContext(), time, activeLedgerId))
                            },
                            onToggleSearch = {
                                searchVisible = !(searchVisible || searchKeyword.isNotBlank())
                                if (!searchVisible) {
                                    searchKeyword = ""
                                }
                            },
                            onSearchKeywordChange = { searchKeyword = it },
                            onItemClick = ::showQuickAmountEditDialog,
                            onItemLongClick = { actionsExpense = it },
                            onSwipePreviousMonth = ::showPreviousMonth,
                            onSwipeNextMonth = ::showNextMonth,
                            onEditorDismiss = { editorState = null },
                            onEditorCategoryClick = { category ->
                                editorState?.categoryName = category.name
                            },
                            onEditorPickTime = { editorDateTimePickerVisible = true },
                            onEditorEditNote = {
                                editorNoteVisible = true
                                editorState?.let { current ->
                                    viewModel?.loadFrequentNotes(current.expense.ledgerId, current.expense.type) { stats ->
                                        if (editorState === current) editorNoteStats = stats
                                    }
                                }
                            },
                            onEditorNoteConfirm = { text ->
                                editorState?.note = text
                                editorNoteVisible = false
                            },
                            onEditorNoteDismiss = { editorNoteVisible = false },
                            onEditorEditTags = { editorTagsVisible = true },
                            onEditorTagsConfirm = { text ->
                                editorState?.tags = text
                                editorTagsVisible = false
                            },
                            onEditorTagsDismiss = { editorTagsVisible = false },
                            onEditorDone = ::onEditorDone,
                            onDetailDismiss = { detailState = null },
                            onActionsDismiss = { actionsExpense = null },
                            onActionSelected = { target, index ->
                                actionsExpense = null
                                when (index) {
                                    0 -> showExpenseDetail(target)
                                    1 -> showEditExpenseDialog(target)
                                    2 -> deleteTarget = target
                                    3 -> com.example.recordexpenses.domain.RepeatEntry.from(target, activeLedgerId)?.let {
                                        startActivity(RecordActivity.repeatIntent(requireContext(), it))
                                    }
                                }
                            },
                            onDeleteDismiss = { deleteTarget = null },
                            onDeleteConfirm = {
                                val target = deleteTarget
                                deleteTarget = null
                                target?.let(::deleteExpense)
                            }
                    )
                    if (monthPickerVisible) {
                        val now = Calendar.getInstance()
                        MonthPickerSheet(
                            initialYear = selectedYear,
                            initialMonth = selectedMonth,
                            minYear = minOf(selectedYear, 2020),
                            maxYear = now.get(Calendar.YEAR),
                            currentYear = now.get(Calendar.YEAR),
                            currentMonth = now.get(Calendar.MONTH),
                            onDismiss = { monthPickerVisible = false },
                            onSelect = { year, month ->
                                monthPickerVisible = false
                                selectedYear = year
                                selectedMonth = month
                                refresh()
                            }
                        )
                    }
                    val currentEditor = editorState
                    if (editorDateTimePickerVisible && currentEditor != null) {
                        DateTimePickerSheet(
                            initialMillis = currentEditor.date.time,
                            onDismiss = { editorDateTimePickerVisible = false },
                            onConfirm = { millis ->
                                editorDateTimePickerVisible = false
                                if (editorState === currentEditor) {
                                    currentEditor.date = Date(millis)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SELECTED_YEAR, selectedYear)
        outState.putInt(KEY_SELECTED_MONTH, selectedMonth)
        outState.putBoolean(KEY_SEARCH_VISIBLE, searchVisible)
        outState.putString(KEY_SEARCH_KEYWORD, searchKeyword)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val generation = ++refreshGeneration
        viewModel?.loadMonth(selectedYear, selectedMonth, { overview ->
            if (generation != refreshGeneration) {
                return@loadMonth
            }
            income = overview.income
            expense = overview.expense
            monthlyBudget = overview.monthlyBudget
            expenses = overview.expenses
            allLedgerExpenses = null
            searchGeneration++
            activeLedgerId = overview.activeLedgerId
            activeLedgerName = overview.activeLedgerName
            ledgers = overview.ledgers
            if (isAdded) {
                QuickRecordWidgetProvider.updateAllWidgets(requireContext().applicationContext)
            }
        }, { error ->
            Log.e(TAG, "refresh failed", error)
        })
    }

    private fun switchLedger(ledgerId: Long, ledgerLabel: String) {
        ledgerPickerVisible = false
        viewModel?.switchLedger(ledgerId, {
            if (isAdded) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.ledger_switch_success, ledgerLabel),
                    Toast.LENGTH_SHORT
                ).show()
            }
            refresh()
        }, { error ->
            Log.e(TAG, "switchLedger failed", error)
        })
    }

    private fun saveMonthlyBudget(budgetAmount: Double) {
        budgetDialogVisible = false
        viewModel?.saveMonthlyBudget(activeLedgerId, budgetAmount, {
            if (isAdded) {
                val msg = if (budgetAmount <= 0.0) "月度预算已清除" else "月度预算已保存"
                Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
            }
            refresh()
        }, { error ->
            Log.e(TAG, "saveMonthlyBudget failed", error)
        })
    }

    private fun toggleAmountsHidden() {
        amountsHidden = !amountsHidden
        profileStore?.setDetailsAmountHidden(amountsHidden)
        context?.let { com.example.recordexpenses.widget.QuickRecordWidgetProvider.updateAllWidgets(it) }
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
                initialNote = expense.note ?: "",
                initialTags = expense.tags ?: "",
                initialAccountName = expense.accountName.orEmpty()
        )
        val editor = editorState ?: return
        editorNoteStats = emptyList()
        viewModel?.loadAccountNames(expense.ledgerId) { names ->
            if (editorState === editor) editor.appendAccounts(names)
        }
        viewModel?.loadFrequentNotes(expense.ledgerId, expense.type) { stats ->
            if (editorState === editor) editorNoteStats = stats
        }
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
        saveEditedExpense(
                state.expense,
                state.categoryName,
                amount,
                state.date,
                state.note,
                state.tags,
                state.accountName
        )
    }

    private fun saveEditedExpense(
        expense: Expense,
        categoryName: String,
        amount: Double,
        date: Date,
        note: String,
        tags: String,
        accountName: String
    ) {
        val updatedExpense = copyExpense(expense)
        updatedExpense.setCategory(categoryName)
        updatedExpense.setAmount(amount)
        updatedExpense.setDate(date)
        updatedExpense.setNote(note)
        updatedExpense.setTags(tags.trim())
        updatedExpense.setAccountName(accountName.trim())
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
        private const val KEY_SEARCH_VISIBLE = "details_search_visible"
        private const val KEY_SEARCH_KEYWORD = "details_search_keyword"
    }
}
