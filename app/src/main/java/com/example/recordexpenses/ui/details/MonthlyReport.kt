package com.example.recordexpenses.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.ui.theme.AmountFontFamily
import java.math.BigDecimal
import java.util.Locale

internal class SpendingReport(grid: LedgerMonth) {
    val categories = mutableMapOf<String, Long>()
    val daily = LongArray(grid.length)
    var count = 0
        private set
    init {
        grid.records.forEach { (day, entries) ->
            for (entry in entries) {
                if (entry.type != 0) continue
                val key = entry.category?.takeIf { it.isNotBlank() } ?: "未分类"
                categories[key] = Math.addExact(categories[key] ?: 0L, entry.amountCents)
                daily[day - 1] = Math.addExact(daily[day - 1], entry.amountCents)
                count++
            }
        }
    }
    val total = daily.fold(0L, Math::addExact)
    val peak = daily.indices.maxByOrNull { daily[it] } ?: 0
    val top = categories.entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }
        .thenBy { it.key }).take(5)
}

private fun amount(cents: Long) = String.format(Locale.CHINA, "¥%,.2f", BigDecimal.valueOf(cents, 2))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MonthlyReport(year: Int, month: Int, entries: List<Expense>, dismiss: () -> Unit) {
    val data = remember(year, month, entries) { SpendingReport(LedgerMonth(year, month, entries)) }
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${year}年${month + 1}月 · 消费月报", Modifier.weight(1f),
                    fontWeight = FontWeight.Bold, fontSize = 20.sp)
                TextButton(onClick = dismiss) { Text("关闭") }
            }
            if (data.total <= 0) {
                Text("本月暂无支出，收入和转账不计入消费。", Modifier.padding(vertical = 24.dp))
                return@Column
            }
            Surface(shape = RoundedCornerShape(20.dp), color = colors.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("支出 ${data.count} 笔 · ${data.daily.count { it > 0 }} 天有消费", fontSize = 13.sp)
                    Text(
                        amount(data.total),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        fontFamily = AmountFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 28.sp,
                        maxLines = 1
                    )
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).height(68.dp),
                        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        data.daily.forEachIndexed { index, value ->
                            val ratio = value.toFloat() / data.daily[data.peak]
                            val tint = colors.onPrimaryContainer.copy(alpha = when {
                                index == data.peak -> 1f
                                value > 0 -> .55f
                                else -> .14f
                            })
                            Box(Modifier.weight(1f).fillMaxHeight(ratio.coerceAtLeast(.045f))
                                .background(tint, RoundedCornerShape(4.dp)))
                        }
                    }
                    Text("单日最高   ${month+1}月${data.peak+1}日   ${amount(data.daily[data.peak])}",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text("主要支出分类", Modifier.padding(top = 20.dp, bottom = 6.dp), fontWeight = FontWeight.Bold)
            data.top.forEachIndexed { index, (name, cents) ->
                val ratio = cents.toFloat() / data.total
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("0${index + 1}", fontWeight = FontWeight.Bold, color = colors.primary)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            name,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(Modifier.padding(top = 5.dp).height(5.dp).fillMaxWidth()
                            .background(colors.surfaceVariant, RoundedCornerShape(4.dp))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(ratio.coerceIn(0f, 1f))
                                .background(colors.primary, RoundedCornerShape(4.dp)))
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(amount(cents), fontFamily = AmountFontFamily, fontWeight = FontWeight.Bold)
                        Text(String.format(Locale.CHINA, "%.1f%%", ratio * 100), fontSize = 12.sp,
                            color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
