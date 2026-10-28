package com.example.recordexpenses.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.recordexpenses.R
import com.example.recordexpenses.domain.PinLockPolicy

/** 设置页（Compose + M3）：分组卡 + 行组件；对话框在校验通过后回调持久化。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    reminderEnabled: Boolean,
    reminderTime: String,
    securityEnabled: Boolean,
    paymentNoticeEnabled: Boolean,
    aiEndpoint: String,
    aiModel: String,
    aiApiKey: String,
    aboutMessage: String,
    snackbarHostState: SnackbarHostState,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    onReminderEnabledChange: (Boolean) -> Unit,
    onReminderTimeChange: (String) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: (String) -> Unit,
    onSaveAiConfig: (String, String, String) -> Unit,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onRecycleBinClick: () -> Unit,
    onCycleRemindersClick: () -> Unit,
    onAiConfigClick: () -> Unit,
    onPaymentNoticeClick: () -> Unit,
    onCategoryManageClick: () -> Unit,
    onLedgerManageClick: () -> Unit,
    onAboutClick: () -> Unit
) {
    var showTimePicker by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    val pinFormatError = stringResource(R.string.lock_pin_format_error)
    val pinMismatch = stringResource(R.string.lock_pin_mismatch)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionCard(title = stringResource(R.string.import_export)) {
                SettingsRow(
                    title = stringResource(R.string.export_excel),
                    subtitle = stringResource(R.string.export_desc),
                    onClick = onExportClick
                )
                SettingsRow(
                    title = stringResource(R.string.recycle_bin),
                    subtitle = stringResource(R.string.recycle_bin_hint),
                    onClick = onRecycleBinClick
                )
                SettingsRow(
                    title = stringResource(R.string.import_excel),
                    subtitle = stringResource(R.string.import_desc),
                    onClick = onImportClick
                )
            }

            SectionCard(title = stringResource(R.string.preferences)) {
                SwitchRow(
                    title = stringResource(R.string.reminder_switch),
                    checked = reminderEnabled,
                    onCheckedChange = onReminderEnabledChange
                )
                SettingsRow(
                    title = stringResource(R.string.reminder_time),
                    trailing = { Text(reminderTime, color = MaterialTheme.colorScheme.primary) },
                    onClick = { showTimePicker = true }
                )
                SettingsRow(
                    title = stringResource(R.string.cycle_reminder_manage),
                    subtitle = stringResource(R.string.cycle_reminder_manage_desc),
                    onClick = onCycleRemindersClick
                )
                SettingsRow(
                    title = stringResource(R.string.ai_config),
                    subtitle = stringResource(R.string.ai_config_desc),
                    onClick = { showAiDialog = true }
                )
                SettingsRow(
                    title = stringResource(R.string.payment_notice),
                    subtitle = stringResource(R.string.payment_notice_desc),
                    trailing = {
                        Text(
                            stringResource(
                                if (paymentNoticeEnabled) R.string.payment_notice_enabled
                                else R.string.payment_notice_disabled
                            ),
                            color = if (paymentNoticeEnabled) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = onPaymentNoticeClick
                )
                SwitchRow(
                    title = stringResource(R.string.security_switch),
                    checked = securityEnabled,
                    onCheckedChange = { checked ->
                        if (checked) showSetPinDialog = true else showDisablePinDialog = true
                    }
                )
                SettingsRow(
                    title = stringResource(R.string.category_manage),
                    subtitle = stringResource(R.string.category_manage_desc),
                    onClick = onCategoryManageClick
                )
                SettingsRow(
                    title = stringResource(R.string.ledger_manage),
                    subtitle = stringResource(R.string.ledger_manage_desc),
                    onClick = onLedgerManageClick
                )
                SettingsRow(
                    title = stringResource(R.string.about_app),
                    onClick = { showAboutDialog = true }
                )
            }
        }
    }

    if (showTimePicker) {
        val initial = reminderTime.split(":")
        val timePickerState = rememberTimePickerState(
            initialHour = initial.getOrNull(0)?.toIntOrNull() ?: 20,
            initialMinute = initial.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.reminder_time)) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(onClick = {
                    showTimePicker = false
                    onReminderTimeChange(
                        String.format("%02d:%02d", timePickerState.hour, timePickerState.minute)
                    )
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showSetPinDialog) {
        PinInputDialog(
            title = stringResource(R.string.lock_set_title),
            hints = listOf(
                stringResource(R.string.lock_pin_hint),
                stringResource(R.string.lock_pin_confirm_hint)
            ),
            onDismiss = { showSetPinDialog = false },
            onConfirm = { pin, confirm ->
                if (!PinLockPolicy.isValidPin(pin)) {
                    onShowMessage(pinFormatError)
                } else if (pin != confirm) {
                    onShowMessage(pinMismatch)
                } else {
                    onSetPin(pin)
                    showSetPinDialog = false
                }
            }
        )
    }

    if (showDisablePinDialog) {
        PinInputDialog(
            title = stringResource(R.string.lock_disable_title),
            hints = listOf(stringResource(R.string.lock_disable_hint)),
            onDismiss = { showDisablePinDialog = false },
            onConfirm = { pin, _ ->
                onDisablePin(pin)
                showDisablePinDialog = false
            }
        )
    }

    if (showAiDialog) {
        // 回填已保存配置：否则用户只想改模型名时确认会把 endpoint/key 覆盖为空
        AiConfigDialog(
            initialEndpoint = aiEndpoint,
            initialModel = aiModel,
            initialApiKey = aiApiKey,
            onDismiss = { showAiDialog = false },
            onConfirm = { endpoint, model, key ->
                onSaveAiConfig(endpoint, model, key)
                showAiDialog = false
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(stringResource(R.string.about_app)) },
            text = { Text(aboutMessage) },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(stringResource(R.string.confirm))
                }
            }
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PinInputDialog(
    title: String,
    hints: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(hints.getOrElse(0) { "" }) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                if (hints.size > 1) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it.filter { c -> c.isDigit() }.take(6) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(hints[1]) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pin.trim(), confirm.trim()) }) {
                Text(stringResource(R.string.confirm))
            }
        }
    )
}

@Composable
private fun AiConfigDialog(
    initialEndpoint: String,
    initialModel: String,
    initialApiKey: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var endpoint by remember { mutableStateOf(initialEndpoint) }
    var model by remember { mutableStateOf(initialModel) }
    var key by remember { mutableStateOf(initialApiKey) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_config)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_config_endpoint_label)) },
                    placeholder = { Text(stringResource(R.string.ai_config_endpoint_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_config_model_label)) },
                    placeholder = { Text(stringResource(R.string.ai_config_model_hint)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_config_key_label)) },
                    placeholder = { Text(stringResource(R.string.ai_config_key_hint)) },
                    singleLine = true,
                    // 与 PIN 输入一致：API Key 不明文回显
                    visualTransformation = PasswordVisualTransformation()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(endpoint.trim(), model.trim(), key.trim())
            }) { Text(stringResource(R.string.confirm)) }
        }
    )
}
