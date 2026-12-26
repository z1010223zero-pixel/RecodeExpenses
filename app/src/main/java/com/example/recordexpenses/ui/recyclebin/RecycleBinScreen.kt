package com.example.recordexpenses.ui.recyclebin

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R
import com.example.recordexpenses.model.DeletedTransaction
import com.example.recordexpenses.ui.theme.AmountFontFamily
import com.example.recordexpenses.ui.RecycleBinViewModel
import kotlinx.coroutines.launch
import org.json.JSONObject

private data class RecycleBinRow(
    val id: Long,
    val category: String,
    val note: String,
    val amountText: String,
    val type: Int,
    val deletedAt: String,
    val expireAt: String
)

private fun DeletedTransaction.toRow(): RecycleBinRow {
    var category = "账单"
    var note = ""
    var amount = java.math.BigDecimal.ZERO
    var type = 0
    try {
        val json = JSONObject(snapshotJson ?: "")
        category = json.optString("category", "账单").ifEmpty { "账单" }
        note = json.optString("note", "")
        amount = java.math.BigDecimal.valueOf(com.example.recordexpenses.ExpenseSnapshot.cents(json), 2)
        type = json.optInt("type", 0)
    } catch (_: Exception) {
        // 快照解析失败时退化为通用文案，不影响列表展示
    }
    return RecycleBinRow(
        id = id,
        category = category,
        note = note,
        amountText = String.format("%,.2f", amount),
        type = type,
        deletedAt = deletedAt ?: "",
        expireAt = expireAt ?: ""
    )
}

/** 回收站页（Compose + M3 迁移试点）：列表、空态、恢复/彻底删除流程。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinScreen(viewModel: RecycleBinViewModel, onBack: () -> Unit) {
    val rows = remember { mutableStateOf<List<RecycleBinRow>>(emptyList()) }
    val loading = remember { mutableStateOf(true) }
    val refreshKey = remember { mutableIntStateOf(0) }
    val actionTarget = remember { mutableStateOf<RecycleBinRow?>(null) }
    val purgeTarget = remember { mutableStateOf<RecycleBinRow?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(refreshKey.value) {
        loading.value = true
        viewModel.loadRecords(
            { loaded ->
                rows.value = loaded.map { it.toRow() }
                loading.value = false
            },
            {
                loading.value = false
                notify("回收站加载失败，请重试")
            }
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.recycle_bin)) },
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
        if (loading.value) {
            // 首次加载期间显示 loading，而不是先闪一下「回收站为空」空态
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (rows.value.isEmpty()) {
            RecycleBinEmptyState(Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 16.dp, vertical = 8.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(rows.value, key = { it.id }) { row ->
                    RecycleBinCard(row) { actionTarget.value = row }
                }
            }
        }
    }

    actionTarget.value?.let { target ->
        AlertDialog(
            onDismissRequest = { actionTarget.value = null },
            title = { Text(stringResource(R.string.recycle_bin_record_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.recycle_bin_record_message,
                        target.expireAt.ifEmpty { "-" }
                    )
                )
            },
            dismissButton = {
                TextButton(onClick = {
                    actionTarget.value = null
                    purgeTarget.value = target
                }) { Text(stringResource(R.string.recycle_bin_purge)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    actionTarget.value = null
                    viewModel.restore(target.id, {
                        notify(context.getString(R.string.recycle_bin_restored))
                        refreshKey.value++
                    }, { error ->
                        notify(
                            context.getString(R.string.recycle_bin_restore_failed) +
                                    ": " + (error.message ?: "")
                        )
                    })
                }) { Text(stringResource(R.string.recycle_bin_restore)) }
            }
        )
    }

    purgeTarget.value?.let { target ->
        AlertDialog(
            onDismissRequest = { purgeTarget.value = null },
            title = { Text(stringResource(R.string.recycle_bin_purge)) },
            text = { Text(stringResource(R.string.recycle_bin_purge_confirm)) },
            dismissButton = {
                TextButton(onClick = { purgeTarget.value = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    purgeTarget.value = null
                    viewModel.purge(target.id, {
                        notify(context.getString(R.string.recycle_bin_purged))
                        refreshKey.value++
                    }, { notify("删除失败，请重试") })
                }) { Text(stringResource(R.string.delete)) }
            }
        )
    }
}

@Composable
private fun RecycleBinEmptyState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.recycle_bin_empty),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.recycle_bin_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecycleBinCard(row: RecycleBinRow, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.DeleteForever,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (row.note.isEmpty()) row.category else "${row.category} · ${row.note}",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp
                )
                Text(
                    "删除于 ${row.deletedAt}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val prefix = when (row.type) {
                2 -> "⇄"
                1 -> "+"
                else -> "-"
            }
            val amountColor = when (row.type) {
                2 -> MaterialTheme.colorScheme.onSurfaceVariant
                1 -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.error
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    prefix + row.amountText,
                    fontFamily = AmountFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = amountColor
                )
                Text(
                    if (row.expireAt.isEmpty()) "-" else "保留至 ${row.expireAt}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
