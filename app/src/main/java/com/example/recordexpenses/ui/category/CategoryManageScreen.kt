package com.example.recordexpenses.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.recordexpenses.CategoryCatalog
import com.example.recordexpenses.R
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.ui.common.IconRes
import com.example.recordexpenses.ui.common.PageHeader
import com.example.recordexpenses.ui.details.categoryColor

/**
 * 分类管理页（Ivy 风格）：标题行 + 支出/收入胶囊 + 彩色图标分类列表（排序/编辑/删除）
 * + 新增/编辑弹窗（名称 + 图标宫格）+ 删除合并弹窗。
 */
@Composable
fun CategoryManageScreen(
        currentType: Int,
        categories: List<Category>,
        onBack: () -> Unit,
        onSwitchType: (Int) -> Unit,
        onAddClick: () -> Unit,
        onMoveUp: (Category) -> Unit,
        onMoveDown: (Category) -> Unit,
        onEdit: (Category) -> Unit,
        onDelete: (Category) -> Unit
) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        PageHeader(
                title = stringResource(R.string.category_manage),
                onBack = onBack
        ) {
            Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                            .padding(end = 12.dp)
                            .clickable(onClick = onAddClick)
            ) {
                Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(R.string.category_add),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp)
                )
            }
        }

        Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 20.dp)
        ) {
            TypePill(
                    stringResource(R.string.expense),
                    selected = currentType == 0,
                    modifier = Modifier.weight(1f)
            ) { onSwitchType(0) }
            TypePill(
                    stringResource(R.string.income),
                    selected = currentType == 1,
                    modifier = Modifier.weight(1f)
            ) { onSwitchType(1) }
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
            if (categories.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                            stringResource(R.string.category_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 16.dp, vertical = 8.dp
                        )
                ) {
                    // 注意：这里刻意不使用 key。带 key 时 LazyColumn 在可滚动列表上
                    // 对"相邻互换"的重排存在渲染缺陷（被移动项重组后不显示，
                    // 交换后立即缺一行；数据层无误，重新进入页面后恢复）。
                    // 位置复用 + 全量重组在此量级（<40 项）开销可忽略。
                    itemsIndexed(categories) { index, category ->
                        CategoryRow(
                                category = category,
                                canMoveUp = index > 0,
                                canMoveDown = index < categories.size - 1,
                                onMoveUp = { onMoveUp(category) },
                                onMoveDown = { onMoveDown(category) },
                                onEdit = { onEdit(category) },
                                onDelete = { onDelete(category) }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun TypePill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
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

@Composable
private fun CategoryRow(
        category: Category,
        canMoveUp: Boolean,
        canMoveDown: Boolean,
        onMoveUp: () -> Unit,
        onMoveDown: () -> Unit,
        onEdit: () -> Unit,
        onDelete: () -> Unit
) {
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
                modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(categoryColor(category.name))
        ) {
            IconRes(
                    category.iconResId,
                    modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                    contentDescription = category.name,
                    tint = Color.White
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
                category.name,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
        )
        IconAction(
                Icons.Outlined.KeyboardArrowUp,
                enabled = canMoveUp,
                contentDescription = stringResource(R.string.category_move_up),
                onClick = onMoveUp
        )
        IconAction(
                Icons.Outlined.KeyboardArrowDown,
                enabled = canMoveDown,
                contentDescription = stringResource(R.string.category_move_down),
                onClick = onMoveDown
        )
        IconAction(
                Icons.Outlined.Edit,
                enabled = true,
                contentDescription = stringResource(R.string.category_edit),
                onClick = onEdit
        )
        IconAction(
                Icons.Outlined.Delete,
                enabled = true,
                contentDescription = stringResource(R.string.category_delete),
                onClick = onDelete
        )
    }
}

@Composable
private fun IconAction(
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        enabled: Boolean,
        contentDescription: String,
        onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.alpha(if (enabled) 1f else 0.35f)) {
        Icon(
                icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
        )
    }
}

/** 新增/编辑分类弹窗：名称输入 + 图标宫格选择。 */
@Composable
fun CategoryEditDialog(
        category: Category?,
        currentType: Int,
        onDismiss: () -> Unit,
        onConfirm: (String, Int) -> Unit
) {
    var name by remember { mutableStateOf(category?.name ?: "") }
    var selectedIconIndex by remember {
        mutableIntStateOf(
                CategoryCatalog.findIconIndex(
                        category?.iconResId ?: CategoryCatalog.getDefaultIconForType(currentType)
                )
        )
    }
    val iconResIds = remember { CategoryCatalog.getIconResIds().toList() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val iconLabels = remember(context) { CategoryCatalog.getIconLabels(context) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                        stringResource(
                                if (category == null) R.string.category_add else R.string.category_edit
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.height(220.dp)
                ) {
                    gridItemsIndexed(iconResIds) { index, resId ->
                        val selected = index == selectedIconIndex
                        Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedIconIndex = index }
                                        .padding(vertical = 4.dp)
                        ) {
                            Box(
                                    modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(
                                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                            .border(
                                                    2.dp,
                                                    if (selected) MaterialTheme.colorScheme.primary
                                                    else Color.Transparent,
                                                    CircleShape
                                            )
                            ) {
                                IconRes(
                                        resId,
                                        modifier = Modifier
                                                .fillMaxSize()
                                                .padding(11.dp),
                                        contentDescription = iconLabels[index]
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                    iconLabels[index],
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = { onConfirm(name.trim(), iconResIds[selectedIconIndex]) }) {
                        Text(stringResource(R.string.confirm))
                    }
                }
            }
        }
    }
}

/** 删除分类弹窗：选择一个分类承接该分类的账单。 */
@Composable
fun CategoryDeleteDialog(
        source: Category,
        targets: List<Category>,
        onDismiss: () -> Unit,
        onConfirm: (Category) -> Unit
) {
    var selectedIndex by remember { mutableIntStateOf(-1) }
    AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.category_delete)) },
            text = {
                Column {
                    Text(
                            stringResource(R.string.category_delete_summary, source.name),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    targets.forEachIndexed { index, target ->
                        Row(
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedIndex = index }
                                        .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                    modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .border(
                                                    2.dp,
                                                    if (index == selectedIndex) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant,
                                                    CircleShape
                                            )
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                    target.name,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp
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
                        enabled = selectedIndex >= 0,
                        onClick = { onConfirm(targets[selectedIndex]) }
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
    )
}
