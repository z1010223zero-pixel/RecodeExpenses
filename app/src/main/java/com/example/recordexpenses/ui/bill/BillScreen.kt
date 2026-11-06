package com.example.recordexpenses.ui.bill

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.DateRange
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
import java.util.Locale

/**
 * 账单页（现代卡片升级版）：
 * 标题行 + 年份选择器、双栏收支结余大卡、分段胶囊切换、月/年度独立账单行卡片。
 */
@Composable
fun BillScreen(
        selectedYear: Int,
        isMonthBill: Boolean,
        rows: List<ExpenseRepository.BillRow>,
        summary: ExpenseRepository.BillSummary?,
        onPickYear: () -> Unit,
        onSwitchMode: (Boolean) -> Unit
) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        PageHeader(title = stringResource(R.string.details_action_bill)) {
            Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onPickYear)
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
                            "${selectedYear}年",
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

        // 年度/累计结余大卡
        Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
        ) {
            Column(
                    modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
            ) {
                Text(
                        stringResource(if (isMonthBill) R.string.year_balance else R.string.total_balance),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                val balance = summary?.balance ?: 0.0
                val displayBalance = if (Math.abs(balance) < 0.005) 0.0 else balance
                Text(
                        (if (displayBalance >= 0) "+¥" else "-¥") + String.format(
                                Locale.getDefault(), "%,.2f", Math.abs(displayBalance)),
                        color = if (displayBalance >= 0) IncomeGreen else ExpenseRed,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = AmountFontFamily
                )
                Spacer(Modifier.height(14.dp))
                if (summary != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    stringResource(R.string.total_income),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "+¥" + String.format(Locale.getDefault(), "%,.2f", summary.income),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IncomeGreen,
                                    fontFamily = AmountFontFamily
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    stringResource(R.string.total_expense),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "-¥" + String.format(Locale.getDefault(), "%,.2f", summary.expense),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ExpenseRed,
                                    fontFamily = AmountFontFamily
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 月账单 / 年账单 分段切换器
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(44.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModePill(
                        stringResource(R.string.month_bill),
                        selected = isMonthBill,
                        modifier = Modifier.weight(1f)
                ) { onSwitchMode(true) }
                ModePill(
                        stringResource(R.string.year_bill),
                        selected = !isMonthBill,
                        modifier = Modifier.weight(1f)
                ) { onSwitchMode(false) }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                        stringResource(R.string.details_empty_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rows, key = { it.label }) { row ->
                    val rowBalance = row.income - row.expense
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        shadowElevation = 0.5.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.width(64.dp)
                            ) {
                                Text(
                                        row.label,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                        stringResource(
                                                R.string.details_income_amount,
                                                String.format(Locale.getDefault(), "%,.2f", row.income)
                                        ),
                                        color = IncomeGreen,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = AmountFontFamily
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                        stringResource(
                                                R.string.details_expense_amount,
                                                String.format(Locale.getDefault(), "%,.2f", row.expense)
                                        ),
                                        color = ExpenseRed,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = AmountFontFamily
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "结余",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    (if (rowBalance >= 0) "+¥" else "-¥") +
                                            String.format(Locale.getDefault(), "%,.2f", Math.abs(rowBalance)),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = AmountFontFamily,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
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
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center
            )
        }
    }
}
