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
import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.R
import com.example.recordexpenses.domain.CloudSyncPolicy
import com.example.recordexpenses.domain.PinLockPolicy
import com.example.recordexpenses.ui.common.PageHeader
import com.example.recordexpenses.ui.theme.IncomeGreen

/** 设置页（现代分组卡片升级版）：新增「多设备云端同步（坚果云 / WebDAV / S3）」分组卡片与配置弹窗。 */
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
    cloudConfig: ProfileStore.CloudSyncConfig? = null,
    cloudSyncing: Boolean = false,
    aboutMessage: String,
    snackbarHostState: SnackbarHostState,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    onReminderEnabledChange: (Boolean) -> Unit,
    onReminderTimeChange: (String) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: (String) -> Unit,
    onSaveAiConfig: (String, String, String) -> Unit,
    onSaveCloudConfig: (String, String, String, String, String, String, String, Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onToggleCloudAutoSync: (Boolean) -> Unit = {},
    onSyncCloudNow: () -> Unit = {},
    onPullCloudNow: () -> Unit = {},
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
    var showCloudDialog by remember { mutableStateOf(false) }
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
            // 多设备云端同步卡片（坚果云 / 自定义 WebDAV / S3）
            SectionCard(title = "多设备云端同步（坚果云 / WebDAV / S3）") {
                Text(
                    "同步会将账单、手帐和图片以未加密 ZIP 发送到你配置的服务器。仅合并新增记录，已删除或修改前的记录可能重新出现。请仅使用可信的私有空间。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val configured = cloudConfig?.isConfigured == true
                val protocolLabel = when (cloudConfig?.protocol) {
                    ProfileStore.CLOUD_PROTOCOL_S3 -> "S3 对象存储"
                    ProfileStore.CLOUD_PROTOCOL_WEBDAV -> "自定义 WebDAV"
                    else -> "坚果云 WebDAV"
                }
                val configSubtitle = if (configured) {
                    "$protocolLabel · ${cloudConfig?.username ?: ""}"
                } else {
                    "使用 HTTPS 连接坚果云、WebDAV 或 S3；覆盖已有文件需要服务器支持强 ETag"
                }
                SettingsRow(
                    title = "云端同步连接配置",
                    subtitle = configSubtitle,
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (configured) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                if (configured) "已配置" else "未配置",
                                color = if (configured) IncomeGreen
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    },
                    onClick = { showCloudDialog = true }
                )
                RowDivider()
                SwitchRow(
                    title = "记账后与后台自动云同步",
                    checked = cloudConfig?.autoSyncEnabled == true,
                    onCheckedChange = onToggleCloudAutoSync
                )
                RowDivider()
                val lastSyncSubtitle = when {
                    cloudSyncing -> "正在与云端传输并合并数据…"
                    !cloudConfig?.lastSyncTime.isNullOrEmpty() ->
                        "${cloudConfig?.lastSyncTime} · ${cloudConfig?.lastSyncStatus}"
                    else -> "先合并新增记录，再上传账单、手帐及图片。编辑和删除不会跨设备同步"
                }
                SettingsRow(
                    title = if (cloudSyncing) "正在同步…" else "立即双向合并同步",
                    subtitle = lastSyncSubtitle,
                    onClick = if (cloudSyncing) null else onSyncCloudNow
                )
                RowDivider()
                SettingsRow(
                    title = "仅从云端拉取并合并",
                    subtitle = "从坚果云 / WebDAV / S3 下载归档并去重合并到本地（不覆盖云端）",
                    onClick = if (cloudSyncing) null else onPullCloudNow
                )
            }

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
                    title = "导出账单与手帐备份（ZIP）",
                    subtitle = "含账单、手帐及关联图片，ZIP 未加密，上限 32 MiB，请妥善保管",
                    onClick = onExportBackupZipClick
                )
                RowDivider()
                SettingsRow(
                    title = "从 ZIP 合并恢复",
                    subtitle = "合并账单、手帐及图片，不恢复设置或预算。旧包无法恢复票据与账单关联",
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

    if (showCloudDialog) {
        CloudSyncConfigDialog(
            initialConfig = cloudConfig,
            onDismiss = { showCloudDialog = false },
            onConfirm = { protocol, endpoint, username, secret, bucket, region, remotePath, autoSync ->
                showCloudDialog = false
                onSaveCloudConfig(protocol, endpoint, username, secret, bucket, region, remotePath, autoSync)
            }
        )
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
private fun CloudSyncConfigDialog(
    initialConfig: ProfileStore.CloudSyncConfig?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, String, String, Boolean) -> Unit
) {
    var protocol by remember {
        mutableStateOf(initialConfig?.protocol ?: ProfileStore.CLOUD_PROTOCOL_NUTSTORE)
    }
    var endpoint by remember {
        mutableStateOf(
            initialConfig?.endpoint?.ifEmpty { CloudSyncPolicy.NUTSTORE_DEFAULT_ENDPOINT }
                ?: CloudSyncPolicy.NUTSTORE_DEFAULT_ENDPOINT
        )
    }
    var username by remember { mutableStateOf(initialConfig?.username ?: "") }
    var secret by remember { mutableStateOf(initialConfig?.secret ?: "") }
    var bucket by remember { mutableStateOf(initialConfig?.bucket ?: "") }
    var region by remember { mutableStateOf(initialConfig?.region?.ifEmpty { "auto" } ?: "auto") }
    var remotePath by remember {
        mutableStateOf(
            initialConfig?.remotePath?.ifEmpty { CloudSyncPolicy.DEFAULT_REMOTE_PATH }
                ?: CloudSyncPolicy.DEFAULT_REMOTE_PATH
        )
    }
    val autoSync = initialConfig?.autoSyncEnabled ?: true

    val protocols = listOf(
        ProfileStore.CLOUD_PROTOCOL_NUTSTORE to "坚果云",
        ProfileStore.CLOUD_PROTOCOL_WEBDAV to "WebDAV",
        ProfileStore.CLOUD_PROTOCOL_S3 to "S3 存储"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                "云端同步连接配置",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    protocols.forEach { (key, label) ->
                        val selected = protocol == key
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    protocol = key
                                    if (key == ProfileStore.CLOUD_PROTOCOL_NUTSTORE &&
                                        (endpoint.isBlank() || !endpoint.contains("jianguoyun"))
                                    ) {
                                        endpoint = CloudSyncPolicy.NUTSTORE_DEFAULT_ENDPOINT
                                    }
                                }
                        ) {
                            Text(
                                label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                val isS3 = protocol == ProfileStore.CLOUD_PROTOCOL_S3
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            if (isS3) "S3 Endpoint 地址"
                            else "WebDAV 服务器地址"
                        )
                    },
                    placeholder = {
                        Text(
                            if (isS3) "https://s3.us-east-1.amazonaws.com"
                            else "https://dav.jianguoyun.com/dav/"
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            when (protocol) {
                                ProfileStore.CLOUD_PROTOCOL_NUTSTORE -> "坚果云注册邮箱账号"
                                ProfileStore.CLOUD_PROTOCOL_S3 -> "AccessKey ID"
                                else -> "WebDAV 用户名"
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )

                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            when (protocol) {
                                ProfileStore.CLOUD_PROTOCOL_NUTSTORE -> "坚果云第三方应用密码"
                                ProfileStore.CLOUD_PROTOCOL_S3 -> "SecretAccessKey"
                                else -> "WebDAV 密码"
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = PasswordVisualTransformation()
                )

                if (isS3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = bucket,
                            onValueChange = { bucket = it },
                            modifier = Modifier.weight(1.2f),
                            label = { Text("Bucket 名称") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = region,
                            onValueChange = { region = it },
                            modifier = Modifier.weight(0.8f),
                            label = { Text("Region") },
                            placeholder = { Text("auto") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = remotePath,
                    onValueChange = { remotePath = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("远端同步文件路径") },
                    placeholder = { Text(CloudSyncPolicy.DEFAULT_REMOTE_PATH) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(protocol, endpoint, username, secret, bucket, region, remotePath, autoSync)
            }) {
                Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
            }
        }
    )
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
