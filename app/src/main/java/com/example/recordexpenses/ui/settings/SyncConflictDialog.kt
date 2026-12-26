package com.example.recordexpenses.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.recordexpenses.sync.SyncConflict
import com.example.recordexpenses.sync.VersionChoice

@Composable
internal fun SyncConflictDialog(
    conflict: SyncConflict,
    choices: MutableMap<String, VersionChoice>,
    cancel: () -> Unit,
    apply: () -> Unit
) {
    val total = conflict.items.size
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text("同步冲突 · 已选 ${choices.size}/$total") },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                item { Text("逐条选择要保留的版本。选择“已删除”会同步删除另一端记录。取消不会应用本次选择。") }
                itemsIndexed(conflict.items, key = { _, item -> item.key }) { index, item ->
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Text("第 ${index + 1} 条", style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.selectableGroup()) {
                        for (version in VersionChoice.entries) {
                            val selected = choices[item.key] == version
                            val local = version == VersionChoice.LOCAL
                            Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton,
                                onClick = { choices[item.key] = version }).padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected, onClick = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (local) "本机：${item.local}" else "云端：${item.remote}")
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = cancel) { Text("取消") } },
        confirmButton = {
            Button(enabled = total > 0 && choices.size == total, onClick = apply) {
                Text("应用选择并同步")
            }
        }
    )
}
