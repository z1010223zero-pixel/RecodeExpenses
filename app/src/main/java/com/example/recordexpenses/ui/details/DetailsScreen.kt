package com.example.recordexpenses.ui.details

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.geometry.Offset
import android.view.ViewConfiguration
import com.example.recordexpenses.CategoryCatalog
import com.example.recordexpenses.R
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.ui.common.IconRes
import com.example.recordexpenses.ui.discover.UriImage
import com.example.recordexpenses.ui.record.AmountKeypad
import com.example.recordexpenses.ui.record.appendAmountValue
import com.example.recordexpenses.ui.record.deleteAmountCharacter
import com.example.recordexpenses.ui.record.formatAmountTextForDisplay
import com.example.recordexpenses.ui.theme.AmountFontFamily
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

/** 千分位金额（结余卡/列表金额用，对齐设计稿 ¥1,240.00 样式）。 */
fun formatAmountWithComma(amount: Double): String =
        String.format(Locale.getDefault(), "%,.2f", amount)

/** Ivy 风格分类色：核心类目固定淡彩色底，其余按名称散列到色板。 */
private val categoryPalette = listOf(
        Color(0xFFFFE082), // 黄（餐饮）
        Color(0xFF90CAF9), // 蓝（购物）
        Color(0xFFA5D6A7), // 绿（交通）
        Color(0xFFF48FB1), // 粉（工资/礼金）
        Color(0xFFCE93D8), // 紫（日用/美容）
        Color(0xFF80DEEA), // 青（娱乐/数码）
        Color(0xFFFFAB91), // 橙（居住/医疗）
        Color(0xFFB0BEC5)  // 灰（其他）
)

private val fixedCategoryColors = mapOf(
        "餐饮" to 0, "购物" to 1, "交通" to 2, "工资" to 3, "礼金" to 3,
        "日用" to 4, "美容" to 4, "娱乐" to 5, "数码" to 5, "住房" to 6,
        "医疗" to 6, "居家" to 6, "其他" to 7, "办公" to 7, "维修" to 7
)

fun categoryColor(name: String): Color {
    fixedCategoryColors[name]?.let { return categoryPalette[it] }
    val index = ((name.hashCode() % categoryPalette.size) + categoryPalette.size) % categoryPalette.size
    return categoryPalette[index]
}

/**
 * 明细页（Ivy Wallet 风格改版）：紧凑标题行 + 结余大卡 + 胶囊快捷入口
 * + 彩色分类图标账单列表 + 悬浮胶囊导航。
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
                EmptyListView()
            } else {
                DetailsList(
                        rows = rows,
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
                initialValue = editorState?.note ?: "",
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
                title = { Text(stringResource(R.string.expense_actions_title)) },
                text = {
                    Column {
                        val actions = listOf(
                                stringResource(R.string.expense_action_detail),
                                stringResource(R.string.expense_action_edit),
                                stringResource(R.string.expense_action_delete)
                        )
                        actions.forEachIndexed { index, label ->
                            Text(
                                    label,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onActionSelected(target, index) }
                                            .padding(vertical = 12.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onActionsDismiss) { Text(stringResource(R.string.cancel)) }
                }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
                onDismissRequest = onDeleteDismiss,
                title = { Text(stringResource(R.string.expense_delete_title)) },
                text = { Text(stringResource(R.string.expense_delete_message)) },
                dismissButton = {
                    TextButton(onClick = onDeleteDismiss) { Text(stringResource(R.string.cancel)) }
                },
                confirmButton = {
                    TextButton(onClick = { onDeleteConfirm() }) { Text(stringResource(R.string.delete)) }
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
                    .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                    stringResource(R.string.app_name),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.clickable(onClick = onSelectMonth)
            ) {
                Text(
                        stringResource(R.string.details_month_title, year, month + 1),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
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
                            fontSize = 13.sp
                    )
                    Icon(
                            Icons.Outlined.Visibility,
                            contentDescription = stringResource(R.string.toggle_amount_visibility),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                    .size(20.dp)
                                    .clickable(onClick = onToggleVisibility)
                    )
                }
                Spacer(Modifier.height(6.dp))
                val balance = income - expense
                // 浮点累加误差会让收支相抵显示成 "-¥0.00"，小于半分即视为 0
                val displayBalance = if (Math.abs(balance) < 0.005) 0.0 else balance
                Text(
                        if (amountsHidden) stringResource(R.string.amount_hidden_mask)
                        else (if (displayBalance < 0) "-" else "") + "¥" + formatAmountWithComma(Math.abs(displayBalance)),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = AmountFontFamily
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(Color(0xFF1F8A70))
                    Spacer(Modifier.width(6.dp))
                    Text(
                            if (amountsHidden) stringResource(R.string.amount_hidden_mask)
                            else stringResource(R.string.details_income_amount, formatAmountWithComma(income)),
                            color = Color(0xFF1F8A70),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(20.dp))
                    LegendDot(Color(0xFFD64545))
                    Spacer(Modifier.width(6.dp))
                    Text(
                            if (amountsHidden) stringResource(R.string.amount_hidden_mask)
                            else stringResource(R.string.details_expense_amount, formatAmountWithComma(expense)),
                            color = Color(0xFFD64545),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeaderPill(stringResource(R.string.details_action_bill),
                    Modifier.weight(1f), onOpenBill)
            HeaderPill(stringResource(R.string.details_action_chart),
                    Modifier.weight(1f), onOpenCharts)
            HeaderPill(stringResource(R.string.details_action_record),
                    Modifier.weight(1f), onOpenRecord)
            HeaderPill(stringResource(R.string.details_action_more),
                    Modifier.weight(1f), onOpenMore)
        }
    }
}

@Composable
private fun LegendDot(color: Color) {
    Box(
            modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
    )
}

@Composable
private fun HeaderPill(label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(
                    1.dp, MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
                label,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DetailsList(
        rows: List<DetailsRow>,
        onItemClick: (Expense) -> Unit,
        onItemLongClick: (Expense) -> Unit,
        onSwipePreviousMonth: () -> Unit,
        onSwipeNextMonth: () -> Unit,
        onEdgeHint: (previous: Boolean) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(rows) {
        // 数据刷新后回到顶部（对齐原 lvExpenses.setSelection(0) 行为）
        if (rows.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }
    val density = LocalDensity.current
    // 切月触发阈值：128dp（原 touchSlop*3 过于灵敏，轻微滚动即切月）
    val triggerPx = with(density) { 128.dp.toPx() }
    var accum by remember { mutableStateOf(0f) }

    LaunchedEffect(listState) {
        // 慢拖到边缘后零速度抬手不产生 fling，onPostFling 不会触发，
        // 累积量会残留带入下次手势；改为监听滚动停止统一切零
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

            /**
             * 用 onPreScroll 而非 onPostScroll：列表滚动到边缘后的剩余 delta 会被
             * 平台 overscroll 效果消费（onPostScroll 收到 0），必须在进入 overscroll
             * 之前拦截用于切月累积。
             */
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val atBottom = !listState.canScrollForward
                val atTop = !listState.canScrollBackward
                // 短列表（内容不足一屏）：禁用滑动切月，避免任意滑动误触发
                if (atBottom && atTop) {
                    accum = 0f
                    hintShown = false
                    return Offset.Zero
                }
                if (atBottom && available.y < 0) {
                    // 底部继续上滑 → 上个月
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
                    // 顶部继续下滑 → 下个月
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

    // connection 挂在 LazyColumn 的父容器上，才能收到列表滚动到边缘后的剩余 delta；
    // 同时禁用平台拉伸 overscroll（否则边缘 delta 被 overscroll 效果消费，onPreScroll 收不到）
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
                modifier = Modifier.fillMaxSize()
        ) {
            items(rows, key = { row ->
                when (row) {
                    is DetailsRow.GroupHeader -> "group_${row.date.time}"
                    is DetailsRow.Entry -> "expense_${row.expense.id}"
                }
            }) { row ->
                when (row) {
                    is DetailsRow.GroupHeader -> GroupHeaderRow(row)
                    is DetailsRow.Entry -> ExpenseRow(
                            expense = row.expense,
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
private fun GroupHeaderRow(row: DetailsRow.GroupHeader) {
    val dateOnly = SimpleDateFormat("MM月dd日 · EEEE", Locale.getDefault()).format(row.date)
    val summary = if (row.incomeTotal > 0.0) {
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
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
                dateOnly,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.weight(1f))
        Text(
                summary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
        )
    }
}

@Composable
private fun ExpenseRow(expense: Expense, onClick: () -> Unit, onLongClick: () -> Unit) {
    val title = buildExpenseTitle(expense)
    val subtitle = buildExpenseSubtitle(expense)
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickableCompatible(onClick = onClick, onLongClick = onLongClick)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
                modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(categoryColor(expense.category))
        ) {
            IconRes(
                    CategoryCatalog.getIconForName(expense.category),
                    modifier = Modifier
                            .fillMaxSize()
                            .padding(11.dp),
                    contentDescription = expense.category,
                    tint = Color.White
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                    title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) {
                Text(
                        subtitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                )
            }
        }
        val amountColor = when (expense.type) {
            2 -> MaterialTheme.colorScheme.onSurfaceVariant
            0 -> Color(0xFFD64545)
            else -> Color(0xFF1F8A70)
        }
        val prefix = when (expense.type) {
            2 -> "⇄"
            0 -> "-"
            else -> "+"
        }
        Text(
                prefix + formatAmountWithComma(expense.amount),
                color = amountColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = AmountFontFamily
        )
    }
}

/** 主标题：分类 · 备注（设计稿「餐饮 · 午餐」样式）。 */
private fun buildExpenseTitle(expense: Expense): String {
    val note = expense.note?.trim() ?: ""
    return if (note.isEmpty()) expense.category else "${expense.category} · $note"
}

private fun buildExpenseSubtitle(expense: Expense): String {
    val time = expense.date?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(it) } ?: ""
    val tags = expense.tags?.trim() ?: ""
    val builder = StringBuilder(time)
    if (tags.isNotEmpty()) {
        for (tag in tags.split(",")) {
            val trimmed = tag.trim()
            if (trimmed.isNotEmpty()) {
                builder.append("  #").append(trimmed)
            }
        }
    }
    return builder.toString()
}

/** combinedClickable 需要 ExperimentalFoundationApi，统一封装减少注解散布。 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompatible(
        onClick: () -> Unit,
        onLongClick: () -> Unit
): Modifier = this.combinedClickable(onClick = onClick, onLongClick = onLongClick)

@Composable
private fun EmptyListView() {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
    ) {
        Text(
                stringResource(R.string.details_empty_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
        )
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
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
        ) {
            Column {
                Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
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
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                    )
                    Text(
                            formatAmountTextForDisplay(state.amountText),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                    )
                }
                if (state.fullEdit) {
                    Row(
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                                timeFormat.format(state.date),
                                modifier = Modifier
                                        .weight(1f)
                                        .clickable(onClick = onPickTime),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                        )
                        Text(
                                if (state.note.isBlank()) stringResource(R.string.add_note_hint)
                                else stringResource(R.string.note_prefix, state.note.trim()),
                                modifier = Modifier
                                        .weight(1f)
                                        .clickable(onClick = onEditNote),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End
                        )
                    }
                    LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp
                            ),
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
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
                    .clickable(onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
                modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                                if (selected) colorResource(R.color.categorySelected)
                                else colorResource(R.color.surfaceMuted)
                        )
        ) {
            IconRes(
                    category.iconResId,
                    modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                    contentDescription = category.name
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
                category.name,
                color = if (selected) colorResource(R.color.primaryDark)
                else MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp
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
    val detailText = stringResource(
            R.string.expense_detail_template,
            dateFormat.format(expense.date ?: Date()),
            expense.category,
            typeLabel,
            String.format(Locale.getDefault(), "%.2f", expense.amount),
            expense.note?.trim()?.ifEmpty { stringResource(R.string.common_none) }
                    ?: stringResource(R.string.common_none),
            expense.tags?.trim()?.ifEmpty { stringResource(R.string.common_none) }
                    ?: stringResource(R.string.common_none)
    )
    AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.expense_detail_title)) },
            text = {
                Column(
                        modifier = Modifier
                                .fillMaxWidth()
                                .verticalScrollCompat(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                            detailText,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp
                    )
                    if (detail.receipts.isNotEmpty()) {
                        detail.receipts.chunked(3).forEachIndexed { rowIndex, rowImages ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowImages.forEach { image ->
                                    UriImage(
                                            uri = image.uri,
                                            modifier = Modifier
                                                    .weight(1f)
                                                    .height(90.dp)
                                                    .clip(RoundedCornerShape(8.dp))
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
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.confirm)) }
            }
    )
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
            title = { Text(title) },
            text = {
                OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text(placeholder) },
                        singleLine = singleLine,
                        minLines = minLines,
                        modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = { onConfirm(text.trim()) }) {
                    Text(stringResource(R.string.confirm))
                }
            }
    )
}
