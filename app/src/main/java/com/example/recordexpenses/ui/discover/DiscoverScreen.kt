package com.example.recordexpenses.ui.discover

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.ImageView
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.recordexpenses.DiscoverFragment
import com.example.recordexpenses.R
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import com.example.recordexpenses.ui.DailySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** 发现页 tab 类型。 */
enum class DiscoverTab { ALL, INSPIRE, DIARY }

/** 聊天流渲染条目：日期分隔条或手帐条目。 */
sealed interface DiscoverItem {
    data class Separator(val label: String) : DiscoverItem
    data class Entry(val journal: Journal) : DiscoverItem
}

/** 日条缩略图与日历格标记（含心情 Emoji 与含图标记）。 */
data class DayStripItem(
        val day: Int,
        val label: String,
        val thumbUri: String?,
        val moodEmoji: String = "●",
        val hasImages: Boolean = false
)

/** 手帐详情弹窗状态。 */
data class JournalDetailUi(
        val journal: Journal,
        val images: List<JournalImage>,
        val summary: DailySummary?
)

/** 搜索结果弹窗状态。 */
data class SearchResultsUi(val keyword: String, val hits: List<Journal>)

internal fun safeText(text: String?): String = text ?: ""

internal fun extractDay(dateText: String?): Int {
    return try {
        if (dateText == null || dateText.length < 10) -1 else dateText.substring(8, 10).toInt()
    } catch (_: Exception) {
        -1
    }
}

internal fun extractTime(dateTime: String?): String {
    if (dateTime.isNullOrEmpty() || dateTime.length < 16) {
        return ""
    }
    return dateTime.substring(11, 16)
}

internal fun formatWeekday(dateText: String?, mondayFirst: Boolean): String {
    return try {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateText ?: "")
                ?: return ""
        SimpleDateFormat("EEE", Locale.ENGLISH).format(date).uppercase(Locale.ENGLISH)
    } catch (_: Exception) {
        ""
    }
}

@Composable
fun DiscoverScreen(
        currentTab: DiscoverTab,
        year: Int = Calendar.getInstance().get(Calendar.YEAR),
        monthZero: Int = Calendar.getInstance().get(Calendar.MONTH),
        monthTitle: String,
        headerSubtitle: String,
        mondayFirst: Boolean,
        items: List<DiscoverItem>,
        imagesById: Map<Long, List<JournalImage>>,
        dayStripItems: List<DayStripItem>,
        selectedDayFilter: Int?,
        selectedImageUris: List<String>,
        selectedMood: String = "😊 开心",
        inputText: String,
        sending: Boolean,
        scrollTick: Int,
        detail: JournalDetailUi?,
        searchDialogVisible: Boolean,
        showLastSearchEntry: Boolean,
        searchResults: SearchResultsUi?,
        onTabSelected: (DiscoverTab) -> Unit,
        onPrevMonth: () -> Unit,
        onNextMonth: () -> Unit,
        onToggleWeekStart: () -> Unit,
        onDaySelected: (Int) -> Unit,
        onCycleMood: () -> Unit = {},
        onPickImages: () -> Unit,
        onInputChange: (String) -> Unit,
        onSend: () -> Unit,
        onRemoveSelectedImage: (Int) -> Unit,
        onOpenDetail: (Journal) -> Unit,
        onDismissDetail: () -> Unit,
        onUpdateJournal: (Long, String, String) -> Unit = { _, _, _ -> },
        onDeleteJournal: (Long) -> Unit = {},
        onOpenFullscreen: (List<String>, Int) -> Unit,
        onOpenSearch: () -> Unit,
        onDismissSearch: () -> Unit,
        onSearchConfirm: (String) -> Unit,
        onShowLastSearch: () -> Unit,
        onDismissSearchResults: () -> Unit,
        onOpenSearchResult: (Journal) -> Unit,
        onOpenSettings: () -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var calendarExpanded by remember { mutableStateOf(false) }
    var calendarWeekMode by remember { mutableStateOf(false) }
    var editingJournal by remember { mutableStateOf<Journal?>(null) }
    var confirmingDelete by remember(detail?.journal?.id) { mutableStateOf(false) }

    Box(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            DiscoverHeader(
                    subtitle = headerSubtitle,
                    onOpenSearch = onOpenSearch,
                    onOpenSettings = onOpenSettings
            )
            DiscoverTabsRow(currentTab = currentTab, onTabSelected = onTabSelected)
            if (currentTab != DiscoverTab.INSPIRE) {
                MonthBar(
                        monthTitle = monthTitle,
                        mondayFirst = mondayFirst,
                        calendarExpanded = calendarExpanded,
                        calendarWeekMode = calendarWeekMode,
                        onPrevMonth = onPrevMonth,
                        onNextMonth = onNextMonth,
                        onToggleWeekStart = onToggleWeekStart,
                        onToggleCalendarExpanded = { calendarExpanded = !calendarExpanded },
                        onToggleCalendarWeekMode = { calendarWeekMode = !calendarWeekMode }
                )
                if (calendarExpanded) {
                    CalendarGridCard(
                            year = year,
                            monthZero = monthZero,
                            mondayFirst = mondayFirst,
                            weekMode = calendarWeekMode,
                            dayStripItems = dayStripItems,
                            selectedDayFilter = selectedDayFilter,
                            onDaySelected = onDaySelected
                    )
                } else if (dayStripItems.isNotEmpty()) {
                    DayStrip(
                            dayStripItems = dayStripItems,
                            selectedDayFilter = selectedDayFilter,
                            onDaySelected = onDaySelected
                    )
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                if (items.isEmpty()) {
                    DiscoverEmptyView(currentTab)
                } else {
                    ChatFlowList(
                            items = items,
                            imagesById = imagesById,
                            mondayFirst = mondayFirst,
                            currentTab = currentTab,
                            scrollTick = scrollTick,
                            onOpenDetail = onOpenDetail
                    )
                }
            }
        }

        // 底部浮动输入区
        Column(
                modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            if (selectedImageUris.isNotEmpty()) {
                LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    itemsIndexed(selectedImageUris) { index, uri ->
                        SelectedImageThumb(
                                uri = uri,
                                onRemove = { onRemoveSelectedImage(index) }
                        )
                    }
                }
            }
            ComposerBar(
                    currentTab = currentTab,
                    selectedMood = selectedMood,
                    inputText = inputText,
                    sending = sending,
                    onCycleMood = onCycleMood,
                    onInputChange = onInputChange,
                    onPickImages = onPickImages,
                    onSend = {
                        if (!sending) {
                            keyboard?.hide()
                            onSend()
                        }
                    }
            )
        }
    }

    if (detail != null) {
        JournalDetailDialog(
                detail = detail,
                onDismiss = onDismissDetail,
                onEdit = {
                    val target = detail.journal
                    onDismissDetail()
                    editingJournal = target
                },
                onDelete = { confirmingDelete = true },
                onOpenFullscreen = onOpenFullscreen
        )
        if (confirmingDelete) {
            AlertDialog(
                onDismissRequest = { confirmingDelete = false },
                title = { Text("确认永久删除？") },
                text = { Text("将删除 ${detail.journal.journalDate} 的这条记录和不再使用的图片。记录不会进入回收站，无法撤销。") },
                dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text("取消") } },
                confirmButton = {
                    TextButton(onClick = {
                        confirmingDelete = false
                        onDeleteJournal(detail.journal.id)
                    }) { Text("永久删除", color = MaterialTheme.colorScheme.error) }
                }
            )
        }
    }

    editingJournal?.let { target ->
        JournalEditDialog(
                journal = target,
                onDismiss = { editingJournal = null },
                onConfirm = { newMood, newContent ->
                    val id = target.id
                    editingJournal = null
                    onUpdateJournal(id, newMood, newContent)
                }
        )
    }

    if (searchDialogVisible) {
        SearchDialog(
                showLastSearchEntry = showLastSearchEntry,
                onDismiss = onDismissSearch,
                onConfirm = onSearchConfirm,
                onShowLastSearch = onShowLastSearch
        )
    }

    if (searchResults != null && searchResults.hits.isNotEmpty()) {
        SearchResultsDialog(
                results = searchResults,
                onDismiss = onDismissSearchResults,
                onOpenResult = onOpenSearchResult
        )
    }
}

@Composable
private fun DiscoverHeader(subtitle: String, onOpenSearch: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                        stringResource(R.string.discover),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                        subtitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(38.dp)
            ) {
                IconButton(onClick = onOpenSearch) {
                    Icon(
                            Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.discover_search_title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(38.dp)
            ) {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverTabsRow(
        currentTab: DiscoverTab,
        onTabSelected: (DiscoverTab) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .height(42.dp)
    ) {
        Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DiscoverTabLabel(
                stringResource(R.string.discover_tab_all),
                currentTab == DiscoverTab.ALL,
                Modifier.weight(1f)
            ) { onTabSelected(DiscoverTab.ALL) }
            DiscoverTabLabel(
                stringResource(R.string.discover_tab_inspire),
                currentTab == DiscoverTab.INSPIRE,
                Modifier.weight(1f)
            ) { onTabSelected(DiscoverTab.INSPIRE) }
            DiscoverTabLabel(
                stringResource(R.string.discover_tab_diary),
                currentTab == DiscoverTab.DIARY,
                Modifier.weight(1f)
            ) { onTabSelected(DiscoverTab.DIARY) }
        }
    }
}

@Composable
private fun DiscoverTabLabel(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
            if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
            label = "tabBg"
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
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MonthBar(
        monthTitle: String,
        mondayFirst: Boolean,
        calendarExpanded: Boolean,
        calendarWeekMode: Boolean,
        onPrevMonth: () -> Unit,
        onNextMonth: () -> Unit,
        onToggleWeekStart: () -> Unit,
        onToggleCalendarExpanded: () -> Unit,
        onToggleCalendarWeekMode: () -> Unit
) {
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrevMonth) {
            Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.discover_prev_month),
                    tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
                monthTitle,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
        )
        if (calendarExpanded) {
            Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onToggleCalendarWeekMode)
            ) {
                Text(
                        stringResource(
                            if (calendarWeekMode) R.string.calendar_mode_week
                            else R.string.calendar_mode_month
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
        }
        Surface(
                shape = CircleShape,
                color = if (calendarExpanded) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    1.dp,
                    if (calendarExpanded) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleCalendarExpanded)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Icon(
                    Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                        stringResource(
                            if (calendarExpanded) R.string.calendar_collapse
                            else R.string.calendar_expand
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleWeekStart)
        ) {
            Text(
                    stringResource(if (mondayFirst) R.string.week_start_mon else R.string.week_start_sun),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
        Spacer(Modifier.width(2.dp))
        IconButton(onClick = onNextMonth) {
            Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.discover_next_month),
                    tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * 可展开月历 / 周历网格卡片（PRD §5.5.5）：
 * 展示整月或当前选中周 7 列日历网格，标注每日手帐心情 Emoji 与图片图标（📷），点击任意有记录日期可快速筛选。
 */
@Composable
private fun CalendarGridCard(
        year: Int,
        monthZero: Int,
        mondayFirst: Boolean,
        weekMode: Boolean,
        dayStripItems: List<DayStripItem>,
        selectedDayFilter: Int?,
        onDaySelected: (Int) -> Unit
) {
    val markerMap = remember(dayStripItems) { dayStripItems.associateBy { it.day } }
    val weekHeaders = if (mondayFirst) {
        listOf("一", "二", "三", "四", "五", "六", "日")
    } else {
        listOf("日", "一", "二", "三", "四", "五", "六")
    }

    val (leadingBlanks, daysInMonth) = remember(year, monthZero, mondayFirst) {
        val cal = Calendar.getInstance().apply {
            set(year, monthZero, 1, 0, 0, 0)
        }
        val firstDow = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun .. 7=Sat
        val blanks = if (mondayFirst) {
            (firstDow + 5) % 7
        } else {
            firstDow - 1
        }
        blanks to cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    val allWeeks = remember(leadingBlanks, daysInMonth) {
        val cells = ArrayList<Int?>(leadingBlanks + daysInMonth + 7)
        repeat(leadingBlanks) { cells.add(null) }
        for (d in 1..daysInMonth) {
            cells.add(d)
        }
        while (cells.size % 7 != 0) {
            cells.add(null)
        }
        cells.chunked(7)
    }

    val displayedWeeks = remember(allWeeks, weekMode, selectedDayFilter, dayStripItems) {
        if (!weekMode || allWeeks.isEmpty()) {
            allWeeks
        } else {
            val focusDay = selectedDayFilter
                    ?: dayStripItems.lastOrNull()?.day
                    ?: 1
            val weekRow = allWeeks.firstOrNull { row -> row.contains(focusDay) }
                    ?: allWeeks.first()
            listOf(weekRow)
        }
    }

    Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            shadowElevation = 1.dp,
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                weekHeaders.forEach { label ->
                    Text(
                            label,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            displayedWeeks.forEach { week ->
                Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    week.forEach { day ->
                        if (day == null) {
                            Spacer(
                                    modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                            )
                        } else {
                            val marker = markerMap[day]
                            val isSelected = selectedDayFilter == day
                            val hasEntry = marker != null
                            Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                                        hasEntry -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                        else -> Color.Transparent
                                    },
                                    border = if (isSelected) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = hasEntry || isSelected) {
                                                onDaySelected(day)
                                            }
                            ) {
                                Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                            day.toString(),
                                            color = if (hasEntry || isSelected) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = if (hasEntry || isSelected) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            }
                                    )
                                    if (marker != null) {
                                        Text(
                                                marker.moodEmoji + if (marker.hasImages) "📷" else "",
                                                fontSize = 9.sp,
                                                maxLines = 1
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

@Composable
private fun DayStrip(
        dayStripItems: List<DayStripItem>,
        selectedDayFilter: Int?,
        onDaySelected: (Int) -> Unit
) {
    LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(dayStripItems, key = { _, item -> item.day }) { _, item ->
            DayThumb(
                    item = item,
                    selected = item.day == selectedDayFilter,
                    onClick = { onDaySelected(item.day) }
            )
        }
    }
}

@Composable
private fun DayThumb(item: DayStripItem, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
            modifier = Modifier
                    .graphicsLayer {
                        scaleX = if (selected) 1.05f else 1f
                        scaleY = if (selected) 1.05f else 1f
                        alpha = if (selected) 1f else 0.78f
                    }
                    .size(60.dp)
                    .clip(shape)
                    .then(
                            if (selected) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                            } else {
                                Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                            }
                    )
                    .clickable(onClick = onClick)
    ) {
        if (item.thumbUri.isNullOrEmpty()) {
            Box(
                    modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(14.dp),
                    contentAlignment = Alignment.Center
            ) {
                Icon(
                        Icons.Outlined.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            UriImage(uri = item.thumbUri, modifier = Modifier.fillMaxSize())
        }
        Box(
                modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.12f))
        )
        Text(
                item.label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ChatFlowList(
        items: List<DiscoverItem>,
        imagesById: Map<Long, List<JournalImage>>,
        mondayFirst: Boolean,
        currentTab: DiscoverTab,
        scrollTick: Int,
        onOpenDetail: (Journal) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(currentTab, items.size, scrollTick) {
        if (items.isEmpty()) {
            return@LaunchedEffect
        }
        if (currentTab == DiscoverTab.ALL) {
            listState.scrollToItem(0)
        } else if (currentTab == DiscoverTab.INSPIRE || scrollTick > 0) {
            listState.scrollToItem(items.size - 1)
        }
    }
    LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp)
    ) {
        itemsIndexed(items, key = { index, item ->
            when (item) {
                is DiscoverItem.Separator -> "sep_$index"
                is DiscoverItem.Entry -> "journal_${item.journal.id}"
            }
        }) { _, item ->
            when (item) {
                is DiscoverItem.Separator -> SeparatorLabel(item.label)
                is DiscoverItem.Entry -> {
                    val journal = item.journal
                    if (Journal.KIND_INSPIRATION == journal.kind) {
                        InspirationMessage(
                                journal = journal,
                                images = imagesById[journal.id],
                                onClick = { onOpenDetail(journal) }
                        )
                    } else {
                        DiaryCard(
                                journal = journal,
                                images = imagesById[journal.id],
                                mondayFirst = mondayFirst,
                                onClick = { onOpenDetail(journal) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeparatorLabel(label: String) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
        ) {
            Text(
                    label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun DiaryCard(
        journal: Journal,
        images: List<JournalImage>?,
        mondayFirst: Boolean,
        onClick: () -> Unit
) {
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.width(52.dp)
        ) {
            Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                        formatWeekday(journal.journalDate, mondayFirst),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                )
                Text(
                        maxOf(extractDay(journal.journalDate), 0).toString(),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onClick),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (!images.isNullOrEmpty()) {
                    UriImage(
                            uri = images[0].uri,
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(14.dp))
                    )
                    if (images.size > 1) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.height(80.dp)
                        ) {
                            images.drop(1).take(2).forEach { image ->
                                UriImage(
                                        uri = image.uri,
                                        modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                val content = safeText(journal.content)
                Text(
                        if (content.isEmpty()) stringResource(R.string.journal_empty_hint) else content,
                        color = if (content.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ) {
                        Text(
                                safeText(journal.mood).ifEmpty {
                                    stringResource(R.string.discover_tab_diary)
                                },
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                            diaryMetaText(images, journal.updatedAt),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun diaryMetaText(images: List<JournalImage>?, updatedAt: String?): String {
    val imageMeta = if (!images.isNullOrEmpty()) {
        stringResource(R.string.discover_meta_images, images.size)
    } else {
        null
    }
    val timeMeta = extractTime(updatedAt)
    return when {
        imageMeta != null && timeMeta.isNotEmpty() ->
            timeMeta + stringResource(R.string.discover_meta_separator) + imageMeta
        imageMeta != null -> imageMeta
        timeMeta.isNotEmpty() ->
            timeMeta + stringResource(R.string.discover_meta_separator) +
                    stringResource(R.string.discover_meta_text_only)
        else -> stringResource(R.string.discover_meta_text_only)
    }
}

@Composable
private fun InspirationMessage(
        journal: Journal,
        images: List<JournalImage>?,
        onClick: () -> Unit
) {
    Column(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
    ) {
        val shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = 18.dp,
                bottomEnd = 4.dp
        )
        Surface(
                modifier = Modifier
                        .align(Alignment.End)
                        .clip(shape)
                        .clickable(onClick = onClick),
                shape = shape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                shadowElevation = 0.5.dp
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!images.isNullOrEmpty()) {
                    images.forEach { image ->
                        UriImage(
                                uri = image.uri,
                                modifier = Modifier
                                        .width(184.dp)
                                        .height(116.dp)
                                        .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
                Text(
                        safeText(journal.content),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.widthIn(max = 250.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    extractTime(journal.updatedAt).ifEmpty { safeText(journal.journalDate) },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun DiscoverEmptyView(currentTab: DiscoverTab) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.size(68.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                        Icons.Outlined.EditNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
                stringResource(
                        if (currentTab == DiscoverTab.INSPIRE) {
                            R.string.discover_empty_inspiration
                        } else {
                            R.string.discover_empty_diary
                        }
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SelectedImageThumb(uri: String, onRemove: () -> Unit) {
    Box(modifier = Modifier.size(64.dp)) {
        UriImage(
                uri = uri,
                modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
        )
        Box(
                modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                        .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
        ) {
            Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.delete),
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(12.dp)
                )
        }
    }
}

@Composable
private fun ComposerBar(
        currentTab: DiscoverTab,
        selectedMood: String,
        inputText: String,
        sending: Boolean,
        onCycleMood: () -> Unit,
        onInputChange: (String) -> Unit,
        onPickImages: () -> Unit,
        onSend: () -> Unit
) {
    val hint = stringResource(
            when (currentTab) {
                DiscoverTab.INSPIRE -> R.string.discover_input_hint_inspiration
                DiscoverTab.DIARY -> R.string.discover_input_hint_diary
                DiscoverTab.ALL -> R.string.discover_input_hint_all
            }
    )
    Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp
    ) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPickImages,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                        Icons.Outlined.Image,
                        contentDescription = stringResource(R.string.journal_pick_image),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                )
            }
            if (currentTab != DiscoverTab.INSPIRE) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onCycleMood)
                ) {
                    Text(
                        selectedMood,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
            } else {
                Spacer(Modifier.width(4.dp))
            }
            Box(modifier = Modifier.weight(1f)) {
                if (inputText.isEmpty()) {
                    Text(
                            hint,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                    )
                }
                BasicTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        textStyle = androidx.compose.ui.text.TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 3,
                        readOnly = sending,
                        keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = { onSend() }),
                        modifier = Modifier.fillMaxWidth()
                )
            }
            Surface(
                shape = CircleShape,
                color = if (sending) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(38.dp)
            ) {
                IconButton(onClick = onSend, enabled = !sending) {
                    Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.journal_add),
                            tint = if (sending) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun JournalDetailDialog(
        detail: JournalDetailUi,
        onDismiss: () -> Unit,
        onEdit: () -> Unit,
        onDelete: () -> Unit,
        onOpenFullscreen: (List<String>, Int) -> Unit
) {
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                        "${safeText(detail.journal.journalDate)} ${safeText(detail.journal.mood)}"
                                .trim(),
                        fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                        modifier = Modifier
                                .heightIn(max = 430.dp)
                                .verticalScroll(rememberScrollState())
                                .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    detail.summary?.let { summary ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                    stringResource(
                                            R.string.journal_detail_summary_today,
                                            String.format(Locale.getDefault(), "%.2f", summary.expense),
                                            String.format(Locale.getDefault(), "%.2f", summary.income)
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    val content = safeText(detail.journal.content)
                    Text(
                            if (content.isEmpty()) stringResource(R.string.journal_empty_hint) else content,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            lineHeight = 22.sp
                    )
                    if (detail.images.isNotEmpty()) {
                        Text(
                                stringResource(R.string.journal_image_count, detail.images.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                        )
                        val uris = detail.images.map { it.uri }
                        detail.images.chunked(3).forEachIndexed { rowIndex, rowImages ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowImages.forEachIndexed { colIndex, image ->
                                    val index = rowIndex * 3 + colIndex
                                    UriImage(
                                            uri = image.uri,
                                            modifier = Modifier
                                                    .weight(1f)
                                                    .height(84.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onOpenFullscreen(uris, index) }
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
            dismissButton = {
                Row {
                    TextButton(onClick = onDelete) {
                        Text(
                                stringResource(R.string.delete),
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(onClick = onEdit) {
                        Text("编辑", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                }
            }
    )
}

@Composable
private fun JournalEditDialog(
        journal: Journal,
        onDismiss: () -> Unit,
        onConfirm: (String, String) -> Unit
) {
    val isDiary = journal.kind != Journal.KIND_INSPIRATION
    var mood by remember(journal) {
        mutableStateOf(
                safeText(journal.mood).ifEmpty { DiscoverFragment.MOOD_OPTIONS.first() }
        )
    }
    var content by remember(journal) { mutableStateOf(safeText(journal.content)) }

    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                        if (isDiary) "编辑手帐 · ${safeText(journal.journalDate)}"
                        else "编辑灵感 · ${safeText(journal.journalDate)}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isDiary) {
                        Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                        ) {
                            DiscoverFragment.MOOD_OPTIONS.forEach { option ->
                                val selected = mood == option
                                Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                        },
                                        border = if (selected) {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { mood = option }
                                ) {
                                    Text(
                                            option.replace(" ", "\n"),
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                            value = content,
                            onValueChange = { content = it },
                            placeholder = { Text(stringResource(R.string.journal_content_empty)) },
                            minLines = 4,
                            maxLines = 8,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(
                        enabled = content.isNotBlank(),
                        onClick = {
                            onConfirm(if (isDiary) mood else "", content.trim())
                        }
                ) {
                    Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                }
            }
    )
}

@Composable
private fun SearchDialog(
        showLastSearchEntry: Boolean,
        onDismiss: () -> Unit,
        onConfirm: (String) -> Unit,
        onShowLastSearch: () -> Unit
) {
    var keyword by remember { mutableStateOf("") }
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    stringResource(R.string.discover_search_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                            value = keyword,
                            onValueChange = { keyword = it },
                            placeholder = { Text(stringResource(R.string.discover_search_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                    )
                    if (showLastSearchEntry) {
                        TextButton(onClick = onShowLastSearch) {
                            Text(stringResource(R.string.discover_search_show_last))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onConfirm(keyword.trim()) }) {
                    Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
    )
}

@Composable
private fun SearchResultsDialog(
        results: SearchResultsUi,
        onDismiss: () -> Unit,
        onOpenResult: (Journal) -> Unit
) {
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                        stringResource(
                                R.string.discover_search_result_title,
                                results.keyword,
                                results.hits.size
                        ),
                        fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(results.hits, key = { _, journal -> journal.id }) { _, journal ->
                        val content = safeText(journal.content)
                        val excerpt = if (content.length > 40) content.take(40) + "..." else content
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenResult(journal) }
                        ) {
                            Text(
                                    "${safeText(journal.journalDate)} · $excerpt",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                }
            }
    )
}

@Composable
internal fun UriImage(
        uri: String?,
        modifier: Modifier = Modifier,
        crop: Boolean = true,
        fallbackRes: Int = android.R.drawable.ic_menu_report_image
) {
    val context = LocalContext.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    var retryNonce by remember(uri) { mutableStateOf(0) }
    var bitmap by remember(uri, retryNonce) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri, retryNonce) { mutableStateOf(false) }
    LaunchedEffect(uri, size, retryNonce) {
        if (uri.isNullOrBlank() || size.width <= 0 || size.height <= 0) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            decodeDownsampledBitmap(context, Uri.parse(uri), size.width, size.height)
        }
        loadFailed = bitmap == null
    }
    Box(modifier = modifier.onSizeChanged { size = it }) {
        AndroidView(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                factory = { ImageView(it) },
                update = { view ->
                    view.scaleType = if (crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.CENTER_INSIDE
                    val current = bitmap
                    if (current == null) view.setImageResource(fallbackRes) else view.setImageBitmap(current)
                }
        )
        if (loadFailed) {
            Box(
                    modifier = Modifier.align(Alignment.Center)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .clickable {
                                loadFailed = false
                                retryNonce++
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                            stringResource(R.string.journal_image_load_failed),
                            color = Color.White,
                            fontSize = 12.sp
                    )
                }
            }
        }
    }
}

private fun decodeDownsampledBitmap(context: android.content.Context, uri: Uri,
                                    targetWidth: Int, targetHeight: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetWidth, targetHeight)
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    } catch (_: Exception) {
        null
    }
}

private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
    if (width <= 0 || height <= 0 || reqWidth <= 0 || reqHeight <= 0) {
        return 1
    }
    var sampleSize = 1
    if (width > reqWidth || height > reqHeight) {
        val halfWidth = width / 2
        val halfHeight = height / 2
        while (halfWidth / sampleSize >= reqWidth && halfHeight / sampleSize >= reqHeight) {
            sampleSize *= 2
        }
    }
    // 极长的票据照片也要限制解码像素，不能只按短边采样。
    while ((width / sampleSize).toLong() * (height / sampleSize) > 4_000_000L) {
        sampleSize *= 2
    }
    return sampleSize
}
