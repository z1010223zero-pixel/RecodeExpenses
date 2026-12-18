package com.example.recordexpenses.ui.ledger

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.R
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.ui.common.PageHeader

/**
 * 账本管理页：支持选择「全部账本（汇总统计）」或任意独立账本，并支持新建、重命名、安全删除迁移账本。
 */
@Composable
fun LedgerManageScreen(
        ledgers: List<Ledger>,
        activeLedgerId: Long,
        onBack: () -> Unit,
        onAddClick: () -> Unit,
        onSwitchLedger: (Ledger) -> Unit,
        onRenameLedger: (Ledger) -> Unit = {},
        onDeleteLedger: (Ledger) -> Unit = {}
) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        PageHeader(
                title = stringResource(R.string.ledger_manage),
                onBack = onBack
        ) {
            Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onAddClick)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                            Icons.Filled.Add,
                            contentDescription = stringResource(R.string.ledger_add),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.ledger_add),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Text(
                stringResource(R.string.ledger_tip),
                modifier = Modifier.padding(horizontal = 18.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
        )

        Spacer(Modifier.height(12.dp))
        LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 顶部固定项：全部账本汇总统计（PRD §5.3.3）
            item(key = "all_ledgers") {
                val isAllSelected = activeLedgerId == ExpenseRepository.ALL_LEDGERS_ID
                val allVirtualLedger = Ledger("全部账本", 0, null, null).apply {
                    id = ExpenseRepository.ALL_LEDGERS_ID
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (isAllSelected) 1.5.dp else 1.dp,
                        if (isAllSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    ),
                    shadowElevation = if (isAllSelected) 2.dp else 0.5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSwitchLedger(allVirtualLedger) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isAllSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.PieChart,
                                    contentDescription = null,
                                    tint = if (isAllSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "全部账本（汇总视图）",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "跨账本合并展示收支明细、年账单与图表分析",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        if (isAllSelected) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    stringResource(R.string.ledger_current_badge),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(ledgers, key = { _, ledger -> ledger.id }) { _, ledger ->
                val isCurrent = ledger.id == activeLedgerId
                val canDelete = ledger.isDefault == 0 && ledgers.size > 1
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (isCurrent) 1.5.dp else 1.dp,
                        if (isCurrent) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    ),
                    shadowElevation = if (isCurrent) 2.dp else 0.5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSwitchLedger(ledger) }
                ) {
                    Row(
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                        ledger.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                )
                                if (ledger.isDefault != 0) {
                                    Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                                stringResource(R.string.ledger_default_badge),
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (!ledger.createdAt.isNullOrEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "创建于 ${ledger.createdAt}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (isCurrent) {
                            Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                        stringResource(R.string.ledger_current_badge),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        LedgerIconAction(
                                icon = Icons.Outlined.Edit,
                                dimmed = false,
                                contentDescription = stringResource(R.string.ledger_rename),
                                onClick = { onRenameLedger(ledger) }
                        )
                        LedgerIconAction(
                                icon = Icons.Outlined.Delete,
                                dimmed = !canDelete,
                                contentDescription = stringResource(R.string.ledger_delete),
                                onClick = { onDeleteLedger(ledger) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerIconAction(
        icon: ImageVector,
        dimmed: Boolean,
        contentDescription: String,
        onClick: () -> Unit
) {
    IconButton(
            onClick = onClick,
            modifier = Modifier
                    .size(34.dp)
                    .alpha(if (dimmed) 0.32f else 1f)
    ) {
        Icon(
                icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
        )
    }
}

/** 重命名账本弹窗：预填原名称并做空白/重名校验。 */
@Composable
fun LedgerRenameDialog(
        ledger: Ledger,
        onDismiss: () -> Unit,
        onConfirm: (String) -> Unit
) {
    var name by remember(ledger.id) { mutableStateOf(ledger.name) }
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                        stringResource(R.string.ledger_rename),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                )
            },
            text = {
                OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = { Text(stringResource(R.string.ledger_name_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = { onConfirm(name.trim()) }) {
                    Text(
                            stringResource(R.string.confirm),
                            fontWeight = FontWeight.Bold
                    )
                }
            }
    )
}

/** 删除账本弹窗：选择承接账单与转账记录的目标账本并二次确认。 */
@Composable
fun LedgerDeleteDialog(
        source: Ledger,
        targets: List<Ledger>,
        onDismiss: () -> Unit,
        onConfirm: (Ledger) -> Unit
) {
    var selectedIndex by remember(source.id) { mutableIntStateOf(-1) }
    val selectedTarget = targets.getOrNull(selectedIndex)
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                        stringResource(R.string.ledger_delete),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                )
            },
            text = {
                Column {
                    Text(
                            stringResource(R.string.ledger_delete_summary, source.name),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState())
                    ) {
                        targets.forEachIndexed { index, target ->
                            val selected = index == selectedIndex
                            Row(
                                    modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedIndex = index }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                        modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .border(
                                                        2.dp,
                                                        if (selected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.outlineVariant,
                                                        CircleShape
                                                ),
                                        contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Box(
                                                modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                        target.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                )
                                if (target.isDefault != 0) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                            "（${stringResource(R.string.ledger_default_badge)}）",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                    if (selectedTarget != null) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                    stringResource(
                                            R.string.ledger_delete_confirm_notice,
                                            source.name,
                                            selectedTarget.name
                                    ),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(
                        enabled = selectedTarget != null,
                        onClick = { selectedTarget?.let(onConfirm) }
                ) {
                    Text(
                            stringResource(R.string.delete),
                            color = if (selectedTarget != null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                            fontWeight = FontWeight.Bold
                    )
                }
            }
    )
}
