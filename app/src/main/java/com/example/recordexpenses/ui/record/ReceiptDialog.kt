package com.example.recordexpenses.ui.record

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.recordexpenses.ReceiptRecognizer
import com.example.recordexpenses.domain.ReceiptOcrPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ReceiptDialog(uris: List<String>, dismiss: () -> Unit, confirm: (String) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var index by remember(uris) { mutableIntStateOf(0) }
    var text by remember(index) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember(index) { mutableStateOf("") }
    val draft = remember(text) { ReceiptOcrPolicy.parse(text, emptyList()) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("核对票据") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uris.size > 1) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        TextButton(enabled = !busy && index > 0, onClick = { index-- }) { Text("上一张") }
                        Text("第 ${index + 1} / ${uris.size} 张")
                        TextButton(enabled = !busy && index < uris.lastIndex, onClick = { index++ }) { Text("下一张") }
                    }
                    Text("全部图片会随账单保存，仅当前票据用于填充。切换图片会清空文本。", style = MaterialTheme.typography.bodySmall)
                }
                Text("中文识别在本机完成，不向 Google 发送图片或识别结果。ML Kit 可能发送使用及性能指标。", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !busy && index in uris.indices, onClick = {
                    if (busy) return@Button
                    busy = true
                    error = ""
                    scope.launch {
                        try {
                            val result = ReceiptRecognizer.read(context, Uri.parse(uris[index]))
                            if (result.isBlank()) error = "未识别到文字，请换图或手动输入"
                            else text = result.take(8192)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            error = "无法识别图片，可重试或粘贴文字"
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(if (busy) "正在本机识别…" else if (text.isEmpty()) "识别这张票据" else "重新识别并替换文字") }
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(8192) },
                    enabled = !busy, minLines = 3, maxLines = 6,
                    label = { Text("识别结果，可修改或粘贴") }, modifier = Modifier.fillMaxWidth()
                )
                if (text.isNotBlank()) {
                    val amount = draft.amount?.let { java.math.BigDecimal.valueOf(it).setScale(2).toPlainString() }
                    Text(if (amount == null) "金额不明确，保留原金额" else "待填金额：¥$amount")
                    if (draft.note.isNotBlank()) Text("备注：${draft.note}")
                    if (draft.accountName.isNotBlank()) Text("支付方式：${draft.accountName}")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && text.isNotBlank(), onClick = { confirm(text) }) { Text("填入草稿") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("仅附图片") } }
    )
}
