package com.example.recordexpenses.ui.bill

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import com.example.recordexpenses.domain.MoneyMath
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import java.util.Locale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.R
import com.example.recordexpenses.ui.common.PageHeader
import com.example.recordexpenses.ui.theme.AmountFontFamily
import com.example.recordexpenses.ui.theme.ExpenseRed
import com.example.recordexpenses.ui.theme.IncomeGreen
import com.example.recordexpenses.ui.details.formatAmountWithComma

@Composable
fun BillScreen(
        selectedYear: Int,
        isMonthBill: Boolean,
        rows: List<ExpenseRepository.BillRow>,
        summary: ExpenseRepository.BillSummary?,
        hidden: Boolean,
        failed: Boolean,
        retry: () -> Unit,
        onSelect: (ExpenseRepository.BillRow) -> Unit,
        onBack: () -> Unit,
        onPickYear: () -> Unit,
        onSwitchMode: (Boolean) -> Unit
) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        val colors = MaterialTheme.colorScheme
        PageHeader(title = "账单", onBack = onBack)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isMonthBill) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onPickYear)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${selectedYear}年",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1
                        )
                        Icon(
                            Icons.Outlined.ArrowDropDown,
                            null,
                            modifier = Modifier.size(18.dp),
                            tint = colors.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Surface(shape = RoundedCornerShape(12.dp), color = colors.surfaceVariant) {
                Row(Modifier.width(136.dp).height(38.dp).padding(3.dp)) {
                    ModePill(stringResource(R.string.month_bill), isMonthBill, Modifier.weight(1f)) { onSwitchMode(true) }
                    ModePill(stringResource(R.string.year_bill), !isMonthBill, Modifier.weight(1f)) { onSwitchMode(false) }
                }
            }
        }
        if (summary == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (failed) TextButton(onClick = retry) { Text("加载失败，点击重试") }
                else androidx.compose.material3.CircularProgressIndicator()
            }
            return@Column
        }
        val mask = stringResource(R.string.amount_hidden_mask)
        fun amount(value: Double) = if (hidden) mask else formatAmountWithComma(value)
        val ink = colors.onPrimaryContainer
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .background(colors.primaryContainer, RoundedCornerShape(18.dp)).padding(16.dp)) {
            Text(if (isMonthBill) "${selectedYear} 年结余" else "历年累计结余",
                color = ink, fontSize = 13.sp)
            Text(amount(summary.balance), Modifier.horizontalScroll(rememberScrollState()),
                color = ink, fontSize = 29.sp, fontFamily = AmountFontFamily, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Text("收入  ${amount(summary.income)}", color = ink, fontSize = 14.sp)
                Text("支出  ${amount(summary.expense)}", color = ink, fontSize = 14.sp)
            }
        }
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.details_empty_hint), color = colors.onSurfaceVariant)
            }
        } else {
            BillTable(rows, isMonthBill, hidden, onSelect)
        }
    }
}

@Composable
private fun BillTable(
    rows: List<ExpenseRepository.BillRow>,
    monthly: Boolean,
    hidden: Boolean,
    onSelect: (ExpenseRepository.BillRow) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val mask = stringResource(R.string.amount_hidden_mask)
    val cells = androidx.compose.runtime.remember(rows, hidden, mask, Locale.getDefault()) {
        rows.map { row ->
            listOf(row.income, row.expense, MoneyMath.subtractExact(row.income, row.expense))
                .map { if (hidden) mask else formatAmountWithComma(it) }
        }
    }
    val style = TextStyle(fontFamily = AmountFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val minColumn = androidx.compose.runtime.remember(cells, measure, density) {
        val pixels = cells.maxOf { line -> line.maxOf { measure.measure(it, style).size.width } }
        with(density) { pixels.toDp() + 12.dp }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val labelWidth = if (monthly) 44.dp else 62.dp
        val col = maxOf(minColumn, (maxWidth - labelWidth - 18.dp) / 3)
        // Keep the headings aligned when large amounts require horizontal scrolling.
        Column(Modifier.horizontalScroll(rememberScrollState()).width(labelWidth + col * 3 + 18.dp)) {
            Row(Modifier.padding(vertical = 13.dp)) {
                Text(if (monthly) "月份" else "年份", Modifier.width(labelWidth), fontSize = 12.sp, color = colors.onSurfaceVariant)
                listOf("收入", "支出", "结余").forEach {
                    Text(it, Modifier.width(col), textAlign = TextAlign.End, fontSize = 12.sp, color = colors.onSurfaceVariant)
                }
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 36.dp)) {
                items(rows.size, key = { rows[it].label }) { index ->
                    val row = rows[index]
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = .55f))
                    Row(Modifier.fillMaxWidth().clickable { onSelect(row) }.padding(vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(row.label, Modifier.width(labelWidth), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        cells[index].forEachIndexed { position, value ->
                            val tint = when {
                                hidden || position != 2 -> colors.onSurface
                                row.income > row.expense -> IncomeGreen
                                row.income < row.expense -> ExpenseRed
                                else -> colors.onSurfaceVariant
                            }
                            Text(value, Modifier.width(col), style = style, textAlign = TextAlign.End, color = tint)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, if (monthly) "查看明细" else "查看月账单",
                            Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        label = "billModeBg"
    )
    Surface(
            shape = RoundedCornerShape(12.dp),
            color = bg,
            shadowElevation = if (selected) 1.5.dp else 0.dp,
            modifier = modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                    label,
                    color = if (selected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1
            )
        }
    }
}
