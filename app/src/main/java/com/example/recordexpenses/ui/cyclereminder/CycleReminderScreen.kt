package com.example.recordexpenses.ui.cyclereminder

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R
import com.example.recordexpenses.domain.CycleReminderPolicy
import com.example.recordexpenses.model.Reminder
import com.example.recordexpenses.ui.CycleReminderViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ReminderRow(
    val id: Long,
    val name: String,
    val cadence: String,
    val note: String,
    val enabled: Boolean
)

private fun Reminder.toRow(): ReminderRow? {
    // name/note 存在 payload 里，Reminder 实体本身只有调度字段
    val spec = CycleReminderPolicy.decode(payload) ?: return ReminderRow(
        id = id,
        name = "提醒数据异常",
        cadence = "",
        note = "",
        enabled = enabled == 1
    )
    val cadence = if (spec.kind == CycleReminderPolicy.Kind.DAY_OF_MONTH) {
        "每月 ${spec.value} 号"
    } else {
        "每 ${spec.value} 天"
    }
    return ReminderRow(id, spec.name, cadence, spec.note, enabled == 1)
}

/** 周期提醒页（Compose + M3）：列表、启用开关、删除确认、新增弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleReminderScreen(viewModel: CycleReminderViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val rows = remember { mutableStateOf<List<ReminderRow>>(emptyList()) }
    val refreshKey = remember { mutableIntStateOf(0) }
    val deleteTarget = remember { mutableStateOf<ReminderRow?>(null) }
    val showAddDialog = remember { mutableStateOf(false) }
    val loading = remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun notify(resId: Int) {
        notify(context.getString(resId))
    }

    LaunchedEffect(refreshKey.value) {
        viewModel.loadReminders(
            { loaded -> rows.value = loaded.mapNotNull { it.toRow() } },
            { notify("提醒加载失败，请重试") }
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.cycle_reminder_manage)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { showAddDialog.value = true }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cycle_reminder_add))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (loading.value) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else if (rows.value.isEmpty()) {
                EmptyState(Modifier.align(Alignment.Center))
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(rows.value, key = { it.id }) { row ->
                        ReminderCard(
                            row = row,
                            onToggle = {
                                viewModel.toggleReminder(row.id, {
                                    notify(
                                        if (row.enabled) R.string.cycle_reminder_toggle_off
                                        else R.string.cycle_reminder_toggle_on
                                    )
                                    refreshKey.value++
                                }, { notify("操作失败，请重试") })
                            },
                            onDelete = { deleteTarget.value = row }
                        )
                    }
                }
            }
        }
    }

    deleteTarget.value?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget.value = null },
            title = { Text(stringResource(R.string.cycle_reminder_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.cycle_reminder_delete_message,
                        "${target.name} · ${target.cadence}"
                    )
                )
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget.value = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget.value = null
                    viewModel.deleteReminder(target.id, { refreshKey.value++ },
                        { notify("删除失败，请重试") })
                }) { Text(stringResource(R.string.delete)) }
            }
        )
    }

    if (showAddDialog.value) {
        AddReminderDialog(
            onDismiss = { showAddDialog.value = false },
            onConfirm = { name, kind, value, note ->
                val anchorDate = if (kind == CycleReminderPolicy.Kind.INTERVAL_DAYS) {
                    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                } else {
                    null
                }
                viewModel.addReminder(name, kind, value, note, anchorDate, {
                    showAddDialog.value = false
                    notify(R.string.cycle_reminder_add_success)
                    refreshKey.value++
                }, { notify("保存失败，请重试") })
            },
            onInvalidName = { notify(R.string.cycle_reminder_name_required) },
            onInvalidValue = { maxValue ->
                notify(context.getString(R.string.cycle_reminder_invalid_value, maxValue))
            }
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.cycle_reminder_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderCard(row: ReminderRow, onToggle: () -> Unit, onDelete: () -> Unit) {
    Card(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${row.name} · ${row.cadence}",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp
                )
                if (row.note.isNotEmpty()) {
                    Text(
                        row.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(checked = row.enabled, onCheckedChange = { onToggle() })
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddReminderDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, CycleReminderPolicy.Kind, Int, String) -> Unit,
    onInvalidName: () -> Unit,
    onInvalidValue: (Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var valueText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var monthly by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cycle_reminder_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.cycle_reminder_name_label)) },
                    placeholder = { Text(stringResource(R.string.cycle_reminder_name_hint)) },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = monthly,
                        onClick = { monthly = true },
                        label = { Text(stringResource(R.string.cycle_reminder_kind_month)) }
                    )
                    FilterChip(
                        selected = !monthly,
                        onClick = { monthly = false },
                        label = { Text(stringResource(R.string.cycle_reminder_kind_interval)) }
                    )
                }
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it.filter { c -> c.isDigit() }.take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.cycle_reminder_value_label)) },
                    placeholder = {
                        Text(
                            stringResource(
                                if (monthly) R.string.cycle_reminder_value_month_hint
                                else R.string.cycle_reminder_value_interval_hint
                            )
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.cycle_reminder_note_label)) },
                    placeholder = { Text(stringResource(R.string.cycle_reminder_note_hint)) },
                    singleLine = true
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmedName = name.trim()
                if (trimmedName.isEmpty()) {
                    onInvalidName()
                    return@TextButton
                }
                val value = valueText.trim().toIntOrNull() ?: -1
                val kind = if (monthly) CycleReminderPolicy.Kind.DAY_OF_MONTH
                else CycleReminderPolicy.Kind.INTERVAL_DAYS
                val maxValue = if (kind == CycleReminderPolicy.Kind.DAY_OF_MONTH) 28 else 365
                if (value < 1 || value > maxValue) {
                    onInvalidValue(maxValue)
                    return@TextButton
                }
                onConfirm(trimmedName, kind, value, note.trim())
            }) { Text(stringResource(R.string.confirm)) }
        }
    )
}
