package com.example.recordexpenses.ui.category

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.example.recordexpenses.ui.common.CategoryBadge
import com.example.recordexpenses.ui.common.PageHeader

/**
 * 分类管理页（现代卡片与双色徽章升级版）：
 * 标题行 + 分段支出/收入切换器 + 高清矢量图标分类列表 + 新增/编辑弹窗 + 删除合并弹窗。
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
                            contentDescription = stringResource(R.string.category_add),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.category_add),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(44.dp)
        ) {
            Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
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
        }

        Spacer(Modifier.height(14.dp))
        Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                shadowElevation = 1.dp,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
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
                        contentPadding = PaddingValues(
                                horizontal = 16.dp, vertical = 8.dp
                        )
                ) {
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
                        if (index != categories.size - 1) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun TypePill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        label = "catTypeBg"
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
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center
            )
        }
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
                    .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryBadge(
                categoryName = category.name,
                iconResId = category.iconResId,
                size = 42.dp,
                iconSize = 21.dp
        )
        Spacer(Modifier.width(14.dp))
        Text(
                category.name,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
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
        icon: ImageVector,
        enabled: Boolean,
        contentDescription: String,
        onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.3f)
    ) {
        Icon(
                icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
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
    val context = LocalContext.current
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
                        placeholder = { Text(stringResource(R.string.category_name_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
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
                            CategoryBadge(
                                categoryName = iconLabels[index].removeSuffix("图标"),
                                iconResId = resId,
                                size = 44.dp,
                                iconSize = 22.dp,
                                selected = selected
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                    iconLabels[index].removeSuffix("图标"),
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = { onConfirm(name.trim(), iconResIds[selectedIconIndex]) }) {
                        Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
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
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    stringResource(R.string.category_delete),
                    fontWeight = FontWeight.Bold
                )
            },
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
                                                    if (index == selectedIndex) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant,
                                                    CircleShape
                                            )
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                    target.name,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Normal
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
                    Text(
                        stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
    )
}
