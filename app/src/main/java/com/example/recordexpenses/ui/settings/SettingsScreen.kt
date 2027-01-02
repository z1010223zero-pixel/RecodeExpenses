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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.recordexpenses.sync.DailyBackup
import com.example.recordexpenses.sync.DriveSnapshots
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
    hasPassword: Boolean,
    onSavePassword: (String) -> Boolean,
    cloudConfig: ProfileStore.CloudSyncConfig? = null,
    cloudSyncing: Boolean = false,
    currentVersionName: String = "",
    checkingUpdate: Boolean = false,
    onCheckUpdateClick: () -> Unit = {},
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
    onIntegrityClick: () -> Unit = {},
    onRestoreBackupZipClick: () -> Unit = {},
    onRecycleBinClick: () -> Unit,
    onCycleRemindersClick: () -> Unit,
    onPaymentNoticeClick: () -> Unit,
    onCategoryManageClick: () -> Unit,
    onLedgerManageClick: () -> Unit,
) {
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showSetPinDialog by rememberSaveable { mutableStateOf(false) }
    var showDisablePinDialog by rememberSaveable { mutableStateOf(false) }
    var showAiDialog by rememberSaveable { mutableStateOf(false) }
    var showCloudDialog by rememberSaveable { mutableStateOf(false) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var configuredPassword by remember(hasPassword) { mutableStateOf(hasPassword) }
    if (showPassword) {
        var first by remember { mutableStateOf("") }
        var repeat by remember { mutableStateOf("") }
        val mask = PasswordVisualTransformation()
        AlertDialog(
            onDismissRequest = { showPassword = false },
            title = { Text("备份与同步口令") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("至少 12 位，所有设备使用同一口令。口令仅保存在本机，丢失无法找回。修改不会重加密旧备份；更换云端口令需另选新路径。")
                    OutlinedTextField(first, { first = it }, label = { Text("口令") },
                        singleLine = true, visualTransformation = mask)
                    OutlinedTextField(repeat, { repeat = it }, label = { Text("再次输入") },
                        singleLine = true, visualTransformation = mask)
                    if (repeat.isNotEmpty() && repeat != first) Text("两次输入不一致")
                }
            },
            confirmButton = {
                TextButton(enabled = first.trim().length >= 12 && first == repeat, onClick = {
                    if (onSavePassword(first.trim())) {
                        configuredPassword = true
                        showPassword = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showPassword = false }) { Text("取消") } }
        )
    }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    if (showPrivacy) {
        val context = androidx.compose.ui.platform.LocalContext.current
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("隐私与数据管理") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("本机存储", fontWeight = FontWeight.Bold)
                    Text("账单、手帐和所选图片保存在应用私有目录。PIN 限制访问，不等于数据库加密。CSV 与旧 ZIP 是明文，请妥善保管。")
                    Text("票据、语音和通知", fontWeight = FontWeight.Bold)
                    Text("Google ML Kit 在本机识别图片，不向 Google 发送图片或识别结果，可能发送使用和性能指标。语音交给系统识别服务，服务商可能联网处理。支付通知识别在本机进行，可从支付通知设置撤销授权。")
                    Text("AI 与同步", fontWeight = FontWeight.Bold)
                    Text("使用 AI 解析时，输入内容会发送至你配置的 AI 服务。同步会将加密账单、手帐及附件发送至你选择的存储服务。请查阅对应服务商的隐私说明。")
                    Text("删除数据", fontWeight = FontWeight.Bold)
                    Text("先关闭自动同步并核对备份。进入系统应用信息 → 存储 → 清除数据，可清除本机账本、附件和口令。外部导出、云端文件和历史版本需另行删除。重新同步可能恢复云端记录。")
                }
            },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("关闭") } },
            dismissButton = {
                TextButton(onClick = {
                    try {
                        context.startActivity(android.content.Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null)
                        ))
                    } catch (_: android.content.ActivityNotFoundException) {
                        onShowMessage("请在系统设置的应用管理中打开本应用")
                    }
                }) { Text("打开系统应用信息") }
            }
        )
    }
    var showExportScopeDialog by rememberSaveable { mutableStateOf(false) }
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
            SectionCard(title = "应用版本与更新") {
                SettingsRow(
                    title = "检查更新",
                    subtitle = when {
                        checkingUpdate -> "正在检查 GitHub 最新版本..."
                        currentVersionName.isNotBlank() -> "当前版本 V$currentVersionName · 点击检查新版本"
                        else -> "从 GitHub Releases 检查并覆盖升级"
                    },
                    onClick = if (checkingUpdate) null else onCheckUpdateClick
                )
            }
            DriveBackupCard(configuredPassword)
            // 多设备云端同步卡片（坚果云 / 自定义 WebDAV / S3）
            SectionCard(title = "多设备云端同步（坚果云 / WebDAV / S3）") {
                SettingsRow(
                    title = "备份与同步口令",
                    subtitle = if (configuredPassword) "本机已设置，点击更换" else "导出或同步前请先设置，换机须使用原口令",
                    onClick = { showPassword = true }
                )
                Text(
                    "多端加密同步账单、手帐与图片（含修改与删除）；首次同步建议由主设备先上传。",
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
                    else -> "同步前建议先导出本地加密备份。并发冲突需手动选择"
                }
                SettingsRow(
                    title = if (cloudSyncing) "正在同步…" else "立即双向合并同步",
                    subtitle = lastSyncSubtitle,
                    onClick = if (cloudSyncing) null else onSyncCloudNow
                )
                RowDivider()
                SettingsRow(
                    title = "仅从云端拉取并合并",
                    subtitle = "应用云端修改和删除，不上传本地更改",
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
                    title = "数据完整性检查",
                    subtitle = "检查账单与手帐附件、恢复缺图、确认同步基线",
                    onClick = onIntegrityClick
                )
                RowDivider()
                SettingsRow(
                    title = "导出加密备份（REBK）",
                    subtitle = "本地加密备份全部账单、手帐与图片（支持大附件）",
                    onClick = { if (configuredPassword) onExportBackupZipClick() else showPassword = true }
                )
                RowDivider()
                SettingsRow(
                    title = "合并恢复（REBK 或旧 ZIP）",
                    subtitle = "合并恢复账单、手帐与图片，保留当前应用设置",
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
                    title = "隐私与数据管理",
                    subtitle = "数据存放、联网说明与清除方式",
                    onClick = { showPrivacy = true }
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
        var initHour by remember(reminderTime) {
            mutableIntStateOf(initial.getOrNull(0)?.toIntOrNull() ?: 20)
        }
        var initMinute by remember(reminderTime) {
            mutableIntStateOf(initial.getOrNull(1)?.toIntOrNull() ?: 0)
        }
        var useDial by remember { mutableStateOf(false) }
        var syncKey by remember { mutableIntStateOf(0) }
        val timePickerState = androidx.compose.runtime.key(syncKey, useDial) {
            rememberTimePickerState(
                initialHour = initHour,
                initialMinute = initMinute,
                is24Hour = true
            )
        }
        ModalBottomSheet(
            onDismissRequest = { showTimePicker = false },
            containerColor = MaterialTheme.colorScheme.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.reminder_time),
                        modifier = Modifier.weight(1f),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    TextButton(onClick = {
                        initHour = timePickerState.hour
                        initMinute = timePickerState.minute
                        useDial = !useDial
                    }) {
                        Text(if (useDial) "数字输入" else "表盘选择")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20 to 0, 21 to 0, 22 to 0).forEach { (h, m) ->
                        val label = String.format("%02d:%02d", h, m)
                        FilterChip(
                            selected = timePickerState.hour == h && timePickerState.minute == m,
                            onClick = {
                                initHour = h
                                initMinute = m
                                syncKey++
                            },
                            label = { Text(label) }
                        )
                    }
                }
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (useDial) {
                        TimePicker(state = timePickerState)
                    } else {
                        TimeInput(state = timePickerState)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                ) {
                    TextButton(onClick = { showTimePicker = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(onClick = {
                        showTimePicker = false
                        onReminderTimeChange(
                            String.format("%02d:%02d", timePickerState.hour, timePickerState.minute)
                        )
                    }) {
                        Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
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
    val context = androidx.compose.ui.platform.LocalContext.current
    var protocol by rememberSaveable {
        mutableStateOf(initialConfig?.protocol ?: ProfileStore.CLOUD_PROTOCOL_NUTSTORE)
    }
    var endpoint by rememberSaveable {
        mutableStateOf(
            initialConfig?.endpoint?.ifEmpty { CloudSyncPolicy.NUTSTORE_DEFAULT_ENDPOINT }
                ?: CloudSyncPolicy.NUTSTORE_DEFAULT_ENDPOINT
        )
    }
    var username by rememberSaveable { mutableStateOf(initialConfig?.username ?: "") }
    var secret by remember(protocol, endpoint, username) {
        mutableStateOf(initialConfig?.takeIf {
            it.protocol == protocol && it.endpoint == endpoint && it.username == username
        }?.secret.orEmpty())
    }
    var bucket by rememberSaveable { mutableStateOf(initialConfig?.bucket ?: "") }
    var region by rememberSaveable { mutableStateOf(initialConfig?.region?.ifEmpty { "auto" } ?: "auto") }
    var remotePath by rememberSaveable {
        mutableStateOf(
            initialConfig?.remotePath?.ifEmpty { CloudSyncPolicy.DEFAULT_REMOTE_PATH }
                ?: CloudSyncPolicy.DEFAULT_REMOTE_PATH
        )
    }
    var useVirtualHostedStyle by rememberSaveable {
        mutableStateOf(initialConfig?.useVirtualHostedStyle ?: false)
    }
    val autoSync = initialConfig?.autoSyncEnabled ?: false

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
                                    if (protocol != key) {
                                        secret = ""
                                        endpoint = ""
                                    }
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
                    onValueChange = { if (it != endpoint) secret = ""; endpoint = it },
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "使用 Virtual-Hosted-Style 域名",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "阿里云 OSS / 腾讯云 COS 请开启（<bucket>.<host>）；MinIO / R2 默认关闭（Path-Style）",
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = useVirtualHostedStyle,
                            onCheckedChange = { useVirtualHostedStyle = it }
                        )
                    }
                }

                OutlinedTextField(
                    value = remotePath,
                    onValueChange = { remotePath = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("远端路径（自动追加 .sync-v1）") },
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
                if (protocol == ProfileStore.CLOUD_PROTOCOL_S3 &&
                    (endpoint.isBlank() || endpoint.trim().startsWith("https://", ignoreCase = true))
                ) {
                    runCatching { ProfileStore(context).setS3VirtualHostedStyle(useVirtualHostedStyle) }
                }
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
    var timeScope by rememberSaveable { mutableIntStateOf(DataTransferManager.SCOPE_ALL_TIME) }
    var currentLedgerOnly by rememberSaveable { mutableStateOf(false) }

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
    var endpoint by rememberSaveable { mutableStateOf(initialEndpoint) }
    var model by rememberSaveable { mutableStateOf(initialModel) }
    var key by remember(endpoint) { mutableStateOf(if (endpoint == initialEndpoint) initialApiKey else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.ai_config), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { if (it != endpoint) key = ""; endpoint = it },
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

@Composable
private fun DriveBackupCard(hasPassword: Boolean) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { DailyBackup.prefs(ctx) }
    var revision by remember { mutableStateOf(0) }
    var effectiveState by remember { mutableStateOf(DailyBackup.effectiveState(ctx)) }
    androidx.compose.runtime.DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        val stateListener: (com.example.recordexpenses.sync.DailyBackupEffectiveState) -> Unit = { next ->
            androidx.core.content.ContextCompat.getMainExecutor(ctx).execute {
                effectiveState = next
                revision++
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        DailyBackup.coordinator.addStateListener(stateListener)
        effectiveState = DailyBackup.effectiveState(ctx)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            DailyBackup.coordinator.removeStateListener(stateListener)
        }
    }
    val enabled = effectiveState.confirmedEnabled
    var transitionFeedback by remember { mutableStateOf<String?>(null) }
    val client = remember { com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(ctx) }
    fun activate() {
        transitionFeedback = "正在保存开启状态..."
        DailyBackup.enableAsync(ctx) { outcome ->
            when (outcome) {
                com.example.recordexpenses.sync.BackupTransitionOutcome.COMMITTED -> transitionFeedback = null
                com.example.recordexpenses.sync.BackupTransitionOutcome.FAILED ->
                    transitionFeedback = "开启状态保存失败，未启动自动备份，请点击重试"
                com.example.recordexpenses.sync.BackupTransitionOutcome.SUPERSEDED -> Unit
            }
        }
    }
    fun fail(e: Exception) {
        val code = (e as? com.google.android.gms.common.api.ApiException)?.statusCode
        prefs.edit().putString("status", "授权未完成 " + (code ?: "")).apply()
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        try {
            requireNotNull(client.getAuthorizationResultFromIntent(result.data).accessToken)
            activate()
        } catch (e: Exception) { fail(e) }
    }
    SectionCard(title = "Google Drive · 每日加密备份") {
        SettingsRow(
            title = if (enabled) "已开启 · 点击重新授权" else "授权并开启每日备份",
            subtitle = if (!hasPassword) "请先设置下方备份口令" else "每天新增独立文件，保留全部历史。断网后自动重试。",
            onClick = if (!hasPassword) null else ({
                client.authorize(DriveSnapshots.request()).addOnSuccessListener { auth ->
                    if (auth.hasResolution()) {
                        com.example.recordexpenses.RecordExpensesApp.suppressNextForegroundLock(ctx)
                        launcher.launch(androidx.activity.result.IntentSenderRequest.Builder(requireNotNull(auth.pendingIntent)).build())
                    } else if (auth.accessToken != null) activate()
                }.addOnFailureListener { fail(it) }
            })
        )
        val statusText = remember(revision, transitionFeedback, effectiveState) {
            transitionFeedback ?: when (effectiveState.phase) {
                com.example.recordexpenses.sync.BackupTransitionPhase.ENABLING -> "正在保存开启状态..."
                com.example.recordexpenses.sync.BackupTransitionPhase.DISABLING -> "正在保存暂停状态..."
                com.example.recordexpenses.sync.BackupTransitionPhase.ENABLE_FAILED -> "开启状态保存失败，未启动自动备份，请点击重试"
                com.example.recordexpenses.sync.BackupTransitionPhase.DISABLE_FAILED -> "暂停状态保存失败，已阻断上传，请点击重试"
                com.example.recordexpenses.sync.BackupTransitionPhase.IDLE -> prefs.getString("status", "未开启").orEmpty()
            }
        }
        Text(statusText, style = MaterialTheme.typography.bodySmall)
        if (enabled) {
            SettingsRow(
                title = "立即新增备份",
                subtitle = if (effectiveState.workerAllowed) "上次成功 " + prefs.getString("last", "暂无") else "状态未确认，暂不可触发",
                onClick = if (effectiveState.workerAllowed) ({ DailyBackup.manual(ctx) }) else null
            )
            SettingsRow(title = "暂停自动备份", subtitle = "云端历史不会删除", onClick = {
                transitionFeedback = "正在保存暂停状态..."
                DailyBackup.disableAsync(ctx) { outcome ->
                    when (outcome) {
                        com.example.recordexpenses.sync.BackupTransitionOutcome.COMMITTED -> transitionFeedback = null
                        com.example.recordexpenses.sync.BackupTransitionOutcome.FAILED ->
                            transitionFeedback = "暂停状态保存失败，已阻断上传，请点击重试"
                        com.example.recordexpenses.sync.BackupTransitionOutcome.SUPERSEDED -> Unit
                    }
                }
            })
        }
    }
}
