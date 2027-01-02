package com.example.recordexpenses.ui.record

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.recordexpenses.domain.AmountExpression
import com.example.recordexpenses.ui.common.AccountBadge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.CategoryCatalog
import com.example.recordexpenses.R
import com.example.recordexpenses.domain.AiEntryPolicy
import com.example.recordexpenses.domain.CategoryHierarchy
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.ui.common.CategoryBadge
import com.example.recordexpenses.ui.details.TextInputDialog
import com.example.recordexpenses.ui.theme.AmountFontFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun RecordScreen(
        currentType: Int,
        categories: List<Category>,
        selectedCategoryName: String?,
        selectedCategoryLabel: String,
        amountText: String,
        noteText: String,
        noteSuggestions: List<String> = emptyList(),
        tagsText: String,
        accountName: String = "微信",
        selectedDate: Date = Date(),
        receiptUris: List<String>,
        panelVisible: Boolean,
        snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
        tagsDialogVisible: Boolean,
        receiptOcrDialogVisible: Boolean = false,
        aiDialogVisible: Boolean,
        aiDraft: AiEntryPolicy.AiDraft?,
        transferPickerVisible: Boolean,
        transferTargets: List<Ledger>,
        discardDialogVisible: Boolean = false,
        accountPickerVisible: Boolean = false,
        accountOptions: List<String> = emptyList(),
        receiptRetryCount: Int = 0,
        otherDirtyDraftTypeLabel: String? = null,
        onTypeSwitch: (Int) -> Unit,
        onCancel: () -> Unit,
        onDiscardConfirm: () -> Unit = {},
        onDiscardDismiss: () -> Unit = {},
        onAccountPick: (Int) -> Unit = {},
        onNewAccount: (String) -> Unit = {},
        onAccountPickerDismiss: () -> Unit = {},
        onReceiptRetryConfirm: () -> Unit = {},
        onReceiptRetrySkip: () -> Unit = {},
        onOtherDraftSwitch: () -> Unit = {},
        onOtherDraftDiscardExit: () -> Unit = {},
        onCategoryClick: (Category) -> Unit,
        onSelectedCategoryClick: () -> Unit,
        onPanelBack: () -> Unit,
        onCycleAccount: () -> Unit = {},
        onPickDateTime: () -> Unit = {},
        onSaveAndContinue: () -> Unit = {},
        onNoteChange: (String) -> Unit,
        onNoteSuggestionClick: (String) -> Unit = {},
        onHideNoteSuggestion: (String) -> Unit = {},
        onNoteDone: () -> Unit = {},
        onTagsClick: () -> Unit,
        onTagsConfirm: (String) -> Unit,
        onTagsDismiss: () -> Unit,
        onReceiptClick: () -> Unit,
        onReceiptOcrConfirm: (String) -> Unit = {},
        onReceiptOcrDismiss: () -> Unit = {},
        onVoiceClick: () -> Unit,
        onAiClick: () -> Unit,
        onAiConfirm: (String) -> Unit,
        onAiDismiss: () -> Unit,
        onAiDraftConfirm: () -> Unit,
        onAiDraftDismiss: () -> Unit,
        onTransferPick: (Ledger) -> Unit,
        onTransferPickerDismiss: () -> Unit,
        onKey: (String) -> Unit,
        onClear: () -> Unit,
        onDelete: () -> Unit,
        onDone: () -> Unit
) {
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    var panelHeightPx by remember { mutableIntStateOf(0) }
    var categoryQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf(CategoryHierarchy.GROUP_ALL) }

    LaunchedEffect(currentType) {
        categoryQuery = ""
        selectedGroup = CategoryHierarchy.GROUP_ALL
    }

    val groupTabs = remember(currentType) {
        listOf(CategoryHierarchy.GROUP_ALL) + CategoryHierarchy.groupNames(currentType)
    }
    val sections = remember(categories, currentType, categoryQuery, selectedGroup) {
        if (categoryQuery.isBlank() && selectedGroup == CategoryHierarchy.GROUP_ALL) {
            // Preserve the ledger-specific recent order supplied by RecordViewModel.
            if (categories.isEmpty()) emptyList()
            else listOf(com.example.recordexpenses.domain.CategorySection(selectedGroup, categories))
        } else {
            CategoryHierarchy.organize(categories, currentType, categoryQuery, selectedGroup)
        }
    }

    Box(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            RecordTopBar(
                    currentType = currentType,
                    onTypeSwitch = onTypeSwitch,
                    onCancel = onCancel
            )
            if (currentType != 2) {
                if (!panelVisible) {
                // 分类搜索框（展开金额输入面板时自动折叠，避免小屏裁切）
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (categoryQuery.isEmpty()) {
                                Text(
                                    "搜索分类或大类，如 餐饮、交通、数码...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = categoryQuery,
                                onValueChange = { categoryQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (categoryQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "清空搜索",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .clickable { categoryQuery = "" }
                            )
                        }
                    }
                }

                // 一级分类筛选栏
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    lazyRowItems(groupTabs, key = { it }) { group ->
                        val active = selectedGroup == group
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedGroup = group }
                        ) {
                            Text(
                                text = group,
                                color = if (active) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                }

                if (sections.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "未找到匹配「$categoryQuery」的分类",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    val showSectionHeaders = categoryQuery.isNotBlank()
                    LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 72.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = with(density) {
                                        if (panelVisible && panelHeightPx > 0) {
                                            panelHeightPx.toDp() + 16.dp
                                        } else {
                                            24.dp
                                        }
                                    }
                            ),
                            modifier = Modifier.weight(1f)
                    ) {
                        for (section in sections) {
                            if (showSectionHeaders) {
                                item(
                                    key = "hdr_${section.groupName}",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Text(
                                        text = section.groupName,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 2.dp)
                                    )
                                }
                            }
                            items(section.items, key = { "${section.groupName}_${it.name}" }) { category ->
                                CategoryGridCell(
                                        category = category,
                                        selected = category.name == selectedCategoryName,
                                        onClick = {
                                            focusManager.clearFocus()
                                            onCategoryClick(category)
                                        }
                                )
                            }
                        }
                    }
                }
            } else {
                TransferTargetCard(
                    selectedCategoryLabel = selectedCategoryLabel,
                    onPickTarget = onSelectedCategoryClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp)
                )
                Spacer(Modifier.weight(1f))
            }
        }

        AnimatedVisibility(
                visible = panelVisible,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            AmountPanel(
                    currentType = currentType,
                    selectedCategoryName = selectedCategoryName,
                    label = selectedCategoryLabel,
                    labelClickable = currentType == 2,
                    amountInput = amountText,
                    noteText = noteText,
                    noteSuggestions = noteSuggestions,
                    tagsText = tagsText,
                    accountName = accountName,
                    selectedDate = selectedDate,
                    receiptCount = receiptUris.size,
                    onSelectedCategoryClick = onSelectedCategoryClick,
                    onPanelBack = onPanelBack,
                    onCycleAccount = onCycleAccount,
                    onPickDateTime = onPickDateTime,
                    onSaveAndContinue = onSaveAndContinue,
                    onNoteChange = onNoteChange,
                    onNoteSuggestionClick = onNoteSuggestionClick,
                    onHideNoteSuggestion = onHideNoteSuggestion,
                    onNoteDone = onNoteDone,
                    onReceiptClick = onReceiptClick,
                    onTagsClick = onTagsClick,
                    onVoiceClick = onVoiceClick,
                    onAiClick = onAiClick,
                    onKey = onKey,
                    onClear = onClear,
                    onDelete = onDelete,
                    onDone = onDone,
                    onHeightChanged = { px -> panelHeightPx = px }
            )
        }

        // 顶部悬浮 Snackbar（用于展示「再记一笔」保存成功与即时撤销按钮，避免被底部金额面板遮挡）
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp, start = 16.dp, end = 16.dp)
        )
    }

    if (tagsDialogVisible) {
        TextInputDialog(
                title = stringResource(R.string.tags_title),
                initialValue = tagsText,
                placeholder = stringResource(R.string.tags_hint),
                onDismiss = onTagsDismiss,
                onConfirm = onTagsConfirm
        )
    }

    if (receiptOcrDialogVisible) {
        ReceiptDialog(receiptUris, onReceiptOcrDismiss, onReceiptOcrConfirm)
    }

    if (aiDialogVisible) {
        TextInputDialog(
                title = stringResource(R.string.ai_parse_title),
                initialValue = "",
                placeholder = stringResource(R.string.ai_parse_hint),
                singleLine = false,
                minLines = 3,
                onDismiss = onAiDismiss,
                onConfirm = onAiConfirm
        )
    }

    aiDraft?.let { draft ->
        val typeLabel = if (draft.type == 1) {
            stringResource(R.string.income)
        } else {
            stringResource(R.string.expense)
        }
        val message = stringResource(
                R.string.ai_draft_summary,
                typeLabel,
                String.format(Locale.getDefault(), "%.2f", draft.amount),
                draft.category.ifEmpty { stringResource(R.string.not_set) },
                draft.note.ifEmpty { stringResource(R.string.not_set) }
        )
        AlertDialog(
                onDismissRequest = onAiDraftDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        stringResource(R.string.ai_draft_confirm_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = { Text(message, lineHeight = 20.sp) },
                dismissButton = {
                    TextButton(onClick = onAiDraftDismiss) { Text(stringResource(R.string.cancel)) }
                },
                confirmButton = {
                    TextButton(onClick = onAiDraftConfirm) {
                        Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                    }
                }
        )
    }

    if (transferPickerVisible) {
        TransferTargetPickerSheet(
            transferTargets = transferTargets,
            onDismiss = onTransferPickerDismiss,
            onPick = onTransferPick
        )
    }

    if (discardDialogVisible) {
        AlertDialog(
                onDismissRequest = onDiscardDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        stringResource(R.string.record_discard_draft_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        stringResource(R.string.record_discard_draft_message),
                        lineHeight = 20.sp
                    )
                },
                dismissButton = {
                    TextButton(onClick = onDiscardDismiss) {
                        Text(stringResource(R.string.record_discard_keep_editing))
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDiscardConfirm) {
                        Text(
                            stringResource(R.string.record_discard_confirm),
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
        )
    }

    if (accountPickerVisible) {
        AccountPicker(accountOptions, accountName, onAccountPick, onNewAccount, onAccountPickerDismiss)
    }

    if (receiptRetryCount > 0) {
        AlertDialog(
                onDismissRequest = onReceiptRetrySkip,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        stringResource(R.string.record_receipt_retry_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        stringResource(R.string.record_receipt_retry_message, receiptRetryCount),
                        lineHeight = 20.sp
                    )
                },
                dismissButton = {
                    TextButton(onClick = onReceiptRetrySkip) {
                        Text(stringResource(R.string.record_receipt_skip_action))
                    }
                },
                confirmButton = {
                    TextButton(onClick = onReceiptRetryConfirm) {
                        Text(
                            stringResource(R.string.record_receipt_retry_action),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
        )
    }

    if (otherDirtyDraftTypeLabel != null) {
        AlertDialog(
                onDismissRequest = onOtherDraftSwitch,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        stringResource(R.string.record_other_draft_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        stringResource(R.string.record_other_draft_message, otherDirtyDraftTypeLabel),
                        lineHeight = 20.sp
                    )
                },
                dismissButton = {
                    TextButton(onClick = onOtherDraftDiscardExit) {
                        Text(
                            stringResource(R.string.record_other_draft_discard_exit),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onOtherDraftSwitch) {
                        Text(
                            stringResource(R.string.record_other_draft_switch),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
        )
    }
}

@Composable
private fun RecordTopBar(
    currentType: Int,
    onTypeSwitch: (Int) -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.primaryContainer.copy(alpha = .72f))))
            .statusBarsPadding().padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onCancel) {
            Icon(Icons.Filled.Close, stringResource(R.string.cancel), tint = colors.onPrimaryContainer)
        }
        listOf(R.string.expense, R.string.income, R.string.transfer).forEachIndexed { type, title ->
            val selected = currentType == type
            Box(
                Modifier.weight(1f).height(48.dp).selectable(selected, role = Role.Tab) { onTypeSwitch(type) },
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(title), color = colors.onPrimaryContainer.copy(alpha = if (selected) 1f else .72f),
                    fontSize = 17.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                if (selected) {
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                        .width(24.dp).height(3.dp).background(colors.onPrimaryContainer, CircleShape))
                }
            }
        }
        Spacer(Modifier.width(48.dp))
    }
}

@Composable
private fun TransferTargetCard(
    selectedCategoryLabel: String,
    onPickTarget: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onPickTarget)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryBadge(
                categoryName = "转账",
                iconResId = 0,
                size = 48.dp,
                iconSize = 24.dp
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "账本间转账",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    selectedCategoryLabel,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    "选择账本",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun CategoryGridCell(category: Category, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CategoryBadge(
                categoryName = category.name,
                iconResId = category.iconResId,
                size = 42.dp,
                iconSize = 22.dp,
                selected = selected
            )
            Spacer(Modifier.height(3.dp))
            Text(
                    category.name,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatRecordDateLabel(date: Date): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    val isToday = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    return if (isToday) {
        "今天 " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    } else {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(date)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AmountPanel(
        currentType: Int,
        selectedCategoryName: String?,
        label: String,
        labelClickable: Boolean,
        amountInput: String,
        noteText: String,
        noteSuggestions: List<String>,
        tagsText: String,
        accountName: String,
        selectedDate: Date,
        receiptCount: Int,
        onSelectedCategoryClick: () -> Unit,
        onPanelBack: () -> Unit,
        onCycleAccount: () -> Unit,
        onPickDateTime: () -> Unit,
        onSaveAndContinue: () -> Unit,
        onNoteChange: (String) -> Unit,
        onNoteSuggestionClick: (String) -> Unit,
        onHideNoteSuggestion: (String) -> Unit,
        onNoteDone: () -> Unit,
        onReceiptClick: () -> Unit,
        onTagsClick: () -> Unit,
        onVoiceClick: () -> Unit,
        onAiClick: () -> Unit,
        onKey: (String) -> Unit,
        onClear: () -> Unit,
        onDelete: () -> Unit,
        onDone: () -> Unit,
        onHeightChanged: (Int) -> Unit
) {
    Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { onHeightChanged(it.height) }
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                    .imePadding()
                .padding(top = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            // 选中类目、支付账户胶囊与大号金额显示行
            Row(
                    modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onPanelBack)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.back),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                val badgeCategory = if (currentType == 2) "转账" else (selectedCategoryName ?: label)
                CategoryBadge(
                    categoryName = badgeCategory,
                    iconResId = CategoryCatalog.getIconForName(badgeCategory),
                    size = 36.dp,
                    iconSize = 18.dp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                        label,
                        modifier = Modifier
                                .weight(1f)
                                .then(
                                        if (labelClickable) {
                                            Modifier.clickable(onClick = onSelectedCategoryClick)
                                        } else {
                                            Modifier
                                        }
                                ),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                )
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onCycleAccount),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccountBadge(accountName)
                    Text(accountName.ifBlank { "未指定" }, Modifier.padding(horizontal = 6.dp).widthIn(max = 110.dp),
                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Outlined.KeyboardArrowDown, "选择账户", Modifier.size(18.dp))
                }
            }

            val calculating = AmountExpression.hasOperator(amountInput)
            val result = remember(amountInput) { AmountExpression.result(amountInput) }
            val display = when {
                !calculating -> "¥" + formatAmountTextForDisplay(amountInput)
                result != null -> "¥" + result.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                amountInput.endsWith('+') || amountInput.endsWith('-') -> "待输入"
                else -> "超出范围"
            }
            if (calculating) {
                val exprScroll = rememberScrollState()
                LaunchedEffect(amountInput, exprScroll.maxValue) { exprScroll.scrollTo(exprScroll.maxValue) }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        amountInput.replace("+", " + ").replace("-", " − "),
                        Modifier.horizontalScroll(exprScroll),
                        fontFamily = AmountFontFamily,
                        fontSize = 13.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClear), Alignment.Center) {
                    Text(stringResource(R.string.clear), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.weight(1f))
                Text(display, Modifier.padding(horizontal = 6.dp).horizontalScroll(rememberScrollState()),
                    color = if (calculating && result != null && result.signum() <= 0)
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    fontSize = if (display.length > 10 || result == null) 18.sp else 28.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = AmountFontFamily, maxLines = 1)
            }

            // 备注输入条 + 「再记一笔」按钮（PRD §5.1.2.3）
            var noteFocused by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val noteFocusManager = LocalFocusManager.current
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (noteText.isEmpty()) {
                                Text(
                                    stringResource(R.string.add_note_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = noteText,
                                onValueChange = onNoteChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        noteFocusManager.clearFocus()
                                        onNoteDone()
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { noteFocused = it.isFocused }
                            )
                        }
                        if (noteText.isNotEmpty()) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "清空备注",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .clickable { onNoteChange("") }
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onSaveAndContinue)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "再记一笔",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (noteSuggestions.isNotEmpty()) {
                var pendingHideNote by remember { mutableStateOf<String?>(null) }
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lazyRowItems(noteSuggestions, key = { it }) { suggestion ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { onNoteSuggestionClick(suggestion) },
                                    onLongClick = { pendingHideNote = suggestion }
                                )
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    suggestion,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 128.dp)
                                )
                            }
                        }
                    }
                }
                pendingHideNote?.let { target ->
                    AlertDialog(
                        onDismissRequest = { pendingHideNote = null },
                        shape = RoundedCornerShape(24.dp),
                        containerColor = MaterialTheme.colorScheme.surface,
                        title = { Text("隐藏常用备注", fontWeight = FontWeight.Bold) },
                        text = { Text("隐藏常用备注「$target」？不会删除已保存的账单记录。") },
                        dismissButton = {
                            TextButton(onClick = { pendingHideNote = null }) {
                                Text(stringResource(R.string.cancel))
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingHideNote = null
                                onHideNoteSuggestion(target)
                            }) {
                                Text("隐藏", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // 五个辅助工具胶囊（日期时间 / 票据 / 标签 / 语音 / AI，支持窄屏横向滚动防截断）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ActionMetaChip(
                    icon = Icons.Outlined.DateRange,
                    label = formatRecordDateLabel(selectedDate),
                    active = false,
                    modifier = Modifier,
                    onClick = onPickDateTime
                )
                ActionMetaChip(
                    icon = Icons.Outlined.CameraAlt,
                    label = if (receiptCount == 0) "票据" else "票据($receiptCount)",
                    active = receiptCount > 0,
                    modifier = Modifier,
                    onClick = onReceiptClick
                )
                ActionMetaChip(
                    icon = Icons.Outlined.LocalOffer,
                    label = if (tagsText.isEmpty()) "标签" else "#$tagsText",
                    active = tagsText.isNotEmpty(),
                    modifier = Modifier,
                    onClick = onTagsClick
                )
                ActionMetaChip(
                    icon = Icons.Outlined.Mic,
                    label = "语音",
                    active = false,
                    modifier = Modifier,
                    onClick = onVoiceClick
                )
                ActionMetaChip(
                    icon = Icons.Outlined.AutoAwesome,
                    label = "AI",
                    active = false,
                    modifier = Modifier,
                    onClick = onAiClick
                )
            }

            if (!noteFocused) {
                if (noteSuggestions.isNotEmpty()) {
                var pendingHideNote by remember { mutableStateOf<String?>(null) }
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lazyRowItems(noteSuggestions, key = { it }) { suggestion ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { onNoteSuggestionClick(suggestion) },
                                    onLongClick = { pendingHideNote = suggestion }
                                )
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    suggestion,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 128.dp)
                                )
                            }
                        }
                    }
                }
                pendingHideNote?.let { target ->
                    AlertDialog(
                        onDismissRequest = { pendingHideNote = null },
                        shape = RoundedCornerShape(24.dp),
                        containerColor = MaterialTheme.colorScheme.surface,
                        title = { Text("隐藏常用备注", fontWeight = FontWeight.Bold) },
                        text = { Text("隐藏常用备注「$target」？不会删除已保存的账单记录。") },
                        dismissButton = {
                            TextButton(onClick = { pendingHideNote = null }) {
                                Text(stringResource(R.string.cancel))
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingHideNote = null
                                onHideNoteSuggestion(target)
                            }) {
                                Text("隐藏", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
                CalculationKeypad(onKey, onDelete, onDone)
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransferTargetPickerSheet(
    transferTargets: List<Ledger>,
    onDismiss: () -> Unit,
    onPick: (Ledger) -> Unit
) {
    val colors = MaterialTheme.colorScheme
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.transfer_pick_target),
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.onSurface,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            transferTargets.forEach { ledger ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPick(ledger) }
                ) {
                    Text(
                        ledger.name,
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionMetaChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                label,
                color = if (active) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
