package com.example.recordexpenses.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.DataTransferManager
import com.example.recordexpenses.R
import com.example.recordexpenses.domain.PinLockPolicy
import com.example.recordexpenses.ui.common.PageHeader
import com.example.recordexpenses.ui.theme.IncomeGreen

/** 设置页（现代分组卡片升级版）：统一 PageHeader + 纯白圆角分组卡 + 筛选导出 CSV 弹窗 + 整包 ZIP 备份恢复。 */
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
    onExportClick: () -> Unit = {},
    onExportScoped: (Int, Boolean) -> Unit = { _, _ -> onExportClick() },
    onImportClick: () -> Unit,
    onExportBackupZipClick: () -> Unit = {},
    onRestoreBackupZipClick: () -> Unit = {},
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
    var showExportScopeDialog by remember { mutableStateOf(false) }
    val pinFormatError = stringResource(R.string.lock_pin_format_error)
    val pinMismatch = stringResource(R.string.lock_pin_mismatch)

    Scaffold(
        topBar = {
            PageHeader(
                title = stringResource(R.string.settings),
                onBack = onBack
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard(title = stringResource(R.string.import_export)) {
                SettingsRow(
                    title = stringResource(R.string.export_excel),
                    subtitle = "支持按本月 / 本年 / 全部时间及账本范围筛选导出 CSV",
                    onClick = { showExportScopeDialog = true }
                )
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.import_excel),
                    subtitle = stringResource(R.string.import_desc),
                    onClick = onImportClick
                )
                RowDivider()
                SettingsRow(
                    title = "导出全量备份包（ZIP）",
                    subtitle = "打包全部账单、手帐记录及票据/手帐图片，适合跨机完整迁移",
                    onClick = onExportBackupZipClick
                )
                RowDivider()
                SettingsRow(
                    title = "从全量备份包恢复（ZIP）",
                    subtitle = "一键导入备份包中的账单、手帐与本地图片附件",
                    onClick = onRestoreBackupZipClick
                )
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.recycle_bin),
                    subtitle = stringResource(R.string.recycle_bin_hint),
                    onClick = onRecycleBinClick
                )
            }

            SectionCard(title = stringResource(R.string.preferences)) {
                SettingsRow(
                    title = stringResource(R.string.category_manage),
                    subtitle = stringResource(R.string.category_manage_desc),
                    onClick = onCategoryManageClick
                )
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.ledger_manage),
                    subtitle = stringResource(R.string.ledger_manage_desc),
                    onClick = onLedgerManageClick
                )
                RowDivider()
                SwitchRow(
                    title = stringResource(R.string.reminder_switch),
                    checked = reminderEnabled,
                    onCheckedChange = onReminderEnabledChange
                )
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.reminder_time),
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                reminderTime,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    },
                    onClick = { showTimePicker = true }
                )
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.cycle_reminder_manage),
                    subtitle = stringResource(R.string.cycle_reminder_manage_desc),
                    onClick = onCycleRemindersClick
                )
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.ai_config),
                    subtitle = stringResource(R.string.ai_config_desc),
                    onClick = { showAiDialog = true }
                )
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.payment_notice),
                    subtitle = stringResource(R.string.payment_notice_desc),
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (paymentNoticeEnabled) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                stringResource(
                                    if (paymentNoticeEnabled) R.string.payment_notice_enabled
                                    else R.string.payment_notice_disabled
                                ),
                                color = if (paymentNoticeEnabled) IncomeGreen
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    },
                    onClick = onPaymentNoticeClick
                )
                RowDivider()
                SwitchRow(
                    title = stringResource(R.string.security_switch),
                    checked = securityEnabled,
                    onCheckedChange = { checked ->
                        if (checked) showSetPinDialog = true else showDisablePinDialog = true
                    }
                )
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.about_app),
                    onClick = { showAboutDialog = true }
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showExportScopeDialog) {
        ExportCsvScopeDialog(
            onDismiss = { showExportScopeDialog = false },
            onConfirm = { timeScope, currentLedgerOnly ->
                showExportScopeDialog = false
                onExportScoped(timeScope, currentLedgerOnly)
            }
        )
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
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.reminder_time), fontWeight = FontWeight.Bold) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(onClick = {
                    showTimePicker = false
                    onReminderTimeChange(
                        String.format("%02d:%02d", timePickerState.hour, timePickerState.minute)
                    )
                }) { Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold) }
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
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.about_app), fontWeight = FontWeight.Bold) },
            text = { Text(aboutMessage, lineHeight = 20.sp) },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun ExportCsvScopeDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int, Boolean) -> Unit
) {
    var timeScope by remember { mutableIntStateOf(DataTransferManager.SCOPE_ALL_TIME) }
    var currentLedgerOnly by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                "选择 CSV 导出范围",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "时间范围",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val timeOptions = listOf(
                        DataTransferManager.SCOPE_CURRENT_MONTH to "本月账单",
                        DataTransferManager.SCOPE_CURRENT_YEAR to "本年账单",
                        DataTransferManager.SCOPE_ALL_TIME to "全部时间"
                    )
                    timeOptions.forEach { (scopeVal, label) ->
                        val selected = timeScope == scopeVal
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { timeScope = scopeVal }
                        ) {
                            Text(
                                label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }

                Text(
                    "账本范围",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val ledgerOptions = listOf(
                        false to "全部账本",
                        true to "仅当前账本"
                    )
                    ledgerOptions.forEach { (onlyCurrent, label) ->
                        val selected = currentLedgerOnly == onlyCurrent
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { currentLedgerOnly = onlyCurrent }
                        ) {
                            Text(
                                label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(timeScope, currentLedgerOnly) }) {
                Text("开始导出", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 1.dp
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(
                title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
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
            .clip(RoundedCornerShape(12.dp))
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
            Text(
                title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) {
            trailing.invoke()
        } else if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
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
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(hints.getOrElse(0) { "" }) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
                        shape = RoundedCornerShape(14.dp),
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
                Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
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
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.ai_config), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_config_endpoint_label)) },
                    placeholder = { Text(stringResource(R.string.ai_config_endpoint_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_config_model_label)) },
                    placeholder = { Text(stringResource(R.string.ai_config_model_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_config_key_label)) },
                    placeholder = { Text(stringResource(R.string.ai_config_key_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
            }) { Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold) }
        }
    )
}
