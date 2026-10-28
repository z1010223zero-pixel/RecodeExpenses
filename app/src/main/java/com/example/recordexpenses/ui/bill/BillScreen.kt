package com.example.recordexpenses.ui.bill

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

private val IncomeColor = Color(0xFF1F8A70)
private val ExpenseColor = Color(0xFFD64545)

/**
 * 账单页（Ivy 风格）：标题行 + 年份胶囊、结余大卡、月/年账单切换胶囊、月度收支列表。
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
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                            .padding(end = 12.dp)
                            .clickable(onClick = onPickYear)
            ) {
                Text(
                        "${selectedYear}年",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
        ) {
            Column(
                    modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
            ) {
                Text(
                        stringResource(if (isMonthBill) R.string.year_balance else R.string.total_balance),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                )
                Spacer(Modifier.height(6.dp))
                val balance = summary?.balance ?: 0.0
                Text(
                        (if (balance >= 0) "+" else "") + String.format(
                                java.util.Locale.getDefault(), "%,.2f", balance),
                        color = if (balance >= 0) IncomeColor else ExpenseColor,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = AmountFontFamily
                )
                Spacer(Modifier.height(10.dp))
                if (summary != null) {
                    Text(
                            stringResource(
                                    if (isMonthBill) R.string.bill_summary_year else R.string.bill_summary_total,
                                    String.format(java.util.Locale.getDefault(), "%,.2f", summary.income),
                                    String.format(java.util.Locale.getDefault(), "%,.2f", summary.expense)
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 20.dp)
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

        Spacer(Modifier.height(16.dp))
        Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .weight(1f)
        ) {
            if (rows.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                            stringResource(R.string.details_empty_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 20.dp, vertical = 10.dp
                        )
                ) {
                    items(rows, key = { it.label }) { row ->
                        Row(
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                    row.label,
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                        stringResource(
                                                R.string.details_income_amount,
                                                String.format(java.util.Locale.getDefault(), "%,.2f", row.income)
                                        ),
                                        color = IncomeColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = AmountFontFamily
                                )
                                Text(
                                        stringResource(
                                                R.string.details_expense_amount,
                                                String.format(java.util.Locale.getDefault(), "%,.2f", row.expense)
                                        ),
                                        color = ExpenseColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = AmountFontFamily
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
            border = if (selected) null else androidx.compose.foundation.BorderStroke(
                    1.dp, MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
                label,
                color = if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
        )
    }
}
