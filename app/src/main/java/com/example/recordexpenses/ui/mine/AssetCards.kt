package com.example.recordexpenses.ui.mine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.foundation.background
import com.example.recordexpenses.ui.common.AccountBadge
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.AssetOverview
import com.example.recordexpenses.AssetOverviewStore
import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.RecordActivity
import com.example.recordexpenses.database.DatabaseProvider
import com.example.recordexpenses.ui.theme.AmountFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.Locale

internal fun yuan(value: Long) = (if (value < 0) "-¥" else "¥") +
    String.format(Locale.CHINA, "%,.2f", BigDecimal.valueOf(value, 2).abs())

@Composable
internal fun AssetCards(hidden: Boolean) {
    val context = LocalContext.current.applicationContext
    val store = remember { AssetOverviewStore(DatabaseProvider.getDatabase(context), context.noBackupFilesDir) }
    var books by remember { mutableStateOf<List<AssetOverview>>(emptyList()) }
    var selected by remember { mutableLongStateOf(ProfileStore(context).getActiveLedgerId()) }
    var expanded by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pair<AssetOverview, String>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var generation by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    androidx.lifecycle.compose.LifecycleResumeEffect(reload) {
        val request = ++generation
        val task = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { store.load() }
                if (request != generation) return@launch
                books = result
                failure = null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (request == generation) failure = "资产读取失败"
            }
        }
        onPauseOrDispose { task.cancel() }
    }
    if (failure != null) {
        TextButton(onClick = { reload++ }) { Text("$failure · 点击重新读取") }
        return
    }
    val book = books.firstOrNull { it.id == selected } ?: books.firstOrNull() ?: return
    val colors = MaterialTheme.colorScheme
    val ink = colors.onPrimaryContainer
    val hasOpening = book.opening != null
    val mask = "****"
    var history by remember(book.id, hidden) { mutableStateOf<String?>(null) }
    Surface(shape = RoundedCornerShape(22.dp), color = colors.surface) {
        Column {
            Box(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(colors.primaryContainer, androidx.compose.ui.graphics.lerp(colors.primaryContainer, ink, .09f))))) {
                WalletArt(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 8.dp).size(78.dp))
                Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Row(Modifier.clickable(enabled = books.size > 1) { menu = true },
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.AccountBalanceWallet, null, Modifier.size(18.dp), tint = ink)
                                Text(book.name, Modifier.weight(1f, fill = false).padding(start = 6.dp), color = ink,
                                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (books.size > 1) Icon(Icons.Outlined.ArrowDropDown, "切换账本", tint = ink)
                            }
                        }
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "收起账户" else "账户明细", color = ink)
                            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                null, Modifier.size(18.dp), tint = ink)
                        }
                    }
                    Text(if (hasOpening) "净资产 · 按已设期初计算" else "累计净变化 · 未设期初",
                        fontSize = 12.sp, color = ink.copy(alpha = .78f))
                    Text(if (hidden) mask else yuan(book.total),
                        Modifier.padding(end = 84.dp, bottom = 8.dp).horizontalScroll(rememberScrollState()),
                        color = ink, fontFamily = AmountFontFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                }
            }
            androidx.compose.animation.AnimatedVisibility(expanded) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    val accounts = RecordActivity.ACCOUNT_OPTIONS.toSet() + book.accounts.keys.sorted() + book.fallback
                    Text(if (hidden) "请先在首页显示金额" else "点账户查看流水 · 点铅笔校准余额/期初",
                        Modifier.padding(vertical = 6.dp), color = colors.onSurfaceVariant, fontSize = 12.sp)
                    accounts.forEach { name ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = !hidden && !saving) { history = name }
                            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            AccountBadge(name)
                            Column(Modifier.weight(1f).padding(start = 8.dp, end = 6.dp)) {
                                Text(name, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                if (!hidden) Text(book.opening?.cents?.get(name)?.let { "期初 ${yuan(it)}" } ?: "未设期初",
                                    color = colors.onSurfaceVariant, fontSize = 11.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            val value = book.accounts[name] ?: 0L
                            Text(if (hidden) mask else yuan(value), fontFamily = AmountFontFamily, fontSize = 15.sp,
                                fontWeight = FontWeight.Bold, color = if (value < 0 && !hidden) colors.error else colors.onSurface)
                            if (!hidden) IconButton(onClick = { editing = book to name }, enabled = !saving,
                                modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.Edit, "校准${name}余额", Modifier.size(17.dp), tint = colors.onSurfaceVariant)
                            }
                        }
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Text(if (hasOpening) "未设期初按零计算 · 转入计入「${book.fallback}」" else "仅统计流水与转账，不代表实际余额",
                        Modifier.padding(vertical = 8.dp), fontSize = 12.sp, color = colors.onSurfaceVariant)
                }
            }
        }
    }
    history?.takeUnless { hidden }?.let { account ->
        AccountHistory(book, account, store, dismiss = { history = null })
    }
    if (menu && books.size > 1) {
        AssetLedgerPickerSheet(
            books = books,
            selectedId = book.id,
            hidden = hidden,
            onDismiss = { menu = false },
            onSelect = { id ->
                selected = id
                menu = false
            }
        )
    }
    editing?.takeUnless { hidden }?.let { (original, account) ->
        OpeningEditor(original, account, saving, dismiss = { editing = null }) { cents ->
            if (saving) return@OpeningEditor
            generation++
            saving = true
            scope.launch {
                try {
                    books = withContext(Dispatchers.IO) { store.save(original, account, cents) }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failure = "未能保存，请核对最新账本"
                } finally {
                    editing = null
                    saving = false
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssetLedgerPickerSheet(
    books: List<AssetOverview>,
    selectedId: Long,
    hidden: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit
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
                "切换资产账本",
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.onSurface,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            books.forEach { option ->
                val active = option.id == selectedId
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (active) colors.primaryContainer
                    else colors.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(option.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.AccountBalanceWallet,
                            null,
                            modifier = Modifier.size(18.dp),
                            tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant
                        )
                        Text(
                            option.name,
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                            fontSize = 15.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (hidden) "****" else yuan(option.total),
                            fontFamily = AmountFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariant
                        )
                        if (active) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Outlined.Check,
                                "当前账本",
                                modifier = Modifier.size(18.dp),
                                tint = colors.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpeningEditor(book: AssetOverview, account: String, saving: Boolean, dismiss: () -> Unit,
                          save: (Long) -> Unit) {
    val movementCents = book.movement[account] ?: 0L
    val currentBalance = book.accounts[account] ?: 0L
    val initial = book.opening?.cents?.get(account)
    var calibrate by remember { mutableStateOf(true) }
    var negative by remember { mutableStateOf(book.opening != null && currentBalance < 0L) }
    var input by remember {
        mutableStateOf(
            if (book.opening != null) BigDecimal.valueOf(currentBalance, 2).abs().toPlainString()
            else ""
        )
    }
    val enteredCents = if (input.startsWith("-")) null else AssetOverview.parseCents(if (negative) "-$input" else input)
    val derivedInitial = enteredCents?.let {
        try {
            if (calibrate) book.requiredOpeningForTarget(account, it) else it
        } catch (_: ArithmeticException) {
            null
        }
    }
    val preview = derivedInitial?.let {
        try { book.withInitial(account, it) } catch (_: ArithmeticException) { null }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) dismiss() },
        title = { Text(if (calibrate) "$account · 校准余额" else "$account · 期初余额") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = calibrate,
                        onClick = {
                            if (!calibrate) {
                                calibrate = true
                                if (book.opening != null) {
                                    negative = currentBalance < 0L
                                    input = BigDecimal.valueOf(currentBalance, 2).abs().toPlainString()
                                } else {
                                    negative = false
                                    input = ""
                                }
                            }
                        },
                        label = { Text("按当前余额校准") },
                        enabled = !saving
                    )
                    FilterChip(
                        selected = !calibrate,
                        onClick = {
                            if (calibrate) {
                                calibrate = false
                                negative = (initial ?: 0L) < 0L
                                input = initial?.let { BigDecimal.valueOf(it, 2).abs().toPlainString() }.orEmpty()
                            }
                        },
                        label = { Text("按期初余额设置") },
                        enabled = !saving
                    )
                }
                Text(
                    if (calibrate) "输入「${book.name}」此刻的实际余额，系统自动按历史流水反推期初余额，不会新增收支记录。"
                    else "填写「${book.name}」第一笔流水之前的余额，不是今天的余额。不会新增收支。"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!negative, { negative = false }, { Text("正余额") }, enabled = !saving)
                    FilterChip(negative, { negative = true }, { Text("负余额") }, enabled = !saving)
                }
                OutlinedTextField(input, { input = it.trim() }, singleLine = true, enabled = !saving,
                    label = { Text(if (calibrate) "当前实际余额（元）" else "期初金额（元）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = input.isNotEmpty() && preview == null)
                if (preview != null) {
                    if (calibrate) {
                        Text("累计流水变化  ${yuan(movementCents)}", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("反推期初余额  ${yuan(derivedInitial)}", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("校准后余额  ${yuan(preview.accounts.getValue(account))}", fontWeight = FontWeight.Bold)
                    } else {
                        Text("账户余额  ${yuan(preview.accounts.getValue(account))}", fontWeight = FontWeight.Bold)
                    }
                    Text("账本净资产  ${yuan(preview.total)}")
                } else if (input.isNotEmpty()) {
                    Text("请输入有效金额，最多两位小数", color = MaterialTheme.colorScheme.error)
                }
                if (book.opening == null) {
                    Text("首次设置后，该账本暂不能删除或合并。其余账户期初按零计算。",
                        color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && preview != null && derivedInitial != initial,
                onClick = { derivedInitial?.let(save) }) {
                Text(if (saving) "保存中" else if (calibrate) "确认校准" else "确认设置")
            }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !saving) { Text("取消") } }
    )
}
