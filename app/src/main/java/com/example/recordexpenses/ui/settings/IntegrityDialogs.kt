package com.example.recordexpenses.ui.settings

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.recordexpenses.RecordExpensesApp
import com.example.recordexpenses.ui.SettingsViewModel
import com.example.recordexpenses.ui.common.MessageAlertDialog
import com.example.recordexpenses.ui.common.MessageDialogState

@Composable
internal fun IntegrityDialogs(vm: SettingsViewModel, activity: Activity) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val item = vm.pendingImage
        vm.pendingImage = null
        if (item != null && uri != null) vm.inspect("图片已替换") { edit(item, uri) }
    }
    if (vm.checking) {
        AlertDialog(onDismissRequest = {}, title = { Text("正在检查或修复数据") },
            text = { LinearProgressIndicator() }, confirmButton = {})
        return
    }
    val report = vm.report
    if (report == null && vm.repairMessage.isEmpty()) return
    var confirmation by remember { mutableStateOf<MessageDialogState?>(null) }
    var oldKey by remember { mutableStateOf("") }
    fun close() {
        vm.report = null
        vm.repairMessage = ""
    }
    fun confirm(text: String, action: () -> Unit) {
        confirmation = MessageDialogState("确认操作", text, "确认", action, "取消")
    }
    AlertDialog(onDismissRequest = ::close, title = { Text("数据完整性检查") },
        confirmButton = { TextButton(onClick = ::close) { Text("关闭") } },
        dismissButton = { TextButton(onClick = { vm.inspect() }) { Text("重新检查") } },
        text = {
            LazyColumn(Modifier.heightIn(max = 450.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (vm.repairMessage.isNotEmpty()) item { Text(vm.repairMessage) }
                if (report != null) {
                    item {
                        Text("已检查 ${report.count} 个图片引用，失效 ${report.issues.size} 个")
                        Text(report.status)
                    }
                    items(report.issues) { image ->
                        HorizontalDivider()
                        Text(image.label)
                        Text(image.name ?: "外部或无效引用", color = MaterialTheme.colorScheme.error)
                        if (report.source != null && image.name != null) {
                            TextButton(onClick = {
                                vm.inspect("已从云端恢复图片") { recover(report.target, image) }
                            }) { Text("从云端恢复") }
                        }
                        Row {
                            TextButton(onClick = {
                                vm.pendingImage = image
                                RecordExpensesApp.suppressNextForegroundLock(activity)
                                picker.launch("image/*")
                            }) { Text("重新选图") }
                            TextButton(onClick = {
                                confirm("移除 ${image.label} 的这一个失效引用？不会删除记录或原文件。下次同步会传播此更改。") {
                                    vm.inspect("已清理失效引用") { edit(image, null) }
                                }
                            }) { Text("移除引用") }
                        }
                    }
                    item {
                        HorizontalDivider()
                        if (report.source != null) {
                            Text("迁移云文件时，先记住此基线，再在本页关闭后切换配置并重新检查。仅本次设置会话有效。")
                            TextButton(onClick = {
                                vm.rememberedSource = report.source
                                vm.repairMessage = "已记住当前基线"
                            }) { Text("记住当前基线") }
                        } else if (report.target != null) {
                            val source = vm.rememberedSource
                            if (report.s3) {
                                OutlinedTextField(oldKey, { oldKey = it }, singleLine = true,
                                    label = { Text("升级前已换密钥？填旧 Access Key ID") })
                                Text("仅填写旧 ID，不要填写 Secret。")
                            }
                            if (source != null || oldKey.isNotBlank()) {
                                val origin = if (oldKey.isBlank()) "记住的配置" else "旧密钥配置"
                                TextButton(onClick = {
                                    confirm("从$origin 继承基线？将下载并核对当前云端记录，不上传或删除原配置。") {
                                        vm.inspect("已关联，请重新同步") { bind(report.target, source, oldKey) }
                                    }
                                }) { Text("核对并继承基线") }
                            }
                            Text("若曾同步过这份数据，请先切回原配置记住基线，避免重复入账。")
                            TextButton(onClick = {
                                confirm("仅适用于两份完全独立的账本。后续同步将同时保留两边数据，已有相同账单会重复入账。确认按独立数据合并？") {
                                    vm.inspect("已确认独立数据，请重新同步") { bind(report.target, null, "") }
                                }
                            }) { Text("按独立数据关联") }
                        }
                    }
                }
            }
        })
    confirmation?.let { MessageAlertDialog(it) { confirmation = null } }
}
