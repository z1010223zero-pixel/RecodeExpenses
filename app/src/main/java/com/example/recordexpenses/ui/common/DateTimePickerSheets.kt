package com.example.recordexpenses.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.domain.DatePickerPolicy
import com.example.recordexpenses.ui.theme.AmountFontFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthPickerSheet(
    initialYear: Int,
    initialMonth: Int,
    minYear: Int,
    maxYear: Int,
    currentYear: Int,
    currentMonth: Int,
    onDismiss: () -> Unit,
    onSelect: (Int, Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var displayYear by remember(initialYear) { mutableIntStateOf(initialYear.coerceIn(minYear, maxYear)) }
    val atCurrentMonth = initialYear == currentYear && initialMonth == currentMonth

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "选择月份",
                    modifier = Modifier.weight(1f),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onSurface
                )
                if (!atCurrentMonth) {
                    FilledTonalButton(
                        onClick = { onSelect(currentYear, currentMonth) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("回本月", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val canPrev = displayYear > minYear
                    val canNext = displayYear < maxYear
                    IconButton(
                        onClick = { if (canPrev) displayYear -= 1 },
                        enabled = canPrev,
                        modifier = Modifier.size(38.dp).alpha(if (canPrev) 1f else 0.3f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上一年")
                    }
                    Text(
                        "${displayYear}年",
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontFamily = AmountFontFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                    IconButton(
                        onClick = { if (canNext) displayYear += 1 },
                        enabled = canNext,
                        modifier = Modifier.size(38.dp).alpha(if (canNext) 1f else 0.3f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下一年")
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0 until 3) {
                            val monthIndex = row * 3 + col
                            val isFuture = DatePickerPolicy.isFutureMonth(
                                displayYear, monthIndex, currentYear, currentMonth
                            )
                            val isSelected = displayYear == initialYear && monthIndex == initialMonth
                            val isNowMonth = displayYear == currentYear && monthIndex == currentMonth
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    isSelected -> colors.primaryContainer
                                    isFuture -> colors.surfaceVariant.copy(alpha = 0.25f)
                                    else -> colors.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = when {
                                    isSelected -> BorderStroke(1.5.dp, colors.primary)
                                    isNowMonth -> BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f))
                                    else -> null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !isFuture) {
                                        onSelect(displayYear, monthIndex)
                                    }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        "${monthIndex + 1}月",
                                        fontSize = 15.sp,
                                        fontWeight = if (isSelected || isNowMonth) FontWeight.Bold else FontWeight.Medium,
                                        color = when {
                                            isSelected -> colors.onPrimaryContainer
                                            isFuture -> colors.onSurfaceVariant.copy(alpha = 0.35f)
                                            else -> colors.onSurface
                                        }
                                    )
                                    if (isNowMonth && !isSelected) {
                                        Text(
                                            "本月",
                                            fontSize = 10.sp,
                                            lineHeight = 11.sp,
                                            color = colors.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearPickerSheet(
    initialYear: Int,
    minYear: Int,
    maxYear: Int,
    currentYear: Int = Calendar.getInstance()[Calendar.YEAR],
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val years = remember(minYear, maxYear) { DatePickerPolicy.yearsDescending(minYear, maxYear) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "选择年份",
                    modifier = Modifier.weight(1f),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onSurface
                )
                if (initialYear != currentYear && currentYear in minYear..maxYear) {
                    FilledTonalButton(
                        onClick = { onSelect(currentYear) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("今年", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(years, key = { it }) { year ->
                    val isSelected = year == initialYear
                    val isCurrent = year == currentYear
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) colors.primaryContainer
                        else colors.surfaceVariant.copy(alpha = 0.5f),
                        border = when {
                            isSelected -> BorderStroke(1.5.dp, colors.primary)
                            isCurrent -> BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f))
                            else -> null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(year) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "${year}年",
                                fontFamily = AmountFontFamily,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) colors.onPrimaryContainer else colors.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerSheet(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val nowCal = remember { Calendar.getInstance() }
    val initCal = remember(initialMillis) {
        Calendar.getInstance().apply {
            timeInMillis = initialMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    var viewYear by remember(initialMillis) { mutableIntStateOf(initCal[Calendar.YEAR]) }
    var viewMonth by remember(initialMillis) { mutableIntStateOf(initCal[Calendar.MONTH]) }
    var selectedYear by remember(initialMillis) { mutableIntStateOf(initCal[Calendar.YEAR]) }
    var selectedMonth by remember(initialMillis) { mutableIntStateOf(initCal[Calendar.MONTH]) }
    var selectedDay by remember(initialMillis) { mutableIntStateOf(initCal[Calendar.DAY_OF_MONTH]) }
    var selectedHour by remember(initialMillis) { mutableIntStateOf(initCal[Calendar.HOUR_OF_DAY]) }
    var selectedMinute by remember(initialMillis) { mutableIntStateOf(initCal[Calendar.MINUTE]) }
    var manualTimeInput by remember { mutableStateOf(false) }
    var timeSyncKey by remember(initialMillis) { mutableIntStateOf(0) }

    val timeInputState = androidx.compose.runtime.key(initialMillis, manualTimeInput, timeSyncKey) {
        rememberTimePickerState(
            initialHour = selectedHour,
            initialMinute = selectedMinute,
            is24Hour = true
        )
    }

    val effectiveHour = if (manualTimeInput) timeInputState.hour else selectedHour
    val effectiveMinute = if (manualTimeInput) timeInputState.minute else selectedMinute

    fun currentSelectedMillis(): Long = Calendar.getInstance().apply {
        set(selectedYear, selectedMonth, selectedDay, effectiveHour, effectiveMinute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun applyDateMillis(millis: Long) {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        selectedYear = c[Calendar.YEAR]
        selectedMonth = c[Calendar.MONTH]
        selectedDay = c[Calendar.DAY_OF_MONTH]
        viewYear = selectedYear
        viewMonth = selectedMonth
        selectedHour = c[Calendar.HOUR_OF_DAY]
        selectedMinute = c[Calendar.MINUTE]
        timeSyncKey++
    }

    val previewText = remember(
        selectedYear, selectedMonth, selectedDay, effectiveHour, effectiveMinute
    ) {
        SimpleDateFormat("yyyy年MM月dd日 HH:mm", Locale.CHINA).format(Date(currentSelectedMillis()))
    }
    val grid = remember(viewYear, viewMonth) { DatePickerPolicy.buildMonthGrid(viewYear, viewMonth) }

    fun matchesDayOffset(offset: Int): Boolean {
        val probe = Calendar.getInstance().apply {
            timeInMillis = nowCal.timeInMillis
            add(Calendar.DAY_OF_MONTH, offset)
        }
        return selectedYear == probe[Calendar.YEAR] &&
            selectedMonth == probe[Calendar.MONTH] &&
            selectedDay == probe[Calendar.DAY_OF_MONTH]
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    "选择日期与时间",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onSurface,
                    maxLines = 1
                )
                Text(
                    previewText,
                    fontFamily = AmountFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { applyDateMillis(System.currentTimeMillis()) },
                    label = { Text("现在", fontSize = 12.sp) }
                )
                listOf(0 to "今天", -1 to "昨天", -2 to "前天").forEach { (offset, label) ->
                    FilterChip(
                        selected = matchesDayOffset(offset),
                        onClick = {
                            val updated = DatePickerPolicy.applyQuickDateOffset(
                                currentMillis = currentSelectedMillis(),
                                daysOffset = offset,
                                nowMillis = System.currentTimeMillis()
                            )
                            applyDateMillis(updated)
                        },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (viewMonth == 0) {
                                    viewYear -= 1
                                    viewMonth = 11
                                } else {
                                    viewMonth -= 1
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上个月")
                        }
                        Text(
                            "${viewYear}年${viewMonth + 1}月",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        )
                        IconButton(
                            onClick = {
                                if (viewMonth == 11) {
                                    viewYear += 1
                                    viewMonth = 0
                                } else {
                                    viewMonth += 1
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下个月")
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        "一二三四五六日".forEach { dayName ->
                            Box(
                                modifier = Modifier.weight(1f).height(26.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    dayName.toString(),
                                    fontSize = 11.sp,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val weeks = (grid.leadingBlanks + grid.daysInMonth + 6) / 7
                    for (week in 0 until weeks) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (col in 0..6) {
                                val day = week * 7 + col - grid.leadingBlanks + 1
                                val valid = day in 1..grid.daysInMonth
                                val isSelected = valid &&
                                    selectedYear == viewYear &&
                                    selectedMonth == viewMonth &&
                                    selectedDay == day
                                val isToday = valid &&
                                    nowCal[Calendar.YEAR] == viewYear &&
                                    nowCal[Calendar.MONTH] == viewMonth &&
                                    nowCal[Calendar.DAY_OF_MONTH] == day
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .padding(1.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) colors.primaryContainer
                                            else androidx.compose.ui.graphics.Color.Transparent
                                        )
                                        .clickable(enabled = valid) {
                                            selectedYear = viewYear
                                            selectedMonth = viewMonth
                                            selectedDay = day
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (valid) {
                                        Text(
                                            if (isToday) "今" else day.toString(),
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isSelected -> colors.onPrimaryContainer
                                                isToday -> colors.primary
                                                else -> colors.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "时间",
                    modifier = Modifier.weight(1f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )
                TextButton(
                    onClick = {
                        if (manualTimeInput) {
                            selectedHour = timeInputState.hour
                            selectedMinute = timeInputState.minute
                        }
                        manualTimeInput = !manualTimeInput
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(
                        if (manualTimeInput) Icons.Outlined.Schedule else Icons.Outlined.Keyboard,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (manualTimeInput) "步进调整" else "键盘输入", fontSize = 12.sp)
                }
            }

            if (manualTimeInput) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimeInput(state = timeInputState)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeStepperUnit(
                        label = "时",
                        value = selectedHour,
                        onDecrement = { selectedHour = DatePickerPolicy.adjustHour(selectedHour, -1) },
                        onIncrement = { selectedHour = DatePickerPolicy.adjustHour(selectedHour, 1) }
                    )
                    Text(
                        ":",
                        fontFamily = AmountFontFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurfaceVariant
                    )
                    TimeStepperUnit(
                        label = "分",
                        value = selectedMinute,
                        onDecrement = { selectedMinute = DatePickerPolicy.adjustMinute(selectedMinute, -1) },
                        onIncrement = { selectedMinute = DatePickerPolicy.adjustMinute(selectedMinute, 1) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Button(onClick = { onConfirm(currentSelectedMillis()) }) {
                    Text("确定", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TimeStepperUnit(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDecrement, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Remove, "减少$label", modifier = Modifier.size(16.dp))
            }
            Column(
                modifier = Modifier.width(42.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    String.format(Locale.US, "%02d", value),
                    fontFamily = AmountFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )
                Text(label, fontSize = 10.sp, lineHeight = 11.sp, color = colors.onSurfaceVariant)
            }
            IconButton(onClick = onIncrement, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Add, "增加$label", modifier = Modifier.size(16.dp))
            }
        }
    }
}
