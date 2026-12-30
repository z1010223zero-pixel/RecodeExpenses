package com.example.recordexpenses.ui.mine

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.AssetOverview
import com.example.recordexpenses.AssetOverviewStore
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.ui.common.AccountBadge
import com.example.recordexpenses.ui.theme.AmountFontFamily
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
internal fun WalletArt(modifier: Modifier) {
    Canvas(modifier) {
        val u = size.width / 100
        fun block(x: Int, y: Int, w: Int, h: Int, r: Int, color: Long) {
            drawRoundRect(Color(color), Offset(x*u, y*u), Size(w*u, h*u), CornerRadius(r*u))
        }
        rotate(-12f) {
            block(10, 40, 76, 51, 10, 0x18000000)
            block(10, 30, 76, 52, 10, 0xFF9B5819)
            rotate(-13f) {
                block(24, 18, 59, 40, 6, 0xFF254952)
                block(30, 25, 10, 7, 2, 0xFFFFDC80)
            }
            rotate(6f) {
                block(21, 28, 61, 36, 6, 0xFFFFFAED)
                block(28, 34, 22, 3, 1, 0xFFE2C691)
            }
            block(10, 41, 78, 45, 9, 0xFFF19527)
            block(12, 43, 74, 38, 8, 0xFFFFB443)
            block(63, 54, 29, 16, 8, 0xFF995118)
            drawCircle(Color(0xFFFFEDAA), 4*u, Offset(72*u, 62*u))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountHistory(book: AssetOverview, account: String, store: AssetOverviewStore, dismiss: () -> Unit) {
    var rows by remember { mutableStateOf<List<Expense>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val date = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.CHINA) }
    LaunchedEffect(book, account, retry) {
        failed = false
        rows = null
        try {
            rows = withContext(Dispatchers.IO) { store.recent(book, account) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
    }
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountBadge(account)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(account, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(book.name, fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                    TextButton(onClick = dismiss) { Text("关闭") }
                }
                Text(if (book.opening == null) "累计净变化" else "账户余额",
                    Modifier.padding(top = 18.dp), color = colors.onSurfaceVariant)
                Text(yuan(book.accounts[account] ?: 0L), fontSize = 28.sp, fontFamily = AmountFontFamily,
                    fontWeight = FontWeight.Bold)
                Text("期初 ${book.opening?.cents?.get(account)?.let(::yuan) ?: "未设"}    变化 ${yuan(book.movement[account] ?: 0L)}",
                    fontSize = 13.sp, color = colors.onSurfaceVariant)
                HorizontalDivider(Modifier.padding(vertical = 16.dp))
                when {
                    failed -> TextButton(onClick = { retry++ }) { Text("加载失败，点击重试") }
                    rows == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    rows.isNullOrEmpty() -> Text("这个账户暂无流水")
                    else -> Text(if (rows!!.size == 100) "最近 100 笔流水" else "账户流水 · ${rows!!.size} 笔",
                        fontWeight = FontWeight.Bold)
                }
            }
            items(rows.orEmpty(), key = { it.id }) { row ->
                val incoming = row.type == 2 && row.toLedgerId == book.id
                val label = when { incoming -> "转入"; row.type == 2 -> "转出"; else -> row.category.orEmpty() }
                val delta = book.changeFor(row, account)
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(listOfNotNull(label, row.note?.takeIf { it.isNotBlank() }).joinToString(" · "),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(row.date?.let { date.format(it) }.orEmpty(), fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                    Text((if (delta > 0) "+" else "") + yuan(delta), fontFamily = AmountFontFamily,
                        color = if (delta < 0) colors.error else colors.onSurface)
                }
            }
        }
    }
}
