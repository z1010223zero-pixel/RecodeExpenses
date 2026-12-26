package com.example.recordexpenses.ui.mine

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.recordexpenses.AssetBooks
import com.example.recordexpenses.database.DatabaseProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.concurrent.Callable

private fun yuan(value: Long) = "¥" + BigDecimal.valueOf(value, 2).toPlainString()

@Composable
internal fun AssetCards() {
    val context = LocalContext.current.applicationContext
    var cards by remember { mutableStateOf<List<String>>(emptyList()) }
    val job = rememberCoroutineScope()
    androidx.lifecycle.compose.LifecycleResumeEffect(context) {

        val task = job.launch {
            cards = withContext(Dispatchers.IO) {
                try {
                    val db = DatabaseProvider.getDatabase(context)
                    db.runInTransaction(Callable {
                        val books = AssetBooks.load(db, context.noBackupFilesDir)
                        if (books.isEmpty()) return@Callable emptyList<String>()
                        val ids = db.ledgerDao().allLedgers.associate { it.name to it.id }
                        val expenseDao = db.expenseDao()
                        books.map { (name, book) ->
                            val id = ids.getValue(name)
                            val summaries = expenseDao.getAccountBalanceSummaries(id)
                            val incoming = expenseDao.getIncomingTransferCents(id)
                            val accounts = book.balancesFromSummaries(summaries, incoming)
                            val total = accounts.values.fold(0L) { a, b -> Math.addExact(a, b) }
                            val count = summaries.sumOf { it.recordCount }
                            buildString {
                                appendLine(name)
                                appendLine("净资产   " + yuan(total))
                                accounts.forEach { (account, cents) -> appendLine(account + "   " + yuan(cents)) }
                                append("$count 笔 · 人民币")
                            }
                        }
                    })
                } catch (error: Exception) {
                    listOf("资产读取失败，请保留原数据并检查备份")
                }
            }
        }
        onPauseOrDispose { task.cancel() }
    }
    cards.forEach { label ->
        Card(Modifier.fillMaxWidth()) {
            Text(label, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
}
