package com.example.recordexpenses.ui.details

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.recordexpenses.CategoryCatalog
import com.example.recordexpenses.R
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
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

/** 明细列表行：日分组头或账单条目。 */
sealed interface DetailsRow {
    data class GroupHeader(val date: Date, val incomeTotal: Double, val expenseTotal: Double) : DetailsRow
    data class Entry(val expense: Expense) : DetailsRow
}

/** 账单编辑弹窗状态（字段可观察，供系统日期/时间选择器回写）。 */
class ExpenseEditorState(
        val expense: Expense,
        val categories: List<Category>,
        val fullEdit: Boolean,
        initialCategory: String,
        initialAmount: String,
        initialDate: Date,
        initialNote: String
) {
    var categoryName by mutableStateOf(initialCategory)
    var amountText by mutableStateOf(initialAmount)
    var date by mutableStateOf(initialDate)
    var note by mutableStateOf(initialNote)

    companion object {
        /** 金额转可编辑文本（去掉多余的 0）。 */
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

/** 账单明细弹窗状态（票据异步加载后更新）。 */
data class ExpenseDetailUi(val expense: Expense, val receipts: List<ExpenseImage>)

/** 按日分组：转账（type=2）不计入日收支合计（PRD §5.1.4）。 */
fun groupDetailsRows(expenses: List<Expense>): List<DetailsRow> {
    if (expenses.isEmpty()) {
        return emptyList()
    }
    val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    class DayBucket(val date: Date) {
        val items = ArrayList<Expense>()
        var incomeTotal = 0.0
        var expenseTotal = 0.0
    }
    val buckets = LinkedHashMap<String, DayBucket>()
    for (expense in expenses) {
        val date = expense.date ?: continue
        val key = keyFormat.format(date)
        val bucket = buckets.getOrPut(key) { DayBucket(date) }
        bucket.items.add(expense)
        when (expense.type) {
            0 -> bucket.expenseTotal += expense.amount
            1 -> bucket.incomeTotal += expense.amount
        }
    }
    val rows = ArrayList<DetailsRow>()
    for (bucket in buckets.values) {
        rows.add(DetailsRow.GroupHeader(bucket.date, bucket.incomeTotal, bucket.expenseTotal))
        for (expense in bucket.items) {
            rows.add(DetailsRow.Entry(expense))
        }
    }
    return rows
}

/** 千分位金额（结余卡/列表金额用，对齐 ¥1,240.00 样式）。 */
fun formatAmountWithComma(amount: Double): String =
        String.format(Locale.getDefault(), "%,.2f", amount)

/** 兼容旧调用的分类主色查询。 */
fun categoryColor(name: String): Color = resolveCategoryVisual(name).containerColor

/**
 * 明细页（现代卡片式升级版）：
 * 紧凑品牌顶栏 + 双栏收支对比结余大卡 + 矢量图标快捷胶囊 + 独立圆角白卡账单列表。
 */
@Composable
fun DetailsScreen(
        year: Int,
        month: Int,
        income: Double,
        expense: Double,
        amountsHidden: Boolean,
        rows: List<DetailsRow>,
        editorState: ExpenseEditorState?,
        detail: ExpenseDetailUi?,
        actionsExpense: Expense?,
        deleteTarget: Expense?,
        editorNoteVisible: Boolean,
        onSelectMonth: () -> Unit,
        onToggleVisibility: () -> Unit,
        onOpenBill: () -> Unit,
        onOpenCharts: () -> Unit,
        onOpenRecord: () -> Unit,
        onOpenMore: () -> Unit,
        onItemClick: (Expense) -> Unit,
        onItemLongClick: (Expense) -> Unit,
        onSwipePreviousMonth: () -> Unit,
        onSwipeNextMonth: () -> Unit,
        onEdgeHint: (previous: Boolean) -> Unit,
        onEditorDismiss: () -> Unit,
        onEditorCategoryClick: (Category) -> Unit,
        onEditorPickTime: () -> Unit,
        onEditorEditNote: () -> Unit,
        onEditorNoteConfirm: (String) -> Unit,
        onEditorNoteDismiss: () -> Unit,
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
                amountsHidden = amountsHidden,
                onSelectMonth = onSelectMonth,
                onToggleVisibility = onToggleVisibility,
                onOpenBill = onOpenBill,
                onOpenCharts = onOpenCharts,
                onOpenRecord = onOpenRecord,
                onOpenMore = onOpenMore
        )
        Box(modifier = Modifier.weight(1f)) {
            if (rows.isEmpty()) {
                EmptyListView(onOpenRecord = onOpenRecord)
            } else {
                DetailsList(
                        rows = rows,
                        amountsHidden = amountsHidden,
                        onItemClick = onItemClick,
                        onItemLongClick = onItemLongClick,
                        onSwipePreviousMonth = onSwipePreviousMonth,
                        onSwipeNextMonth = onSwipeNextMonth,
                        onEdgeHint = onEdgeHint
                )
            }
        }
    }

    editorState?.let { state ->
        ExpenseEditorDialog(
                state = state,
                onDismiss = onEditorDismiss,
                onCategoryClick = onEditorCategoryClick,
                onPickTime = onEditorPickTime,
                onEditNote = onEditorEditNote,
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
        amountsHidden: Boolean,
        onSelectMonth: () -> Unit,
        onToggleVisibility: () -> Unit,
        onOpenBill: () -> Unit,
        onOpenCharts: () -> Unit,
        onOpenRecord: () -> Unit,
        onOpenMore: () -> Unit
) {
    Column(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // 顶部标题与月份切换胶囊
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                        stringResource(R.string.app_name),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                )
            }
            Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onSelectMonth)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                            stringResource(R.string.details_month_title, year, month + 1),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Outlined.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 核心结余大卡（纯白表面 + 细腻边框 + 收支双栏小卡）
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
                            .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                            stringResource(R.string.details_balance_title),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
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
                val balance = income - expense
                // 浮点累加误差会让收支相抵显示成 "-¥0.00"，小于半分即视为 0
                val displayBalance = if (Math.abs(balance) < 0.005) 0.0 else balance
                Text(
                        if (amountsHidden) stringResource(R.string.amount_hidden_mask)
                        else (if (displayBalance < 0) "-" else "") + "¥" + formatAmountWithComma(Math.abs(displayBalance)),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = AmountFontFamily
                )
                Spacer(Modifier.height(14.dp))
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
            }
        }

        Spacer(Modifier.height(12.dp))

        // 四个快捷功能入口胶囊（带矢量图标）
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
            HeaderPill(
                label = stringResource(R.string.details_action_more),
                icon = Icons.Outlined.MoreHoriz,
                modifier = Modifier.weight(1f),
                onClick = onOpenMore
            )
        }
    }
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
        onSwipePreviousMonth: () -> Unit,
        onSwipeNextMonth: () -> Unit,
        onEdgeHint: (previous: Boolean) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(rows) {
        if (rows.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }
    val density = LocalDensity.current
    val triggerPx = with(density) { 128.dp.toPx() }
    var accum by remember { mutableStateOf(0f) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
                .collect { scrolling ->
                    if (!scrolling) {
                        accum = 0f
                    }
                }
    }

    val monthSwitchConnection = remember(triggerPx) {
        object : NestedScrollConnection {
            private var hintShown = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val atBottom = !listState.canScrollForward
                val atTop = !listState.canScrollBackward
                if (atBottom && atTop) {
                    accum = 0f
                    hintShown = false
                    return Offset.Zero
                }
                if (atBottom && available.y < 0) {
                    if (!hintShown) {
                        onEdgeHint(true)
                        hintShown = true
                    }
                    accum += -available.y
                    if (accum >= triggerPx) {
                        accum = 0f
                        hintShown = false
                        onSwipePreviousMonth()
                    }
                    return available
                }
                if (atTop && available.y > 0) {
                    if (!hintShown) {
                        onEdgeHint(false)
                        hintShown = true
                    }
                    accum += available.y
                    if (accum >= triggerPx) {
                        accum = 0f
                        hintShown = false
                        onSwipeNextMonth()
                    }
                    return available
                }
                accum = 0f
                hintShown = false
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, velocityAvailable: Velocity): Velocity {
                accum = 0f
                hintShown = false
                return Velocity.Zero
            }
        }
    }

    Box(
            modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(monthSwitchConnection)
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.foundation.LocalOverscrollConfiguration provides null
        ) {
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

/** combinedClickable 需要 ExperimentalFoundationApi，统一封装减少注解散布。 */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompatible(
        onClick: () -> Unit,
        onLongClick: () -> Unit
): Modifier = this.combinedClickable(onClick = onClick, onLongClick = onLongClick)

@Composable
private fun EmptyListView(onOpenRecord: () -> Unit) {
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
                    imageVector = Icons.Outlined.Receipt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
                stringResource(R.string.details_empty_hint),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
                "轻点下方按钮，5 秒快速记下一笔收支",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
        )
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

@Composable
private fun ExpenseEditorDialog(
        state: ExpenseEditorState,
        onDismiss: () -> Unit,
        onCategoryClick: (Category) -> Unit,
        onPickTime: () -> Unit,
        onEditNote: () -> Unit,
        onDone: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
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
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onPickTime)
                        ) {
                            Text(
                                    "🕒 " + timeFormat.format(state.date),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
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
                                    if (state.note.isBlank()) "✏️ " + stringResource(R.string.add_note_hint)
                                    else "✏️ " + state.note.trim(),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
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
