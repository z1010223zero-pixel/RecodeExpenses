package com.example.recordexpenses.ui.charts

import android.view.ViewGroup.LayoutParams
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.recordexpenses.R
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.ui.theme.AmountFontFamily
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter

private val ChartLineColor = Color(0xFFF3B700)
private val ChartPointColor = Color(0xFFD39C00)

private val typeTabLabels = listOf(0 to "支出", 1 to "收入")
private val periodTabLabels = listOf(
        ExpenseRepository.PERIOD_WEEK to "周",
        ExpenseRepository.PERIOD_MONTH to "月",
        ExpenseRepository.PERIOD_YEAR to "年"
)

/** 图表页（Compose + M3）：类型/周期切换、趋势图（MPAndroidChart 互操作）、环比、Top5 与排行榜。 */
@Composable
fun ChartsScreen(
    currentType: Int,
    currentPeriod: Int,
    chartData: ExpenseRepository.ChartData?,
    errorText: String?,
    onSwitchType: (Int) -> Unit,
    onSwitchPeriod: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                stringResource(R.string.charts),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                typeTabLabels.forEach { (type, label) ->
                    TabChip(
                        label = label,
                        selected = currentType == type,
                        onClick = { onSwitchType(type) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                periodTabLabels.forEach { (period, label) ->
                    TabChip(
                        label = label,
                        selected = currentPeriod == period,
                        onClick = { onSwitchPeriod(period) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (errorText != null) {
            item {
                Text(
                    errorText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        chartData?.let { data ->
            item { SummaryCard(currentType, data) }
            item { TrendChartCard(currentType, data) }
            item { TopSpendDaysCard(data) }
            item { RankingCard(currentType, data) }
        }
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            label,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SummaryCard(currentType: Int, data: ExpenseRepository.ChartData) {
    val typeLabel = if (currentType == ExpenseRepository.TYPE_EXPENSE) "支出" else "收入"
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("总$typeLabel", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "¥" + String.format("%,.2f", data.totalAmount),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = AmountFontFamily
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("平均值", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "¥" + String.format("%,.2f", data.averageAmount),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = AmountFontFamily
                    )
                }
            }
            if (data.previousTotalAmount > 0) {
                Spacer(Modifier.height(8.dp))
                val change = data.totalAmount - data.previousTotalAmount
                val percent = change / data.previousTotalAmount * 100
                // 颜色按方向语义区分：支出增加或收入减少才是坏消息（红），反之绿色
                val isBadNews = if (currentType == ExpenseRepository.TYPE_INCOME) {
                    change < 0
                } else {
                    change > 0
                }
                Text(
                    String.format("较上期 %s%.2f（%+.1f%%）",
                            if (change >= 0) "↑" else "↓", Math.abs(change), percent),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isBadNews) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

@Composable
private fun TrendChartCard(currentType: Int, data: ExpenseRepository.ChartData) {
    val chartLineColor = ChartLineColor
    val chartPointColor = ChartPointColor
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.toArgb()
    // DataSet 只在数据/类型变化时重建：AndroidView.update 每次重组都会进，
    // 在里面无条件 new LineDataSet 会让图表反复重算
    val lineData = remember(data.points, currentType) {
        val entries = data.points.mapIndexed { index, point ->
            Entry(index.toFloat(), point.amount.toFloat())
        }
        val dataSet = LineDataSet(entries,
                if (currentType == ExpenseRepository.TYPE_EXPENSE) "支出趋势" else "收入趋势")
        dataSet.setColor(chartLineColor.toArgb())
        dataSet.setCircleColor(chartPointColor.toArgb())
        dataSet.lineWidth = 2f
        dataSet.circleRadius = 3f
        dataSet.setDrawCircleHole(false)
        dataSet.valueTextColor = labelColor
        dataSet.valueTextSize = 10f
        LineData(dataSet)
    }
    val labels = remember(data.points) { data.points.map { it.label } }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (currentType == ExpenseRepository.TYPE_EXPENSE) "支出趋势" else "收入趋势",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                factory = { context ->
                    LineChart(context).apply {
                        description.isEnabled = false
                        setNoDataText("暂无账单")
                        setTouchEnabled(true)
                        setDragEnabled(false)
                        setScaleEnabled(false)
                        setPinchZoom(false)
                        setDrawGridBackground(false)
                        setExtraOffsets(8f, 8f, 8f, 8f)
                        legend.verticalAlignment =
                                com.github.mikephil.charting.components.Legend.LegendVerticalAlignment.TOP
                        legend.horizontalAlignment =
                                com.github.mikephil.charting.components.Legend.LegendHorizontalAlignment.RIGHT
                        legend.textColor = labelColor
                        xAxis.position = XAxis.XAxisPosition.BOTTOM
                        xAxis.setDrawGridLines(false)
                        xAxis.granularity = 1f
                        xAxis.textColor = labelColor
                        axisLeft.setDrawGridLines(true)
                        axisLeft.gridColor = gridColor
                        axisLeft.textColor = labelColor
                        axisRight.isEnabled = false
                    }
                },
                update = { chart ->
                    if (chart.data !== lineData) {
                        chart.data = lineData
                        chart.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
                        chart.invalidate()
                    }
                }
            )
        }
    }
}

@Composable
private fun TopSpendDaysCard(data: ExpenseRepository.ChartData) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("高消费日 Top 5", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            if (data.topSpendDays.isEmpty()) {
                Text("暂无支出记录", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                data.topSpendDays.forEach { day ->
                    Row(
                        Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(day.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            String.format("%,.2f", day.amount),
                            fontFamily = AmountFontFamily,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RankingCard(currentType: Int, data: ExpenseRepository.ChartData) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (currentType == ExpenseRepository.TYPE_EXPENSE) "支出排行榜" else "收入排行榜",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            if (data.rankings.isEmpty()) {
                Text("暂无数据", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                data.rankings.forEachIndexed { index, item ->
                    Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = com.example.recordexpenses.ui.details.categoryColor(item.category),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                com.example.recordexpenses.ui.common.IconRes(
                                    item.iconResId,
                                    modifier = Modifier.size(18.dp),
                                    contentDescription = item.category,
                                    tint = Color.White
                                )
                            }
                        }
                        Spacer(Modifier.size(12.dp))
                        Text(item.category, modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${index + 1}  " + String.format("%,.2f", item.amount) +
                                    "  " + String.format("%.1f%%", item.percentage),
                            fontFamily = AmountFontFamily,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (index != data.rankings.size - 1) {
                        HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}
