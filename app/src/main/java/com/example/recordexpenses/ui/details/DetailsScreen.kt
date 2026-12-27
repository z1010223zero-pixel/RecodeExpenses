package com.example.recordexpenses.ui.details

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import com.example.recordexpenses.domain.MonthDrag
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
import com.example.recordexpenses.RecordActivity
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

    fun cycleAccount() {
        val options = RecordActivity.ACCOUNT_OPTIONS
        val currentIdx = options.indexOf(accountName)
        accountName = options[(currentIdx + 1) % options.size]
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
        rows: List<DetailsRow>,
        editorState: ExpenseEditorState?,
        detail: ExpenseDetailUi?,
        actionsExpense: Expense?,
        deleteTarget: Expense?,
        editorNoteVisible: Boolean,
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
        DetailsHeader(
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
                onOpenRecord = onOpenRecord,
                onToggleSearch = onToggleSearch,
                onSearchKeywordChange = onSearchKeywordChange
        )
        val listState = rememberLazyListState()
        LaunchedEffect(year, month) { listState.scrollToItem(0) }
        var hint by androidx.compose.runtime.remember(year, month) { androidx.compose.runtime.mutableStateOf("") }
        Box(Modifier.weight(1f).fillMaxWidth().pointerInput(year, month, rows, searchKeyword) {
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
                EmptyListView(isSearching = searchKeyword.isNotBlank(), onOpenRecord = onOpenRecord)
            } else {
                DetailsList(rows, amountsHidden, onItemClick, onItemLongClick, listState)
            }
            if (hint.isNotEmpty()) {
                Text(hint, Modifier.align(Alignment.Center).background(
                    MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(16.dp)
                ).padding(horizontal = 14.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.inverseOnSurface)
            }
        }
    }

    if (ledgerPickerVisible) {
        LedgerQuickPickerDialog(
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
        AlertDialog(
                onDismissRequest = onActionsDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        stringResource(R.string.expense_actions_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val actions = listOf(
                                Triple(0, stringResource(R.string.expense_action_detail), Icons.Outlined.Info),
                                Triple(1, stringResource(R.string.expense_action_edit), Icons.Outlined.Edit),
                                Triple(2, stringResource(R.string.expense_action_delete), Icons.Outlined.Delete)
                        )
                        actions.forEach { (index, label, icon) ->
                            val isDanger = index == 2
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onActionSelected(target, index) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (isDanger) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    label,
                                    color = if (isDanger) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onActionsDismiss) { Text(stringResource(R.string.cancel)) }
                }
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
        onOpenRecord: () -> Unit,
        onToggleSearch: () -> Unit,
        onSearchKeywordChange: (String) -> Unit
) {
    Column(
            modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                    stringResource(R.string.app_name),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenLedgerPicker)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        activeLedgerName,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Outlined.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onSelectMonth)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                            stringResource(R.string.details_month_title, year, month + 1),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                    )
                    Icon(
                        imageVector = Icons.Outlined.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 首页常驻全局搜索栏（支持跨月搜索分类、大类、备注、账户、#标签或金额）
        val searchFocusManager = LocalFocusManager.current
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchKeyword.isEmpty()) {
                        Text(
                            "搜索全部账单：分类、备注、账户、#标签或金额…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchKeyword,
                        onValueChange = onSearchKeywordChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { searchFocusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchKeyword.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "清空搜索",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(17.dp)
                            .clip(CircleShape)
                            .clickable {
                                onSearchKeywordChange("")
                                searchFocusManager.clearFocus()
                            }
                    )
                }
            }
        }

        AnimatedVisibility(visible = searchKeyword.isBlank()) {
            Column {
                Spacer(Modifier.height(10.dp))

        // 核心结余大卡（内嵌月度预算进度监控条）
        Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                    modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                            stringResource(R.string.details_balance_title) + " · $activeLedgerName",
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleVisibility)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                    imageVector = if (amountsHidden) Icons.Outlined.VisibilityOff
                                    else Icons.Outlined.Visibility,
                                    contentDescription = stringResource(R.string.toggle_amount_visibility),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                val displayBalance = MoneyMath.subtractExact(income, expense)
                Text(
                        if (amountsHidden) stringResource(R.string.amount_hidden_mask)
                        else (if (displayBalance < 0) "-" else "") + "¥" + formatAmountWithComma(Math.abs(displayBalance)),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = AmountFontFamily
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatBox(
                        label = stringResource(R.string.income),
                        amountText = if (amountsHidden) stringResource(R.string.amount_hidden_mask)
                        else "+¥" + formatAmountWithComma(income),
                        accentColor = IncomeGreen,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatBox(
                        label = stringResource(R.string.expense),
                        amountText = if (amountsHidden) stringResource(R.string.amount_hidden_mask)
                        else "-¥" + formatAmountWithComma(expense),
                        accentColor = ExpenseRed,
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                MonthlyBudgetStrip(
                    year = year,
                    month = month,
                    monthlyBudget = monthlyBudget,
                    spent = expense,
                    amountsHidden = amountsHidden,
                    onClick = onOpenBudgetDialog
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeaderPill(
                label = stringResource(R.string.details_action_bill),
                icon = Icons.Outlined.Receipt,
                modifier = Modifier.weight(1f),
                onClick = onOpenBill
            )
            HeaderPill(
                label = stringResource(R.string.details_action_chart),
                icon = Icons.Outlined.PieChart,
                modifier = Modifier.weight(1f),
                onClick = onOpenCharts
            )
            HeaderPill(
                label = stringResource(R.string.details_action_record),
                icon = Icons.Filled.Add,
                highlighted = true,
                modifier = Modifier.weight(1f),
                onClick = onOpenRecord
            )
        }
            }
        }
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
                    "🎯 点击设置本月预算，掌控消费进度",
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

@Composable
private fun LedgerQuickPickerDialog(
    activeLedgerId: Long,
    ledgers: List<Ledger>,
    onDismiss: () -> Unit,
    onSelectLedger: (Long, String) -> Unit,
    onOpenManage: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                "切换统计账本",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val isAllSelected = activeLedgerId == ExpenseRepository.ALL_LEDGERS_ID
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isAllSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "汇总展示名下所有账本的收入与支出",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isAllSelected) {
                            Text(
                                "当前",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                ledgers.forEach { ledger ->
                    val selected = ledger.id == activeLedgerId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Text(
                                    "当前",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenManage) {
                Text("管理/新建账本", fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun SummaryStatBox(
    label: String,
    amountText: String,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                amountText,
                color = accentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = AmountFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeaderPill(
    label: String,
    icon: ImageVector,
    modifier: Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (highlighted) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
            border = if (highlighted) null else BorderStroke(
                    1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            ),
            shadowElevation = 1.dp,
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                    label,
                    color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
            )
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
        listState: androidx.compose.foundation.lazy.LazyListState
) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(rows, key = { row ->
                when (row) {
                    is DetailsRow.GroupHeader -> "group_${row.date.time}"
                    is DetailsRow.Entry -> "expense_${row.expense.id}"
                }
            }) { row ->
                when (row) {
                    is DetailsRow.GroupHeader -> GroupHeaderRow(row, amountsHidden)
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
private fun GroupHeaderRow(row: DetailsRow.GroupHeader, amountsHidden: Boolean) {
    val dateOnly = SimpleDateFormat("MM月dd日 · EEEE", Locale.getDefault()).format(row.date)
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
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 0.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickableCompatible(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryBadge(
                categoryName = expense.category,
                iconResId = CategoryCatalog.getIconForName(expense.category),
                size = 44.dp,
                iconSize = 22.dp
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
private fun EmptyListView(isSearching: Boolean = false, onOpenRecord: () -> Unit) {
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
                if (isSearching) "没有找到匹配的账单" else stringResource(R.string.details_empty_hint),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
                if (isSearching) "试试更换分类、备注或标签关键字"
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
                                .clickable { state.cycleAccount() }
                        ) {
                            Text(
                                    "💳 " + state.accountName,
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
                OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text(placeholder) },
                        singleLine = singleLine,
                        minLines = minLines,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                )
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
