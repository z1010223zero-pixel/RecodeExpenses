package com.example.recordexpenses.ui.charts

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.R
import com.example.recordexpenses.ui.common.CategoryBadge
import com.example.recordexpenses.ui.common.resolveCategoryVisual
import com.example.recordexpenses.ui.theme.AmountFontFamily
import com.example.recordexpenses.ui.theme.ExpenseRed
import com.example.recordexpenses.ui.theme.IncomeGreen
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter

private val ChartExpenseColor = Color(0xFFF59E0B)
private val ChartExpensePointColor = Color(0xFFD97706)
private val ChartIncomeColor = Color(0xFF10B981)
private val ChartIncomePointColor = Color(0xFF059669)

private val typeTabLabels = listOf(0 to "支出分析", 1 to "收入分析")
private val periodTabLabels = listOf(
        ExpenseRepository.PERIOD_WEEK to "本周",
        ExpenseRepository.PERIOD_MONTH to "本月",
        ExpenseRepository.PERIOD_YEAR to "本年"
)

/**
 * 图表页（现代数据看板升级版）：
 * 分段胶囊筛选器 + 环比徽标总览卡 + 渐变填充折线图 + 排名徽标 Top5 + 带彩色进度条的分类排行榜。
 */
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.charts),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                // 收支分段胶囊
                SegmentedRow(
                    options = typeTabLabels,
                    selectedKey = currentType,
                    onSelect = onSwitchType,
                    modifier = Modifier.width(172.dp)
                )
            }
        }
        item {
            SegmentedRow(
                options = periodTabLabels,
                selectedKey = currentPeriod,
                onSelect = onSwitchPeriod,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (errorText != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        errorText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
        chartData?.let { data ->
            item { SummaryCard(currentType, data) }
            item { TrendChartCard(currentType, data) }
            if (currentType == ExpenseRepository.TYPE_EXPENSE) {
                item { TopSpendDaysCard(data) }
            }
            item { RankingCard(currentType, data) }
        }
    }
}

@Composable
private fun SegmentedRow(
    options: List<Pair<Int, String>>,
    selectedKey: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.height(42.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (key, label) ->
                val selected = key == selectedKey
                val bg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    label = "segBg"
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    shadowElevation = if (selected) 1.5.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(key) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(currentType: Int, data: ExpenseRepository.ChartData) {
    val isExpense = currentType == ExpenseRepository.TYPE_EXPENSE
    val typeLabel = if (isExpense) "支出" else "收入"
    val accentColor = if (isExpense) ExpenseRed else IncomeGreen

    ChartCardContainer {
        Column(Modifier.padding(20.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "本期总$typeLabel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "¥" + String.format("%,.2f", data.totalAmount),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        fontFamily = AmountFontFamily
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "单笔均值",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "¥" + String.format("%,.2f", data.averageAmount),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = AmountFontFamily
                    )
                }
            }
            if (data.previousTotalAmount > 0) {
                Spacer(Modifier.height(12.dp))
                val change = data.totalAmount - data.previousTotalAmount
                val percent = change / data.previousTotalAmount * 100
                // 颜色按方向语义区分：支出增加或收入减少才是坏消息（红），反之绿色
                val isBadNews = if (currentType == ExpenseRepository.TYPE_INCOME) {
                    change < 0
                } else {
                    change > 0
                }
                val badgeBg = if (isBadNews) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                val badgeFg = if (isBadNews) ExpenseRed else IncomeGreen

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeBg
                ) {
                    Text(
                        String.format(
                            "环比上期 %s ¥%,.2f（%+.1f%%）",
                            if (change >= 0) "↑" else "↓",
                            Math.abs(change),
                            percent
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendChartCard(currentType: Int, data: ExpenseRepository.ChartData) {
    val isExpense = currentType == ExpenseRepository.TYPE_EXPENSE
    val chartLineColor = if (isExpense) ChartExpenseColor else ChartIncomeColor
    val chartPointColor = if (isExpense) ChartExpensePointColor else ChartIncomePointColor
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.toArgb()

    // DataSet 只在数据/类型变化时重建：AndroidView.update 每次重组都会进
    val lineData = remember(data.points, currentType) {
        val entries = data.points.mapIndexed { index, point ->
            Entry(index.toFloat(), point.amount.toFloat())
        }
        val dataSet = LineDataSet(
            entries,
            if (isExpense) "支出趋势" else "收入趋势"
        )
        dataSet.color = chartLineColor.toArgb()
        dataSet.setCircleColor(chartPointColor.toArgb())
        dataSet.lineWidth = 2.4f
        dataSet.circleRadius = 3.2f
        dataSet.setDrawCircleHole(false)
        dataSet.setDrawFilled(true)
        dataSet.fillColor = chartLineColor.toArgb()
        dataSet.fillAlpha = 35
        dataSet.valueTextColor = labelColor
        dataSet.valueTextSize = 9.5f
        LineData(dataSet)
    }
    val labels = remember(data.points) { data.points.map { it.label } }

    ChartCardContainer {
        Column(Modifier.padding(18.dp)) {
            Text(
                if (isExpense) "支出趋势" else "收入趋势",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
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
                        legend.verticalAlignment = Legend.LegendVerticalAlignment.TOP
                        legend.horizontalAlignment = Legend.LegendHorizontalAlignment.RIGHT
                        legend.textColor = labelColor
                        xAxis.position = XAxis.XAxisPosition.BOTTOM
                        xAxis.setDrawGridLines(false)
                        xAxis.granularity = 1f
                        xAxis.textColor = labelColor
                        axisLeft.setDrawGridLines(true)
                        axisLeft.gridColor = gridColor
                        axisLeft.textColor = labelColor
                        axisLeft.axisMinimum = 0f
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
    val maxSpend = remember(data.topSpendDays) {
        data.topSpendDays.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
    }
    ChartCardContainer {
        Column(Modifier.padding(18.dp)) {
            Text(
                stringResource(R.string.chart_top_spend_days),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
            if (data.topSpendDays.isEmpty()) {
                Text(
                    "暂无支出记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                data.topSpendDays.forEachIndexed { index, day ->
                    val ratio = (day.amount / maxSpend).toFloat().coerceIn(0.05f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (index < 3) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    "${index + 1}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (index < 3) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            day.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.width(54.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .padding(horizontal = 8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Text(
                            "¥" + String.format("%,.2f", day.amount),
                            fontFamily = AmountFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RankingCard(currentType: Int, data: ExpenseRepository.ChartData) {
    ChartCardContainer {
        Column(Modifier.padding(18.dp)) {
            Text(
                if (currentType == ExpenseRepository.TYPE_EXPENSE) "支出分类占比" else "收入分类占比",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
            if (data.rankings.isEmpty()) {
                Text(
                    "暂无分类统计数据",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                data.rankings.forEachIndexed { index, item ->
                    val style = resolveCategoryVisual(item.category, item.iconResId)
                    val progress = (item.percentage / 100.0).toFloat().coerceIn(0.03f, 1f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryBadge(
                                categoryName = item.category,
                                iconResId = item.iconResId,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        item.category,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = style.containerColor
                                    ) {
                                        Text(
                                            String.format("%.1f%%", item.percentage),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = style.iconColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        "¥" + String.format("%,.2f", item.amount),
                                        fontFamily = AmountFontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(Modifier.height(7.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(style.iconColor)
                                    )
                                }
                            }
                        }
                    }
                    if (index != data.rankings.size - 1) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartCardContainer(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 1.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        content()
    }
}
