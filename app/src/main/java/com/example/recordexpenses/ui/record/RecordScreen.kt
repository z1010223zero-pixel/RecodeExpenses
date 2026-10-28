package com.example.recordexpenses.ui.record

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R
import com.example.recordexpenses.domain.AiEntryPolicy
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.ui.common.IconRes
import com.example.recordexpenses.ui.details.TextInputDialog
import java.util.Locale

/** 记账页（Compose + M3）：支出/收入/转账 tab + 分类宫格 + 底部金额面板（语音/AI/票据/标签 + 金额键盘）。 */
@Composable
fun RecordScreen(
        currentType: Int,
        categories: List<Category>,
        selectedCategoryName: String?,
        selectedCategoryLabel: String,
        amountText: String,
        noteText: String,
        tagsText: String,
        receiptCount: Int,
        panelVisible: Boolean,
        noteDialogVisible: Boolean,
        tagsDialogVisible: Boolean,
        aiDialogVisible: Boolean,
        aiDraft: AiEntryPolicy.AiDraft?,
        transferPickerVisible: Boolean,
        transferTargets: List<Ledger>,
        onTypeSwitch: (Int) -> Unit,
        onCancel: () -> Unit,
        onCategoryClick: (Category) -> Unit,
        onSelectedCategoryClick: () -> Unit,
        onPanelBack: () -> Unit,
        onNoteClick: () -> Unit,
        onNoteConfirm: (String) -> Unit,
        onNoteDismiss: () -> Unit,
        onTagsClick: () -> Unit,
        onTagsConfirm: (String) -> Unit,
        onTagsDismiss: () -> Unit,
        onReceiptClick: () -> Unit,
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
        onDone: () -> Unit,
        undoMessage: String? = null,
        onUndo: () -> Unit = {},
        onUndoMessageShown: () -> Unit = {}
) {
    val density = LocalDensity.current
    var panelHeightPx by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    val undoActionLabel = stringResource(R.string.undo)
    LaunchedEffect(undoMessage) {
        undoMessage?.let { message ->
            val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = undoActionLabel,
                    duration = androidx.compose.material3.SnackbarDuration.Long
            )
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                onUndo()
            }
            onUndoMessageShown()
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
                LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 16.dp,
                                bottom = with(density) {
                                    if (panelVisible && panelHeightPx > 0) {
                                        panelHeightPx.toDp() + 12.dp
                                    } else {
                                        16.dp
                                    }
                                }
                        ),
                        modifier = Modifier.weight(1f)
                ) {
                    items(categories, key = { it.name }) { category ->
                        CategoryGridCell(
                                category = category,
                                selected = category.name == selectedCategoryName,
                                onClick = { onCategoryClick(category) }
                        )
                    }
                }
            } else {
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
                    label = selectedCategoryLabel,
                    labelClickable = currentType == 2,
                    amountDisplay = formatAmountTextForDisplay(amountText),
                    noteText = noteText,
                    tagsText = tagsText,
                    receiptCount = receiptCount,
                    onSelectedCategoryClick = onSelectedCategoryClick,
                    onPanelBack = onPanelBack,
                    onNoteClick = onNoteClick,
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

        androidx.compose.material3.SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (noteDialogVisible) {
        TextInputDialog(
                title = stringResource(R.string.note_title),
                initialValue = noteText,
                placeholder = stringResource(R.string.note_hint),
                onDismiss = onNoteDismiss,
                onConfirm = onNoteConfirm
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

    if (aiDialogVisible) {
        TextInputDialog(
                title = stringResource(R.string.ai_parse_title),
                initialValue = "",
                placeholder = stringResource(R.string.ai_parse_hint),
                singleLine = false,
                minLines = 2,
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
                title = { Text(stringResource(R.string.ai_draft_confirm_title)) },
                text = { Text(message) },
                dismissButton = {
                    TextButton(onClick = onAiDraftDismiss) { Text(stringResource(R.string.cancel)) }
                },
                confirmButton = {
                    TextButton(onClick = onAiDraftConfirm) { Text(stringResource(R.string.confirm)) }
                }
        )
    }

    if (transferPickerVisible) {
        AlertDialog(
                onDismissRequest = onTransferPickerDismiss,
                title = { Text(stringResource(R.string.transfer_pick_target)) },
                text = {
                    Column {
                        transferTargets.forEach { ledger ->
                            Text(
                                    ledger.name,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onTransferPick(ledger) }
                                            .padding(vertical = 12.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onTransferPickerDismiss) {
                        Text(stringResource(R.string.cancel))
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
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
        ) {
            TypeTab(
                    stringResource(R.string.expense),
                    selected = currentType == 0,
                    modifier = Modifier.weight(1f)
            ) { onTypeSwitch(0) }
            TypeTab(
                    stringResource(R.string.income),
                    selected = currentType == 1,
                    modifier = Modifier.weight(1f)
            ) { onTypeSwitch(1) }
            TypeTab(
                    stringResource(R.string.transfer),
                    selected = currentType == 2,
                    modifier = Modifier.weight(1f)
            ) { onTypeSwitch(2) }
            Box(
                    modifier = Modifier
                            .fillMaxHeight()
                            .clickable(onClick = onCancel)
                            .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
            ) {
                Text(
                        stringResource(R.string.cancel),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
private fun TypeTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
            modifier = modifier
                    .fillMaxHeight()
                    .background(
                            if (selected) MaterialTheme.colorScheme.background else Color.Transparent,
                            RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
                    )
                    .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
    ) {
        Text(
                label,
                color = if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
                fontSize = 18.sp
        )
    }
}

@Composable
private fun CategoryGridCell(category: Category, selected: Boolean, onClick: () -> Unit) {
    Column(
            modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
                modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                                if (selected) colorResource(R.color.categorySelected)
                                else colorResource(R.color.surfaceMuted)
                        )
        ) {
            IconRes(
                    category.iconResId,
                    modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                    contentDescription = category.name
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
                category.name,
                color = if (selected) colorResource(R.color.primaryDark)
                else MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp
        )
    }
}

@Composable
private fun AmountPanel(
        label: String,
        labelClickable: Boolean,
        amountDisplay: String,
        noteText: String,
        tagsText: String,
        receiptCount: Int,
        onSelectedCategoryClick: () -> Unit,
        onPanelBack: () -> Unit,
        onNoteClick: () -> Unit,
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
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
            modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { onHeightChanged(it.height) }
    ) {
        Column {
            Row(
                    modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                        stringResource(R.string.back),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp,
                        modifier = Modifier.clickable(onClick = onPanelBack)
                )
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
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                )
                Text(
                        amountDisplay,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                )
            }
            PanelMetaRow(modifier = Modifier.clickable(onClick = onNoteClick)) {
                Text(
                        if (noteText.isEmpty()) stringResource(R.string.add_note_hint)
                        else stringResource(R.string.note_prefix, noteText),
                        color = if (noteText.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                )
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                PanelMetaRow(
                        modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onReceiptClick)
                ) {
                    Text(
                            if (receiptCount == 0) stringResource(R.string.receipt_add_hint)
                            else stringResource(R.string.receipt_selected_count, receiptCount),
                            color = if (receiptCount == 0) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp
                    )
                }
                PanelMetaRow(
                        modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onTagsClick)
                ) {
                    Text(
                            if (tagsText.isEmpty()) stringResource(R.string.tags_hint_empty)
                            else stringResource(R.string.tags_prefix) + tagsText,
                            color = if (tagsText.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                PanelMetaRow(
                        modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onVoiceClick)
                ) {
                    Text(
                            stringResource(R.string.voice_entry_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                    )
                }
                PanelMetaRow(
                        modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onAiClick)
                ) {
                    Text(
                            stringResource(R.string.ai_entry_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            textAlign = TextAlign.End
                    )
                }
            }
            AmountKeypad(onKey = onKey, onClear = onClear, onDelete = onDelete, onDone = onDone)
        }
    }
}

/** 面板中的可点按信息行（对齐原 cardBackground 条目行）。 */
@Composable
private fun PanelMetaRow(
        modifier: Modifier = Modifier,
        content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(
            modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}
