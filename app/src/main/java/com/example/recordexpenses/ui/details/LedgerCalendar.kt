package com.example.recordexpenses.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.ui.theme.ExpenseRed
import com.example.recordexpenses.ui.theme.IncomeGreen
import java.util.Calendar
import java.util.GregorianCalendar

internal class LedgerMonth(val year: Int, val month: Int, entries: List<Expense>) {
    private val first = GregorianCalendar(year, month, 1)
    val offset = (first[Calendar.DAY_OF_WEEK] + 5) % 7
    val length = first.getActualMaximum(Calendar.DAY_OF_MONTH)
    val records = buildMap<Int, MutableList<Expense>> {
        val cursor = first.clone() as Calendar
        for (entry in entries) {
            cursor.time = entry.date ?: continue
            if (cursor[Calendar.YEAR] == year && cursor[Calendar.MONTH] == month) {
                getOrPut(cursor[Calendar.DAY_OF_MONTH]) { mutableListOf() }.add(entry)
            }
        }
    }
    fun timestamp(day: Int, now: Calendar): Long {
        require(day in 1..length)
        return (now.clone() as Calendar).apply { set(year, month, day) }.timeInMillis
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerCalendar(year: Int, month: Int, entries: List<Expense>, hidden: Boolean,
                            writable: Boolean, dismiss: () -> Unit, record: (Long) -> Unit) {
    val grid = remember(year, month, entries) { LedgerMonth(year, month, entries) }
    val now = GregorianCalendar()
    val today = if (now[Calendar.YEAR] == year && now[Calendar.MONTH] == month) now[Calendar.DAY_OF_MONTH] else null
    var selected by remember(year, month) { mutableIntStateOf(today ?: grid.records.keys.maxOrNull() ?: 1) }
    val rows = grid.records[selected].orEmpty()
    val summary = remember(rows) { groupDetailsRows(rows).firstOrNull() as? DetailsRow.GroupHeader }
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${year}年${month + 1}月", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("记账 ${grid.records.size} 天", color = colors.onSurfaceVariant)
                    TextButton(onClick = dismiss) { Text("关闭") }
                }
                Row {
                    "一二三四五六日".forEach {
                        Box(Modifier.weight(1f).height(32.dp), contentAlignment = Alignment.Center) {
                            Text(it.toString(), color = colors.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                }
                for (week in 0 until (grid.offset + grid.length + 6) / 7) {
                    Row {
                        for (column in 0..6) {
                            val day = week * 7 + column - grid.offset + 1
                            val records = grid.records[day].orEmpty()
                            val active = selected == day
                            Box(Modifier.weight(1f).height(50.dp).padding(1.dp)
                                .background(if (active) colors.primaryContainer else colors.surface, RoundedCornerShape(12.dp))
                                .clickable(enabled = day in 1..grid.length) { selected = day },
                                contentAlignment = Alignment.Center) {
                                if (day in 1..grid.length) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (today == day) "今" else day.toString(),
                                        fontWeight = if (active || day == today) FontWeight.Bold else FontWeight.Normal,
                                        color = if (active) colors.onPrimaryContainer else colors.onSurface)
                                    Row(Modifier.height(8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        if (records.isNotEmpty() && hidden) Dot(colors.onSurfaceVariant)
                                        else listOf(ExpenseRed, IncomeGreen, colors.outline).forEachIndexed { type, tint ->
                                            if (records.any { it.type == type }) Dot(tint)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${month + 1}月${selected}日 · ${rows.size} 笔", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    val isFutureDay = year > now[Calendar.YEAR] ||
                        (year == now[Calendar.YEAR] && (month > now[Calendar.MONTH] ||
                            (month == now[Calendar.MONTH] && selected > now[Calendar.DAY_OF_MONTH])))
                    if (writable && !isFutureDay) {
                        FilledTonalButton(onClick = { record(grid.timestamp(selected, GregorianCalendar())) }) {
                            Text("记到这天")
                        }
                    }
                }
                if (!hidden && summary != null) {
                    Text("支出 ${formatAmountWithComma(summary.expenseTotal)}   收入 ${formatAmountWithComma(summary.incomeTotal)}",
                        Modifier.padding(vertical = 6.dp), color = colors.onSurfaceVariant, fontSize = 13.sp)
                }
                if (rows.isEmpty()) Text("这天没有流水", Modifier.padding(vertical = 14.dp), color = colors.onSurfaceVariant)
            }
            items(rows, key = { it.id }) { entry ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(listOfNotNull(entry.category, entry.note?.takeIf { it.isNotBlank() && !hidden }).joinToString(" · "),
                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val prefix = when (entry.type) { 0 -> "-"; 1 -> "+"; else -> "转账 " }
                    Text(if (hidden) "****" else prefix + formatAmountWithComma(entry.amount),
                        color = when { hidden -> colors.onSurfaceVariant; entry.type == 0 -> ExpenseRed
                            entry.type == 1 -> IncomeGreen; else -> colors.onSurface })
                }
            }
        }
    }
}

@Composable
private fun Dot(tint: androidx.compose.ui.graphics.Color) {
    Spacer(Modifier.size(5.dp).background(tint, CircleShape))
}
