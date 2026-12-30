package com.example.recordexpenses.ui.charts

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.TextButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import com.example.recordexpenses.ui.details.formatAmountWithComma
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.example.recordexpenses.StatsRepository
import com.example.recordexpenses.ui.common.AccountBadge
import com.example.recordexpenses.ui.common.CategoryBadge
import com.example.recordexpenses.ui.common.resolveCategoryVisual
import com.example.recordexpenses.ui.theme.AmountFontFamily
import com.example.recordexpenses.ui.theme.ExpenseRed
import com.example.recordexpenses.ui.theme.IncomeGreen
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.PercentFormatter

private val ChartExpenseColor = Color(0xFFF59E0B)
private val ChartExpensePointColor = Color(0xFFD97706)
private val ChartIncomeColor = Color(0xFF10B981)
private val ChartIncomePointColor = Color(0xFF059669)

private val PieSlicePalette = listOf(
    Color(0xFFD97706),
    Color(0xFF2563EB),
    Color(0xFF059669),
    Color(0xFFE11D48),
    Color(0xFF7C3AED),
    Color(0xFF0891B2),
    Color(0xFF64748B)
)

private val typeTabLabels = listOf(0 to "支出分析", 1 to "收入分析")
private val periodTabLabels = listOf(
        ExpenseRepository.PERIOD_WEEK to "按周",
        ExpenseRepository.PERIOD_MONTH to "按月",
        ExpenseRepository.PERIOD_YEAR to "按年"
)

@Composable
fun ChartsScreen(
    currentType: Int,
    currentPeriod: Int,
    periodOffset: Int = 0,
    chartData: ExpenseRepository.ChartData?,
    errorText: String?,
    hidden: Boolean,
    onReveal: () -> Unit,
    onCurrent: () -> Unit,
    onRetry: () -> Unit,
    onSwitchType: (Int) -> Unit,
    onSwitchPeriod: (Int) -> Unit,
    onPreviousPeriod: () -> Unit = {},
    onNextPeriod: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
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
        item {
            PeriodNavigatorBar(
                periodLabel = chartData?.periodLabel ?: if (errorText != null) "暂无数据" else "加载中…",
                onCurrent = onCurrent,
                canGoNext = periodOffset < 0,
                onPrevious = onPreviousPeriod,
                onNext = onNextPeriod
            )
        }
        if (errorText != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onRetry)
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
        if (hidden) {
            item {
                TextButton(onClick = onReveal, modifier = Modifier.fillMaxWidth()) {
                    Text("金额已隐藏 · 临时查看图表")
                }
            }
        } else chartData?.let { data ->
            item { SummaryCard(currentType, data) }
            if (data.rankings.isEmpty()) {
                item {
                    Text("本期暂无" + if (currentType == ExpenseRepository.TYPE_EXPENSE) "支出" else "收入",
                        Modifier.fillMaxWidth().padding(vertical = 40.dp), textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (data.periodComparisons.any { it.amount > 0 }) {
                    item { PeriodComparisonCard(currentType, currentPeriod, data) }
                }
            } else {
                item { TrendChartCard(currentType, data) }
                if (data.periodComparisons.size >= 2) {
                    item { PeriodComparisonCard(currentType, currentPeriod, data) }
                }
                item { RankingCard(currentType, data) }
                if (data.rankings.size > 1 && data.totalAmount > 0) {
                    item { PieChartCard(currentType, data) }
                }
                if (currentType == ExpenseRepository.TYPE_EXPENSE) {
                    item { TopSpendDaysCard(data) }
                }
            }
        }
    }
}

@Composable
private fun PeriodNavigatorBar(
    periodLabel: String,
    onCurrent: () -> Unit,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "上一期",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                periodLabel,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (canGoNext) TextButton(onClick = onCurrent) { Text("回本期") }
            IconButton(
                onClick = onNext,
                enabled = canGoNext,
                modifier = Modifier
                    .size(36.dp)
                    .alpha(if (canGoNext) 1f else 0.3f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "下一期",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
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
        modifier = modifier.height(38.dp)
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
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "本期总$typeLabel · ${data.rankings.sumOf { it.records.size }} 笔",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "¥" + String.format(java.util.Locale.CHINA, "%,.2f", data.totalAmount),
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
                        "¥" + String.format(java.util.Locale.CHINA, "%,.2f", data.averageAmount),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = AmountFontFamily
                    )
                }
            }
            val totalCount = data.rankings.sumOf { it.records.size }
            val topCategory = data.rankings.firstOrNull()
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "共 $totalCount 笔",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    "笔均 ¥" + formatAmountWithComma(data.averageAmount),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = AmountFontFamily,
                    maxLines = 1
                )
                if (topCategory != null) {
                    Text(
                        String.format(
                            java.util.Locale.CHINA,
                            "首位 %s %.0f%%",
                            topCategory.category,
                            topCategory.percentage
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (data.previousTotalAmount > 0) {
                Spacer(Modifier.height(10.dp))
                val change = com.example.recordexpenses.domain.MoneyMath.subtractExact(data.totalAmount, data.previousTotalAmount)
                val percent = change / data.previousTotalAmount * 100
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
                            java.util.Locale.CHINA,
                            "环比上期 %s ¥%,.2f（%+.1f%%）",
                            when { change > 0 -> "↑"; change < 0 -> "↓"; else -> "持平" },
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
private fun PieChartCard(currentType: Int, data: ExpenseRepository.ChartData) {
    val isExpense = currentType == ExpenseRepository.TYPE_EXPENSE
    val onSurfaceArgb = MaterialTheme.colorScheme.onSurface.toArgb()
    val labelArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val surfaceArgb = MaterialTheme.colorScheme.surface.toArgb()

    val pieData = remember(data.rankings, currentType) {
        val topItems = data.rankings.take(6)
        val restAmount = data.rankings.drop(6).sumOf { it.amount }
        val entries = ArrayList<PieEntry>()
        val colors = ArrayList<Int>()
        topItems.forEachIndexed { idx, item ->
            entries.add(PieEntry(item.amount.toFloat(), item.category))
            colors.add(PieSlicePalette[idx % PieSlicePalette.size].toArgb())
        }
        if (restAmount > 0.0) {
            entries.add(PieEntry(restAmount.toFloat(), "其他"))
            colors.add(PieSlicePalette.last().toArgb())
        }
        val dataSet = PieDataSet(entries, "").apply {
            this.colors = colors
            sliceSpace = 2.5f
            valueTextColor = Color.White.toArgb()
            valueTextSize = 11f
        }
        PieData(dataSet).apply {
            setValueFormatter(PercentFormatter())
        }
    }
    val centerTitle = remember(data.totalAmount, currentType) {
        (if (isExpense) "总支出\n¥" else "总收入\n¥") + String.format("%,.0f", data.totalAmount)
    }

    ChartCardContainer {
        Column(Modifier.padding(18.dp)) {
            Text(
                if (isExpense) "支出结构占比" else "收入结构占比",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                factory = { context ->
                    PieChart(context).apply {
                        description.isEnabled = false
                        setUsePercentValues(true)
                        isDrawHoleEnabled = true
                        setHoleColor(surfaceArgb)
                        holeRadius = 60f
                        transparentCircleRadius = 64f
                        setDrawCenterText(true)
                        setCenterTextSize(13f)
                        setCenterTextColor(onSurfaceArgb)
                        setDrawEntryLabels(false)
                        legend.verticalAlignment = Legend.LegendVerticalAlignment.CENTER
                        legend.horizontalAlignment = Legend.LegendHorizontalAlignment.RIGHT
                        legend.orientation = Legend.LegendOrientation.VERTICAL
                        legend.setDrawInside(false)
                        legend.textColor = labelArgb
                        legend.textSize = 11.5f
                    }
                },
                update = { chart ->
                    chart.setHoleColor(surfaceArgb)
                    chart.setCenterTextColor(onSurfaceArgb)
                    chart.legend.textColor = labelArgb
                    chart.centerText = centerTitle
                    if (chart.data !== pieData) {
                        chart.data = pieData
                        chart.invalidate()
                    }
                }
            )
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

    var selected by remember(data) { mutableStateOf<ExpenseRepository.ChartPoint?>(null) }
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
        dataSet.setDrawValues(false)
        dataSet.setDrawHorizontalHighlightIndicator(false)
        LineData(dataSet)
    }
    val labels = remember(data.points) { data.points.map { it.label } }

    ChartCardContainer {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            var chartRef by remember { mutableStateOf<LineChart?>(null) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (isExpense) "支出趋势" else "收入趋势", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.weight(1f))
                val selectionText = selected?.let {
                    val period = if (it.label.endsWith("月")) it.label else it.label + "日"
                    "$period · ${it.count}笔 · ¥${formatAmountWithComma(it.amount)}"
                } ?: "轻点折线查看详情"
                Text(
                    selectionText,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = selected != null) {
                            selected = null
                            chartRef?.highlightValues(null)
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    fontSize = 12.sp,
                    color = if (selected != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (selected != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(144.dp),
                factory = { context ->
                    LineChart(context).apply {
                        chartRef = this
                        description.isEnabled = false
                        setNoDataText("暂无账单")
                        setTouchEnabled(true)
                        setDragEnabled(false)
                        setScaleEnabled(false)
                        setPinchZoom(false)
                        isDoubleTapToZoomEnabled = false
                        legend.isEnabled = false
                        xAxis.setAvoidFirstLastClipping(true)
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
                        chart.highlightValues(null)
                        chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                            override fun onValueSelected(e: Entry, h: Highlight) {
                                selected = data.points.getOrNull(e.x.toInt())
                            }
                            override fun onNothingSelected() { selected = null }
                        })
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
private fun PeriodComparisonCard(
    currentType: Int,
    currentPeriod: Int,
    data: ExpenseRepository.ChartData
) {
    val items = data.periodComparisons
    if (items.isEmpty()) return
    val isExpense = currentType == ExpenseRepository.TYPE_EXPENSE
    val barBaseColor = if (isExpense) ChartExpenseColor else ChartIncomeColor
    val barActiveColor = if (isExpense) ChartExpensePointColor else ChartIncomePointColor
    val colors = MaterialTheme.colorScheme
    val maxAmount = remember(items) { items.maxOfOrNull { it.amount } ?: 0.0 }
    var selectedIndex by remember(items) { mutableIntStateOf(items.lastIndex) }
    val clampedIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val selected = items[clampedIndex]
    val title = when (currentPeriod) {
        ExpenseRepository.PERIOD_WEEK -> "近6周对比"
        ExpenseRepository.PERIOD_YEAR -> "近5年对比"
        else -> "近6个月对比"
    }
    val detailText = remember(selected, clampedIndex, items.lastIndex, data.totalAmount) {
        val base = "${selected.label} · ¥${formatAmountWithComma(selected.amount)}"
        if (clampedIndex == items.lastIndex) {
            base
        } else {
            val deltaPct = StatsRepository.comparisonDeltaPercent(data.totalAmount, selected.amount)
            if (deltaPct != null) {
                base + String.format(java.util.Locale.CHINA, " (%+.0f%%)", deltaPct)
            } else {
                base
            }
        }
    }

    ChartCardContainer {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )
                Spacer(Modifier.weight(1f))
                Text(
                    detailText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = barActiveColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                items.forEachIndexed { index, point ->
                    val isSelected = index == clampedIndex
                    val fraction = StatsRepository.comparisonBarFraction(point.amount, maxAmount)
                    val amountLabel = StatsRepository.formatCompactBarAmount(point.amount)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedIndex = index }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            amountLabel,
                            fontSize = 10.sp,
                            fontFamily = AmountFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .height(64.dp)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .fillMaxHeight(fraction)
                                        .clip(
                                            RoundedCornerShape(
                                                topStart = 6.dp,
                                                topEnd = 6.dp,
                                                bottomStart = 2.dp,
                                                bottomEnd = 2.dp
                                            )
                                        )
                                        .background(
                                            if (isSelected) barActiveColor
                                            else barBaseColor.copy(alpha = 0.28f)
                                        )
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(colors.outlineVariant.copy(alpha = 0.5f))
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            point.label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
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
                            "¥" + String.format(java.util.Locale.CHINA, "%,.2f", day.amount),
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
    var selected by remember(data) { mutableStateOf<ExpenseRepository.RankingItemModel?>(null) }
    val colors = MaterialTheme.colorScheme
    ChartCardContainer {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (currentType == ExpenseRepository.TYPE_EXPENSE) "支出排行" else "收入排行",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("点击分类查看明细", fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
            data.rankings.forEach { item ->
                val style = resolveCategoryVisual(item.category, item.iconResId)
                Row(Modifier.fillMaxWidth().clickable { selected = item }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(categoryName = item.category, iconResId = item.iconResId,
                        size = 34.dp, iconSize = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item.category, Modifier.weight(1f, fill = false),
                                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(String.format(java.util.Locale.CHINA, "  %.1f%%", item.percentage), fontSize = 12.sp,
                                    color = colors.onSurfaceVariant)
                            }
                            Text("¥" + formatAmountWithComma(item.amount), fontSize = 14.sp,
                                fontWeight = FontWeight.Bold, fontFamily = AmountFontFamily)
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(colors.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth((item.percentage / 100).toFloat().coerceIn(0f, 1f))
                                .fillMaxHeight().background(style.iconColor))
                        }
                    }
                }
            }
        }
    }
    selected?.let { CategorySheet(it, data.periodLabel) { selected = null } }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CategorySheet(item: ExpenseRepository.RankingItemModel, period: String, dismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val date = remember { java.text.SimpleDateFormat("MM月dd日 HH:mm", java.util.Locale.CHINA) }
    var sort by remember(item) { mutableStateOf(StatsRepository.RankingSort.TIME) }
    val sorted = remember(item, sort) { StatsRepository.sortRecords(item.records, sort) }
    val totalCents = remember(item) { item.records.sumOf { it.amountCents }.coerceAtLeast(0L) }
    ModalBottomSheet(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(period, Modifier.weight(1f), color = colors.onSurfaceVariant, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        StatsRepository.RankingSort.TIME to "按时间",
                        StatsRepository.RankingSort.AMOUNT to "按金额"
                    ).forEach { (option, label) ->
                        val active = sort == option
                        Surface(
                            shape = CircleShape,
                            color = if (active) colors.primaryContainer else colors.surfaceVariant,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { sort = option }
                        ) {
                            Text(
                                label,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${item.category} · ${item.records.size} 笔", Modifier.weight(1f),
                    fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("¥" + formatAmountWithComma(item.amount), fontSize = 20.sp,
                    fontFamily = AmountFontFamily, fontWeight = FontWeight.Bold)
            }
            LazyColumn(Modifier.heightIn(max = 420.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(sorted, key = { it.id }) { record ->
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        AccountBadge(record.accountName.orEmpty())
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(record.note?.takeIf(String::isNotBlank) ?: item.category,
                                fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(record.date?.let { date.format(it) },
                                record.accountName?.takeIf(String::isNotBlank)).joinToString(" · "),
                                fontSize = 12.sp, color = colors.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("¥" + formatAmountWithComma(record.amount), fontFamily = AmountFontFamily,
                                fontWeight = FontWeight.SemiBold)
                            if (totalCents > 0) {
                                Text(
                                    String.format(
                                        java.util.Locale.CHINA,
                                        "%.1f%%",
                                        record.amountCents * 100.0 / totalCents
                                    ),
                                    fontSize = 11.sp,
                                    color = colors.onSurfaceVariant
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
