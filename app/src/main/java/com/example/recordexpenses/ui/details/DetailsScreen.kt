package com.example.recordexpenses.ui.details

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import com.example.recordexpenses.domain.MonthDrag
import com.example.recordexpenses.domain.RepeatEntry
import java.util.Calendar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.recordexpenses.CategoryCatalog
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.R
import com.example.recordexpenses.domain.AccountChoices
import com.example.recordexpenses.ui.record.AccountPicker
import com.example.recordexpenses.domain.BudgetPolicy
import com.example.recordexpenses.domain.MoneyMath
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.ui.common.CategoryBadge
import com.example.recordexpenses.ui.common.resolveCategoryVisual
import com.example.recordexpenses.ui.discover.UriImage
import com.example.recordexpenses.ui.record.AmountKeypad
import com.example.recordexpenses.ui.record.appendAmountValue
import com.example.recordexpenses.ui.record.deleteAmountCharacter
import com.example.recordexpenses.ui.record.formatAmountTextForDisplay
import com.example.recordexpenses.ui.theme.AmountFontFamily
import com.example.recordexpenses.ui.theme.ExpenseRed
import com.example.recordexpenses.ui.theme.IncomeGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface DetailsRow {
    data class GroupHeader(val date: Date, val incomeTotal: Double, val expenseTotal: Double) : DetailsRow
    data class Entry(val expense: Expense) : DetailsRow
}

class ExpenseEditorState(
        val expense: Expense,
        val categories: List<Category>,
        val fullEdit: Boolean,
        initialCategory: String,
        initialAmount: String,
        initialDate: Date,
        initialNote: String,
        initialTags: String = "",
        initialAccountName: String = "微信"
) {
    var categoryName by mutableStateOf(initialCategory)
    var amountText by mutableStateOf(initialAmount)
    var date by mutableStateOf(initialDate)
    var note by mutableStateOf(initialNote)
    var tags by mutableStateOf(initialTags)
    var accountName by mutableStateOf(initialAccountName)

    var accounts by mutableStateOf((AccountChoices.defaults + initialAccountName).distinct())
        private set

    fun appendAccounts(names: List<String>) {
        accounts = AccountChoices.append(accounts, names)
    }

    companion object {
        fun normalizeAmountText(amount: Double): String {
            var value = String.format(Locale.US, "%.2f", amount)
            while (value.contains(".") && (value.endsWith("0") || value.endsWith("."))) {
                value = value.substring(0, value.length - 1)
                if (value.endsWith(".")) {
                    value = value.substring(0, value.length - 1)
                    break
                }
            }
            return value.ifEmpty { "0" }
        }
    }
}

data class ExpenseDetailUi(val expense: Expense, val receipts: List<ExpenseImage>)

fun groupDetailsRows(expenses: List<Expense>): List<DetailsRow> {
    if (expenses.isEmpty()) {
        return emptyList()
    }
    val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    class DayBucket(val date: Date) {
        val items = ArrayList<Expense>()
        var incomeCents = 0L
        var expenseCents = 0L
    }
    val buckets = LinkedHashMap<String, DayBucket>()
    for (expense in expenses) {
        val date = expense.date ?: continue
        val key = keyFormat.format(date)
        val bucket = buckets.getOrPut(key) { DayBucket(date) }
        bucket.items.add(expense)
        when (expense.type) {
            0 -> bucket.expenseCents += MoneyMath.toCents(expense.amount)
            1 -> bucket.incomeCents += MoneyMath.toCents(expense.amount)
        }
    }
    val rows = ArrayList<DetailsRow>()
    for (bucket in buckets.values) {
        rows.add(
            DetailsRow.GroupHeader(
                bucket.date,
                MoneyMath.fromCents(bucket.incomeCents),
                MoneyMath.fromCents(bucket.expenseCents)
            )
        )
        for (expense in bucket.items) {
            rows.add(DetailsRow.Entry(expense))
        }
    }
    return rows
}

fun formatAmountWithComma(amount: Double): String =
        String.format(Locale.getDefault(), "%,.2f", amount)

fun categoryColor(name: String): Color = resolveCategoryVisual(name).containerColor

internal enum class EntryFilter(val label: String, val type: Int?) {
    ALL("全部", null), EXPENSE("支出", 0), INCOME("收入", 1)
}

internal data class EntrySelection(val rows: List<DetailsRow>, val count: Int, val net: Double)

internal fun selectEntries(entries: List<Expense>, filter: EntryFilter): EntrySelection {
    val selected = entries.filter { it.date != null && (filter.type == null || it.type == filter.type) }
    val rows = groupDetailsRows(selected)
    val cents = rows.sumOf {
        if (it is DetailsRow.GroupHeader) MoneyMath.toCents(it.incomeTotal) - MoneyMath.toCents(it.expenseTotal)
        else 0L
    }
    return EntrySelection(rows, selected.size, MoneyMath.fromCents(cents))
}

@Composable
private fun FilterBar(filter: EntryFilter, selection: EntrySelection, global: Boolean,
                      hidden: Boolean, onChange: (EntryFilter) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        EntryFilter.values().forEach { option ->
            val selected = option == filter
            Box(Modifier.selectable(selected, onClick = { onChange(option) }).padding(vertical = 8.dp)) {
                Text(option.label, Modifier.background(
                    if (selected) colors.onSurface else Color.Transparent, CircleShape
                ).padding(horizontal = 11.dp, vertical = 6.dp),
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = if (selected) colors.surface else colors.onSurfaceVariant)
            }
        }
        val scope = if (global) "全部月份" else "当月"
        val total = if (hidden || (!global && filter == EntryFilter.ALL)) ""
            else "\n" + (if (filter == EntryFilter.ALL) "净额 " else "合计 ") +
                formatAmountWithComma(if (filter == EntryFilter.EXPENSE) -selection.net else selection.net)
        Text("$scope · ${selection.count} 笔$total", Modifier.weight(1f),
            textAlign = TextAlign.End, color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
fun DetailsScreen(
        year: Int,
        month: Int,
        income: Double,
        expense: Double,
        monthlyBudget: Double = 0.0,
        amountsHidden: Boolean,
        activeLedgerId: Long = 1L,
        activeLedgerName: String = "个人账本",
        ledgers: List<Ledger> = emptyList(),
        ledgerPickerVisible: Boolean = false,
        budgetDialogVisible: Boolean = false,
        searchVisible: Boolean = false,
        searchKeyword: String = "",
        entries: List<Expense>,
        searchPending: Boolean,
        searchFailed: Boolean,
        retrySearch: () -> Unit,
        editorState: ExpenseEditorState?,
        detail: ExpenseDetailUi?,
        actionsExpense: Expense?,
        deleteTarget: Expense?,
        editorNoteVisible: Boolean,
        editorNoteSuggestions: List<String> = emptyList(),
        editorTagsVisible: Boolean = false,
        onSelectMonth: () -> Unit,
        onOpenLedgerPicker: () -> Unit = {},
        onDismissLedgerPicker: () -> Unit = {},
        onSwitchLedger: (Long, String) -> Unit = { _, _ -> },
        onOpenLedgerManage: () -> Unit = {},
        onOpenBudgetDialog: () -> Unit = {},
        onDismissBudgetDialog: () -> Unit = {},
        onSaveBudget: (Double) -> Unit = {},
        onToggleVisibility: () -> Unit,
        onOpenBill: () -> Unit,
        onOpenCharts: () -> Unit,
        onOpenRecord: () -> Unit,
        onRecordDate: (Long) -> Unit,
        onToggleSearch: () -> Unit = {},
        onSearchKeywordChange: (String) -> Unit = {},
        onItemClick: (Expense) -> Unit,
        onItemLongClick: (Expense) -> Unit,
        onSwipePreviousMonth: () -> Unit,
        onSwipeNextMonth: () -> Unit,
        onEditorDismiss: () -> Unit,
        onEditorCategoryClick: (Category) -> Unit,
        onEditorPickTime: () -> Unit,
        onEditorEditNote: () -> Unit,
        onEditorNoteConfirm: (String) -> Unit,
        onEditorNoteDismiss: () -> Unit,
        onEditorEditTags: () -> Unit = {},
        onEditorTagsConfirm: (String) -> Unit = {},
        onEditorTagsDismiss: () -> Unit = {},
        onEditorDone: (ExpenseEditorState) -> Unit,
        onDetailDismiss: () -> Unit,
        onActionsDismiss: () -> Unit,
        onActionSelected: (Expense, Int) -> Unit,
        onDeleteDismiss: () -> Unit,
        onDeleteConfirm: () -> Unit
) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        var showCalendar by remember(year, month, activeLedgerId) { mutableStateOf(false) }
        if (showCalendar) {
            LedgerCalendar(year, month, entries, amountsHidden, activeLedgerId > 0,
                dismiss = { showCalendar = false }, record = onRecordDate)
        }
        var report by remember(year, month, activeLedgerId) { mutableStateOf(false) }
        if (report && !amountsHidden && searchKeyword.isBlank()) {
            MonthlyReport(year, month, entries) { report = false }
        }
        DetailsHeader(
                onReport = { report = true },
                onCalendar = { showCalendar = true },
                year = year,
                month = month,
                income = income,
                expense = expense,
                monthlyBudget = monthlyBudget,
                amountsHidden = amountsHidden,
                activeLedgerName = activeLedgerName,
                searchVisible = searchVisible,
                searchKeyword = searchKeyword,
                onSelectMonth = onSelectMonth,
                onOpenLedgerPicker = onOpenLedgerPicker,
                onOpenBudgetDialog = onOpenBudgetDialog,
                onToggleVisibility = onToggleVisibility,
                onOpenBill = onOpenBill,
                onOpenCharts = onOpenCharts,
                onToggleSearch = onToggleSearch,
                onSearchKeywordChange = onSearchKeywordChange
        )
        var filter by remember(activeLedgerId, year, month, searchVisible) { mutableStateOf(EntryFilter.ALL) }
        val selection = remember(entries, filter) { selectEntries(entries, filter) }
        val rows = selection.rows
        val global = searchKeyword.isNotBlank()
        if (searchPending) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (searchFailed) TextButton(onClick = retrySearch) { Text("跨月搜索失败，点击重试") }
                else Text("正在搜索全部月份…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }
        FilterBar(filter, selection, global, amountsHidden) { filter = it }
        val listState = rememberLazyListState()
        LaunchedEffect(year, month, activeLedgerId, searchKeyword, filter) { listState.scrollToItem(0) }
        var hint by remember(year, month) { mutableStateOf("") }
        Box(Modifier.weight(1f).fillMaxWidth().pointerInput(year, month, rows, global, searchVisible) {
            if (global || searchVisible) return@pointerInput
            val limit = 88.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(false, PointerEventPass.Initial)
                val drag = MonthDrag(rows.isEmpty() || !listState.canScrollBackward,
                    rows.isEmpty() || !listState.canScrollForward, limit)
                val now = Calendar.getInstance()
                val current = year * 12 + month >= now.get(Calendar.YEAR) * 12 + now.get(Calendar.MONTH)
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                        if (change.id != down.id) break
                        val distance = change.position - down.position
                        val step = drag.update(distance.x, distance.y)
                        if (!change.pressed) {
                            if (step == -2) onSwipePreviousMonth()
                            if (step == 2 && !current) onSwipeNextMonth()
                            break
                        }
                        hint = when {
                            step > 0 && current -> "已是本月"
                            step == 1 -> "继续下滑查看下个月账单"
                            step == 2 -> "松开查看下个月账单"
                            step == -1 -> "继续上滑查看上个月账单"
                            step == -2 -> "松开查看上个月账单"
                            else -> ""
                        }
                    }
                } finally {
                    hint = ""
                }
            }
        }) {
            if (rows.isEmpty()) {
                EmptyListView(isSearching = global, filtered = filter != EntryFilter.ALL, onOpenRecord = onOpenRecord)
            } else {
                DetailsList(rows, amountsHidden, onItemClick, onItemLongClick, listState, global)
            }
            if (hint.isNotEmpty()) {
                Text(hint, Modifier.align(Alignment.Center).background(
                    MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(16.dp)
                ).padding(horizontal = 14.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.inverseOnSurface)
            }
        }
    }

    if (ledgerPickerVisible) {
        LedgerQuickPickerSheet(
            activeLedgerId = activeLedgerId,
            ledgers = ledgers,
            onDismiss = onDismissLedgerPicker,
            onSelectLedger = onSwitchLedger,
            onOpenManage = onOpenLedgerManage
        )
    }

    if (budgetDialogVisible) {
        BudgetConfigDialog(
            ledgerName = activeLedgerName,
            initialBudget = monthlyBudget,
            onDismiss = onDismissBudgetDialog,
            onConfirm = onSaveBudget
        )
    }

    editorState?.let { state ->
        ExpenseEditorDialog(
                state = state,
                onDismiss = onEditorDismiss,
                onCategoryClick = onEditorCategoryClick,
                onPickTime = onEditorPickTime,
                onEditNote = onEditorEditNote,
                onEditTags = onEditorEditTags,
                onDone = { onEditorDone(state) }
        )
    }

    if (editorNoteVisible && editorState != null) {
        TextInputDialog(
                title = stringResource(R.string.note_title),
                initialValue = editorState.note,
                placeholder = stringResource(R.string.note_hint),
                suggestions = editorNoteSuggestions,
                onDismiss = onEditorNoteDismiss,
                onConfirm = onEditorNoteConfirm
        )
    }

    if (editorTagsVisible && editorState != null) {
        TextInputDialog(
                title = stringResource(R.string.tags_title),
                initialValue = editorState.tags,
                placeholder = stringResource(R.string.tags_hint),
                onDismiss = onEditorTagsDismiss,
                onConfirm = onEditorTagsConfirm
        )
    }

    detail?.let { target ->
        ExpenseDetailDialog(detail = target, onDismiss = onDetailDismiss)
    }

    actionsExpense?.let { target ->
        ExpenseActionsSheet(
            target = target,
            activeLedgerId = activeLedgerId,
            amountsHidden = amountsHidden,
            onDismiss = onActionsDismiss,
            onActionSelected = { index -> onActionSelected(target, index) }
        )
    }

    deleteTarget?.let {
        AlertDialog(
                onDismissRequest = onDeleteDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        stringResource(R.string.expense_delete_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = { Text(stringResource(R.string.expense_delete_message)) },
                dismissButton = {
                    TextButton(onClick = onDeleteDismiss) { Text(stringResource(R.string.cancel)) }
                },
                confirmButton = {
                    TextButton(onClick = { onDeleteConfirm() }) {
                        Text(
                            stringResource(R.string.delete),
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
        )
    }
}

@Composable
private fun DetailsHeader(
        onReport: () -> Unit,
        onCalendar: () -> Unit,
        year: Int,
        month: Int,
        income: Double,
        expense: Double,
        monthlyBudget: Double,
        amountsHidden: Boolean,
        activeLedgerName: String,
        searchVisible: Boolean,
        searchKeyword: String,
        onSelectMonth: () -> Unit,
        onOpenLedgerPicker: () -> Unit,
        onOpenBudgetDialog: () -> Unit,
        onToggleVisibility: () -> Unit,
        onOpenBill: () -> Unit,
        onOpenCharts: () -> Unit,
        onToggleSearch: () -> Unit,
        onSearchKeywordChange: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onPrimaryContainer
    val searching = searchVisible || searchKeyword.isNotBlank()
    Column(Modifier.fillMaxWidth().background(
        Brush.verticalGradient(listOf(colors.primaryContainer, colors.primaryContainer.copy(alpha = .68f)))
    ).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(onClick = onOpenLedgerPicker).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AccountBalanceWallet, null, tint = ink, modifier = Modifier.size(18.dp))
                Text(activeLedgerName, Modifier.weight(1f, fill = false).padding(start = 5.dp),
                    color = ink, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.ArrowDropDown, null, tint = ink, modifier = Modifier.size(18.dp))
            }
            if (!searching) {
                Row(
                    Modifier
                        .clickable(onClick = onSelectMonth)
                        .semantics { contentDescription = "选择月份" }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.details_month_title, year, month + 1),
                        color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false)
                    Icon(Icons.Outlined.ArrowDropDown, null, tint = ink, modifier = Modifier.size(16.dp))
                }
            }
            IconButton(onClick = onToggleVisibility, modifier = Modifier.size(36.dp)) {
                Icon(if (amountsHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    stringResource(R.string.toggle_amount_visibility), tint = ink, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onToggleSearch, modifier = Modifier.size(36.dp)) {
                Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                    if (searching) "退出搜索" else "搜索全部月份", tint = ink, modifier = Modifier.size(20.dp))
            }
        }
        if (searching) {
            val focus = LocalFocusManager.current
            val requester = remember { FocusRequester() }
            LaunchedEffect(Unit) { requester.requestFocus() }
            androidx.activity.compose.BackHandler(onBack = onToggleSearch)
            BasicTextField(
                value = searchKeyword, onValueChange = onSearchKeywordChange,
                singleLine = true, textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(requester),
                decorationBox = { field ->
                    Row(Modifier.background(colors.surface, RoundedCornerShape(14.dp))
                        .padding(start = 12.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Search, null, tint = colors.onSurfaceVariant)
                        Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            if (searchKeyword.isEmpty()) Text("跨月搜分类、备注、账户、标签或金额",
                                color = colors.onSurfaceVariant, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            field()
                        }
                        if (searchKeyword.isNotEmpty()) IconButton(onClick = { onSearchKeywordChange("") }) {
                            Icon(Icons.Outlined.Close, "清空搜索", tint = colors.onSurfaceVariant)
                        }
                    }
                }
            )
            Spacer(Modifier.height(12.dp))
        } else {
            val balance = MoneyMath.subtractExact(income, expense)
            val mask = stringResource(R.string.amount_hidden_mask)
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp)) {
                val width = maxWidth
                Row(Modifier.horizontalScroll(rememberScrollState()).widthIn(min = width),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom) {
                    MonthMetric("本月结余", if (amountsHidden) mask else formatAmountWithComma(balance), true)
                    Spacer(Modifier.width(8.dp))
                    MonthMetric("收入", if (amountsHidden) mask else formatAmountWithComma(income))
                    Spacer(Modifier.width(8.dp))
                    MonthMetric("支出", if (amountsHidden) mask else formatAmountWithComma(expense))
                }
            }
            if (monthlyBudget > 0 && !amountsHidden) {
                MonthlyBudgetStrip(year, month, monthlyBudget, expense, false, onOpenBudgetDialog)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
    if (!searching) {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(
            0f to colors.primaryContainer.copy(alpha = .68f),
            .48f to colors.primaryContainer.copy(alpha = .68f),
            .48f to colors.background, 1f to colors.background
        )).padding(horizontal = 12.dp)) {
            Surface(shape = RoundedCornerShape(17.dp), color = colors.surface, shadowElevation = 2.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    HeaderLink("账单", Icons.Outlined.Receipt, onOpenBill)
                    HeaderLink("日历", Icons.Outlined.DateRange, onCalendar)
                    HeaderLink("预算", Icons.Outlined.Savings, onOpenBudgetDialog)
                    HeaderLink("图表", Icons.Outlined.PieChart, onOpenCharts)
                    if (!amountsHidden) HeaderLink("月报", Icons.Outlined.Insights, onReport)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.HeaderLink(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clickable(onClick = onClick).padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(21.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape))
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(19.dp))
        }
        Text(label, Modifier.padding(top = 3.dp), fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun MonthMetric(label: String, value: String, primary: Boolean = false) {
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Column {
        Text(label, color = ink.copy(alpha = .8f), fontSize = 12.sp)
        Text(value, color = ink, fontFamily = AmountFontFamily, fontWeight = FontWeight.Bold,
            fontSize = if (primary) 25.sp else 18.sp, maxLines = 1)
    }
}

/** 结余卡底部的月度预算进度监控条（支持点击设置预算，单行对齐不折行，按 80%/100% 变色预警）。 */
@Composable
private fun MonthlyBudgetStrip(
    year: Int,
    month: Int,
    monthlyBudget: Double,
    spent: Double,
    amountsHidden: Boolean,
    onClick: () -> Unit
) {
    val remainDays = remember(year, month) { BudgetPolicy.remainingDaysInMonth(year, month) }
    val status = remember(monthlyBudget, spent, remainDays) {
        BudgetPolicy.evaluate(monthlyBudget, spent, remainDays)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        if (status.level == BudgetPolicy.BudgetLevel.UNSET) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "本月尚未设置预算",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "去设置 ›",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            val barColor = when (status.level) {
                BudgetPolicy.BudgetLevel.OVER_BUDGET -> ExpenseRed
                BudgetPolicy.BudgetLevel.WARNING -> Color(0xFFD97706)
                else -> IncomeGreen
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val title = if (amountsHidden) {
                        "本月预算：****"
                    } else if (status.remaining >= 0) {
                        "预算剩余 ¥${formatAmountWithComma(status.remaining)}"
                    } else {
                        "已超支 ¥${formatAmountWithComma(Math.abs(status.remaining))}"
                    }
                    Text(
                        title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (status.level == BudgetPolicy.BudgetLevel.OVER_BUDGET) ExpenseRed
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    val rightLabel = if (amountsHidden) {
                        "****"
                    } else if (status.dailyAllowance > 0.0) {
                        String.format(Locale.getDefault(), "已用 %.0f%% · 日均可花 ¥%,.0f",
                            status.usedPercent, status.dailyAllowance)
                    } else {
                        String.format(Locale.getDefault(), "总预算 ¥%,.0f（%.0f%%）",
                            status.budget, status.usedPercent)
                    }
                    Text(
                        rightLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(status.usedRatio.coerceAtLeast(0.03f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(barColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetConfigDialog(
    ledgerName: String,
    initialBudget: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var text by remember(initialBudget) {
        mutableStateOf(
            if (initialBudget > 0.0) ExpenseEditorState.normalizeAmountText(initialBudget) else ""
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                "设置月度预算 · $ledgerName",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "输入每月支出预算上限（元），留空或填 0 可清除预算。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter { ch -> ch.isDigit() || ch == '.' }.take(12) },
                    placeholder = { Text("例如：3000") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            Row {
                if (initialBudget > 0.0) {
                    TextButton(onClick = { onConfirm(0.0) }) {
                        Text("清除预算", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = text.trim().toDoubleOrNull() ?: 0.0
                onConfirm(parsed)
            }) {
                Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LedgerQuickPickerSheet(
    activeLedgerId: Long,
    ledgers: List<Ledger>,
    onDismiss: () -> Unit,
    onSelectLedger: (Long, String) -> Unit,
    onOpenManage: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "切换统计账本",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp,
                    color = colors.onSurface
                )
                TextButton(onClick = onOpenManage) {
                    Text("管理/新建", fontWeight = FontWeight.Bold)
                }
            }
            val isAllSelected = activeLedgerId == ExpenseRepository.ALL_LEDGERS_ID
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isAllSelected) colors.primaryContainer
                else colors.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectLedger(ExpenseRepository.ALL_LEDGERS_ID, "全部账本") }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "全部账本（汇总视图）",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        )
                        Text(
                            "汇总展示名下所有账本的收入与支出",
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (isAllSelected) {
                        Text(
                            "当前",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary
                        )
                    }
                }
            }
            ledgers.forEach { ledger ->
                val selected = ledger.id == activeLedgerId
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) colors.primaryContainer
                    else colors.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectLedger(ledger.id, ledger.name) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            ledger.name,
                            modifier = Modifier.weight(1f),
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = colors.onSurface
                        )
                        if (selected) {
                            Text(
                                "当前",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseActionsSheet(
    target: Expense,
    activeLedgerId: Long,
    amountsHidden: Boolean,
    onDismiss: () -> Unit,
    onActionSelected: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                stringResource(R.string.expense_actions_title),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp,
                color = colors.onSurface,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            val actions = buildList {
                add(Triple(0, stringResource(R.string.expense_action_detail), Icons.Outlined.Info))
                if (!amountsHidden && RepeatEntry.from(target, activeLedgerId) != null) {
                    add(Triple(3, "照此记一笔", Icons.Filled.Add))
                }
                add(Triple(1, stringResource(R.string.expense_action_edit), Icons.Outlined.Edit))
                add(Triple(2, stringResource(R.string.expense_action_delete), Icons.Outlined.Delete))
            }
            actions.forEach { (index, label, icon) ->
                val isDanger = index == 2
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onActionSelected(index) }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (isDanger) colors.error else colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        label,
                        color = if (isDanger) colors.error else colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailsList(
        rows: List<DetailsRow>,
        amountsHidden: Boolean,
        onItemClick: (Expense) -> Unit,
        onItemLongClick: (Expense) -> Unit,
        listState: androidx.compose.foundation.lazy.LazyListState,
        global: Boolean
) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(rows, key = { row ->
                when (row) {
                    is DetailsRow.GroupHeader -> "group_${row.date.time}"
                    is DetailsRow.Entry -> "expense_${row.expense.id}"
                }
            }) { row ->
                when (row) {
                    is DetailsRow.GroupHeader -> GroupHeaderRow(row, amountsHidden, global)
                    is DetailsRow.Entry -> ExpenseRow(
                            expense = row.expense,
                            amountsHidden = amountsHidden,
                            onClick = { onItemClick(row.expense) },
                            onLongClick = { onItemLongClick(row.expense) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupHeaderRow(row: DetailsRow.GroupHeader, amountsHidden: Boolean, global: Boolean) {
    val dateOnly = SimpleDateFormat(if (global) "yyyy/MM/dd" else "MM月dd日 · EEEE", Locale.CHINA).format(row.date)
    val summary = if (amountsHidden) {
        stringResource(R.string.amount_hidden_mask)
    } else if (row.incomeTotal > 0.0) {
        stringResource(
                R.string.details_group_summary_both,
                formatAmountWithComma(row.incomeTotal),
                formatAmountWithComma(row.expenseTotal)
        )
    } else {
        stringResource(
                R.string.details_group_summary_expense,
                formatAmountWithComma(row.expenseTotal)
        )
    }
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
                dateOnly,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.weight(1f))
        Text(
                summary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontFamily = AmountFontFamily
        )
    }
}

@Composable
private fun ExpenseRow(
    expense: Expense,
    amountsHidden: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val note = expense.note?.trim().orEmpty()
    val account = expense.accountName?.trim().orEmpty()
    val timeText = expense.date?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(it) }.orEmpty()
    val tags = expense.tags
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        .orEmpty()

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickableCompatible(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryBadge(
                categoryName = expense.category,
                iconResId = CategoryCatalog.getIconForName(expense.category),
                size = 36.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                            expense.category ?: "",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                    )
                    if (note.isNotEmpty()) {
                        Text(
                            " · $note",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (timeText.isNotEmpty()) {
                        Text(
                                timeText,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                        )
                    }
                    if (account.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        ) {
                            Text(
                                account,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    tags.take(3).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                "#$tag",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            val amountColor = when (expense.type) {
                2 -> MaterialTheme.colorScheme.onSurfaceVariant
                0 -> ExpenseRed
                else -> IncomeGreen
            }
            val prefix = when (expense.type) {
                2 -> "⇄ "
                0 -> "-¥"
                else -> "+¥"
            }
            Text(
                    if (amountsHidden) stringResource(R.string.amount_hidden_mask)
                    else prefix + formatAmountWithComma(expense.amount),
                    color = amountColor,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = AmountFontFamily
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompatible(
        onClick: () -> Unit,
        onLongClick: () -> Unit
): Modifier = this.combinedClickable(onClick = onClick, onLongClick = onLongClick)

@Composable
private fun EmptyListView(isSearching: Boolean, filtered: Boolean, onOpenRecord: () -> Unit) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isSearching) Icons.Outlined.Search else Icons.Outlined.Receipt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
                if (filtered || isSearching) "没有找到匹配的账单" else stringResource(R.string.details_empty_hint),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
                if (filtered) "选择「全部」查看其他收支" else if (isSearching) "试试更换分类、备注或标签关键字"
                else "轻点下方按钮，5 秒快速记下一笔收支",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
        )
        if (!isSearching) {
            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenRecord)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.details_action_record),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpenseEditorDialog(
        state: ExpenseEditorState,
        onDismiss: () -> Unit,
        onCategoryClick: (Category) -> Unit,
        onPickTime: () -> Unit,
        onEditNote: () -> Unit,
        onEditTags: () -> Unit,
        onDone: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    var picking by remember(state) { mutableStateOf(false) }
    if (picking) {
        AccountPicker(state.accounts, state.accountName, pick = {
            state.accountName = state.accounts[it]
            picking = false
        }, create = {
            state.appendAccounts(listOf(it))
            state.accountName = it
            picking = false
        }, dismiss = { picking = false })
    }
    Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 12.dp,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
        ) {
            Column {
                Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                            stringResource(R.string.cancel),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp,
                            modifier = Modifier.clickable(onClick = onDismiss)
                    )
                    Text(
                            if (state.fullEdit) state.categoryName
                            else stringResource(R.string.editor_amount_only_title),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                    )
                    Text(
                            "¥" + formatAmountTextForDisplay(state.amountText),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = AmountFontFamily
                    )
                }
                if (state.fullEdit) {
                    Row(
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1.05f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onPickTime)
                        ) {
                            Text(
                                    "🕒 " + timeFormat.format(state.date),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(0.9f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { picking = true }
                        ) {
                            Text(
                                    "💳 " + state.accountName.ifBlank { "未指定" },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onEditNote)
                        ) {
                            Text(
                                    if (state.note.isBlank()) "✏️ 备注"
                                    else "✏️ " + state.note.trim(),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(0.9f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onEditTags)
                        ) {
                            Text(
                                    if (state.tags.isBlank()) "🏷️ 标签"
                                    else "🏷️ #" + state.tags.trim(),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(
                                    start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp
                            ),
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                    ) {
                        items(state.categories, key = { it.name }) { category ->
                            CategoryCell(
                                    category = category,
                                    selected = category.name == state.categoryName,
                                    onClick = { onCategoryClick(category) }
                            )
                        }
                    }
                }
                AmountKeypad(
                        onKey = { state.amountText = appendAmountValue(state.amountText, it) },
                        onClear = { state.amountText = "0" },
                        onDelete = { state.amountText = deleteAmountCharacter(state.amountText) },
                        onDone = onDone
                )
            }
        }
    }
}

@Composable
private fun CategoryCell(category: Category, selected: Boolean, onClick: () -> Unit) {
    Column(
            modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CategoryBadge(
            categoryName = category.name,
            iconResId = category.iconResId,
            size = 50.dp,
            iconSize = 24.dp,
            selected = selected
        )
        Spacer(Modifier.height(6.dp))
        Text(
                category.name,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun ExpenseDetailDialog(detail: ExpenseDetailUi, onDismiss: () -> Unit) {
    val expense = detail.expense
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    val typeLabel = when (expense.type) {
        0 -> stringResource(R.string.expense)
        1 -> stringResource(R.string.income)
        else -> stringResource(R.string.transfer)
    }
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(
                        categoryName = expense.category,
                        iconResId = CategoryCatalog.getIconForName(expense.category),
                        size = 38.dp,
                        iconSize = 20.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.expense_detail_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(
                        modifier = Modifier
                                .fillMaxWidth()
                                .verticalScrollCompat(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailMetricRow("类型", typeLabel)
                    DetailMetricRow("类目", expense.category ?: "-")
                    DetailMetricRow("金额", "¥" + String.format(Locale.getDefault(), "%,.2f", expense.amount))
                    DetailMetricRow(
                        "支付账户",
                        expense.accountName?.trim()?.ifEmpty { stringResource(R.string.common_none) }
                            ?: stringResource(R.string.common_none)
                    )
                    DetailMetricRow("时间", dateFormat.format(expense.date ?: Date()))
                    DetailMetricRow(
                        "备注",
                        expense.note?.trim()?.ifEmpty { stringResource(R.string.common_none) }
                            ?: stringResource(R.string.common_none)
                    )
                    DetailMetricRow(
                        "标签",
                        expense.tags?.trim()?.ifEmpty { stringResource(R.string.common_none) }
                            ?: stringResource(R.string.common_none)
                    )
                    if (detail.receipts.isNotEmpty()) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            "关联票据（${detail.receipts.size} 张）",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        detail.receipts.chunked(3).forEach { rowImages ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowImages.forEach { image ->
                                    UriImage(
                                            uri = image.uri,
                                            modifier = Modifier
                                                    .weight(1f)
                                                    .height(90.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                repeat(3 - rowImages.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                }
            }
    )
}

@Composable
private fun DetailMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun Modifier.verticalScrollCompat(): Modifier =
        this.verticalScroll(rememberScrollState())

@Composable
internal fun TextInputDialog(
        title: String,
        initialValue: String,
        placeholder: String,
        singleLine: Boolean = true,
        minLines: Int = 1,
        suggestions: List<String> = emptyList(),
        onDismiss: () -> Unit,
        onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            placeholder = { Text(placeholder) },
                            singleLine = singleLine,
                            minLines = minLines,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                    )
                    if (suggestions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(suggestions, key = { it }) { item ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { text = item }
                                ) {
                                    Text(
                                        item,
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                            .widthIn(max = 128.dp),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = { onConfirm(text.trim()) }) {
                    Text(
                        stringResource(R.string.confirm),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
    )
}
