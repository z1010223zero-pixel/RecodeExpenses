package com.example.recordexpenses.ui.discover

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.ImageView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.recordexpenses.R
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import com.example.recordexpenses.ui.DailySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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

/** 日条缩略图。 */
data class DayStripItem(val day: Int, val label: String, val thumbUri: String?)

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
        // 展示日期自身的星期与「周起始日」设置无关；
        // 原实现随 mondayFirst 平移，导致标签显示成前一天
        SimpleDateFormat("EEE", Locale.ENGLISH).format(date).uppercase(Locale.ENGLISH)
    } catch (_: Exception) {
        ""
    }
}

/**
 * 发现页（Compose + M3）：品牌黄头部 + tab 切换 + 月份栏/日条 + 聊天流 + 底部内联输入区。
 * 状态由 DiscoverFragment 持有，onResume 时刷新数据。
 */
@Composable
fun DiscoverScreen(
        currentTab: DiscoverTab,
        monthTitle: String,
        headerSubtitle: String,
        mondayFirst: Boolean,
        items: List<DiscoverItem>,
        imagesById: Map<Long, List<JournalImage>>,
        dayStripItems: List<DayStripItem>,
        selectedDayFilter: Int?,
        selectedImageUris: List<String>,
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
        onPickImages: () -> Unit,
        onInputChange: (String) -> Unit,
        onSend: () -> Unit,
        onRemoveSelectedImage: (Int) -> Unit,
        onOpenDetail: (Journal) -> Unit,
        onDismissDetail: () -> Unit,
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
                        onPrevMonth = onPrevMonth,
                        onNextMonth = onNextMonth,
                        onToggleWeekStart = onToggleWeekStart
                )
                if (dayStripItems.isNotEmpty()) {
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
                        .padding(14.dp)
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
                    inputText = inputText,
                    sending = sending,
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
                onOpenFullscreen = onOpenFullscreen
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
                    .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                    stringResource(R.string.discover),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSearch) {
                Icon(
                        Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.discover_search_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                        Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DiscoverTabsRow(
        currentTab: DiscoverTab,
        onTabSelected: (DiscoverTab) -> Unit
) {
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        DiscoverTabLabel(stringResource(R.string.discover_tab_all), currentTab == DiscoverTab.ALL) {
            onTabSelected(DiscoverTab.ALL)
        }
        Spacer(Modifier.width(20.dp))
        DiscoverTabLabel(stringResource(R.string.discover_tab_inspire), currentTab == DiscoverTab.INSPIRE) {
            onTabSelected(DiscoverTab.INSPIRE)
        }
        Spacer(Modifier.width(20.dp))
        DiscoverTabLabel(stringResource(R.string.discover_tab_diary), currentTab == DiscoverTab.DIARY) {
            onTabSelected(DiscoverTab.DIARY)
        }
    }
}

@Composable
private fun DiscoverTabLabel(label: String, selected: Boolean, onClick: () -> Unit) {
    val fontSize by animateFloatAsState(if (selected) 20f else 15f, label = "tabFontSize")
    val color by animateColorAsState(
            if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            label = "tabColor"
    )
    Text(
            label,
            color = color,
            fontSize = fontSize.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun MonthBar(
        monthTitle: String,
        mondayFirst: Boolean,
        onPrevMonth: () -> Unit,
        onNextMonth: () -> Unit,
        onToggleWeekStart: () -> Unit
) {
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 4.dp),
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
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
        )
        Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable(onClick = onToggleWeekStart)
        ) {
            Text(
                    stringResource(if (mondayFirst) R.string.week_start_mon else R.string.week_start_sun),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onNextMonth) {
            Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.discover_next_month),
                    tint = MaterialTheme.colorScheme.onSurface
            )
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
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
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
                        alpha = if (selected) 1f else 0.72f
                    }
                    .size(62.dp)
                    .clip(shape)
                    .then(
                            if (selected) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                            } else {
                                Modifier
                            }
                    )
                    .clickable(onClick = onClick)
    ) {
        if (item.thumbUri.isNullOrEmpty()) {
            Box(
                    modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(16.dp),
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
                        .background(Color.Black.copy(alpha = 0.15f))
        )
        Text(
                item.label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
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
            // ALL 页按 updatedAt 降序合并（最新在顶部）：发送新内容或切页都回到顶部；
            // 原实现滚到末尾（最旧一条），与排序方向相反
            listState.scrollToItem(0)
        } else if (currentTab == DiscoverTab.INSPIRE || scrollTick > 0) {
            // 日记/灵感流按时间升序（最新在底部）：新内容发出后滚到底部
            listState.scrollToItem(items.size - 1)
        }
    }
    LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 128.dp)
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
                        InspirationMessage(journal, imagesById[journal.id])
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
        Text(
                label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
        )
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
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onClick)
                    .padding(horizontal = 2.dp, vertical = 4.dp)
    ) {
        Column(
                modifier = Modifier.width(54.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                    formatWeekday(journal.journalDate, mondayFirst),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
            )
            Text(
                    maxOf(extractDay(journal.journalDate), 0).toString(),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!images.isNullOrEmpty()) {
                    UriImage(
                            uri = images[0].uri,
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .height(164.dp)
                                    .clip(RoundedCornerShape(12.dp))
                    )
                    if (images.size > 1) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.height(84.dp)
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
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                                safeText(journal.mood).ifEmpty {
                                    stringResource(R.string.discover_tab_diary)
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
private fun InspirationMessage(journal: Journal, images: List<JournalImage>?) {
    Column(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                        inspirationTimeText(journal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(
                modifier = Modifier
                        .align(Alignment.End)
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp,
                                bottomStart = 18.dp, bottomEnd = 6.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                        .padding(10.dp)
        ) {
            if (!images.isNullOrEmpty()) {
                images.forEach { image ->
                    UriImage(
                            uri = image.uri,
                            modifier = Modifier
                                    .width(180.dp)
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
            Text(
                    safeText(journal.content),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                    modifier = Modifier.widthIn(max = 250.dp)
            )
        }
    }
}

private fun inspirationTimeText(journal: Journal): String {
    var timeText = safeText(journal.journalDate)
    val clock = extractTime(journal.updatedAt)
    if (clock.isNotEmpty()) {
        timeText = "$timeText $clock"
    }
    return timeText
}

@Composable
private fun DiscoverEmptyView(currentTab: DiscoverTab) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
    ) {
        Icon(
                Icons.Outlined.EditNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(40.dp)
        )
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
        inputText: String,
        sending: Boolean,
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
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp
    ) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPickImages) {
                Icon(
                        Icons.Outlined.Image,
                        contentDescription = stringResource(R.string.journal_pick_image),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(4.dp))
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
            IconButton(onClick = onSend, enabled = !sending) {
                Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.journal_add),
                        tint = if (sending) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                )
            }
        }
    }
}

@Composable
private fun JournalDetailDialog(
        detail: JournalDetailUi,
        onDismiss: () -> Unit,
        onOpenFullscreen: (List<String>, Int) -> Unit
) {
    AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                        "${safeText(detail.journal.journalDate)} ${safeText(detail.journal.mood)}"
                                .trim()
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
                        Text(
                                stringResource(
                                        R.string.journal_detail_summary_today,
                                        String.format(Locale.getDefault(), "%.2f", summary.expense),
                                        String.format(Locale.getDefault(), "%.2f", summary.income)
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                        )
                    }
                    val content = safeText(detail.journal.content)
                    Text(
                            if (content.isEmpty()) stringResource(R.string.journal_empty_hint) else content,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp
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
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.confirm))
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
            title = { Text(stringResource(R.string.discover_search_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                            value = keyword,
                            onValueChange = { keyword = it },
                            placeholder = { Text(stringResource(R.string.discover_search_hint)) },
                            singleLine = true,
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
                    Text(stringResource(R.string.confirm))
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
            title = {
                Text(
                        stringResource(
                                R.string.discover_search_result_title,
                                results.keyword,
                                results.hits.size
                        )
                )
            },
            text = {
                LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(results.hits, key = { _, journal -> journal.id }) { _, journal ->
                        val content = safeText(journal.content)
                        val excerpt = if (content.length > 40) content.take(40) + "..." else content
                        Text(
                                "${safeText(journal.journalDate)} · $excerpt",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenResult(journal) }
                                        .padding(vertical = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.confirm))
                }
            }
    )
}

/**
 * 内容 URI 图片（沿用原 bindImageUri 的 setImageURI 加载与占位回退逻辑）。
 *
 * 解码失败时显示占位图 + 居中重试 chip，点 chip 按同一 uri 与尺寸重新解码
 * （10-26 旧 View 版全屏页就有点击重试，10-28 Compose 迁移时丢了，这里补回）。
 * 重试计数并入解码 tag：不换 tag 的话 update 会因 tag 相同直接 return，
 * 点了也不会重新解码。chip 只占中间一小块，点图片其他区域仍走调用方
 * 自己的 clickable（例如详情页点图进全屏）。
 */
@Composable
internal fun UriImage(
        uri: String?,
        modifier: Modifier = Modifier,
        crop: Boolean = true,
        fallbackRes: Int = android.R.drawable.ic_menu_report_image
) {
    val scope = rememberCoroutineScope()
    var loadFailed by remember(uri) { mutableStateOf(false) }
    var retryNonce by remember(uri) { mutableStateOf(0) }
    Box(modifier = modifier) {
        AndroidView(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                factory = { context ->
                    ImageView(context).apply {
                        scaleType = if (crop) {
                            ImageView.ScaleType.CENTER_CROP
                        } else {
                            ImageView.ScaleType.CENTER_INSIDE
                        }
                    }
                },
                update = { imageView ->
                    // tag 同时记录 uri、目标尺寸与重试计数：首次 update 发生在布局前（宽高为 0，
                    // 走 512px 兜底），布局给出真实尺寸后需要按新尺寸重解码，
                    // 否则大图会一直停留在 512px 的模糊版本
                    val targetWidth = maxOf(imageView.width, 512)
                    val targetHeight = maxOf(imageView.height, 512)
                    val key = (uri ?: "") + "@" + targetWidth + "x" + targetHeight + "#" + retryNonce
                    if (imageView.tag == key) {
                        // 重组但 uri/尺寸/重试计数都未变时跳过，避免反复解码
                        return@AndroidView
                    }
                    imageView.tag = key
                    if (uri.isNullOrEmpty()) {
                        imageView.setImageResource(fallbackRes)
                        return@AndroidView
                    }
                    // IO 线程按视图尺寸降采样解码：原实现 setImageURI 在主线程
                    // 全尺寸同步解码且每次重组重复执行，照片流滚动必卡顿且易 OOM
                    val context = imageView.context
                    scope.launch(Dispatchers.IO) {
                        val bitmap = decodeDownsampledBitmap(context, Uri.parse(uri), targetWidth, targetHeight)
                        withContext(Dispatchers.Main) {
                            // 期间视图可能已被复用指向新 uri/尺寸，过期结果直接丢弃
                            if (imageView.tag == key) {
                                if (bitmap != null) {
                                    imageView.setImageBitmap(bitmap)
                                    loadFailed = false
                                } else {
                                    imageView.setImageResource(fallbackRes)
                                    loadFailed = true
                                }
                            }
                        }
                    }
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
        } ?: return null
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
    return sampleSize
}
