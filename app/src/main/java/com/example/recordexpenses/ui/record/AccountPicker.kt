package com.example.recordexpenses.ui.record

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.recordexpenses.R
import com.example.recordexpenses.domain.AccountChoices

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.recordexpenses.ui.common.AccountBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountPicker(options: List<String>, current: String, pick: (Int) -> Unit,
                           create: (String) -> Unit, dismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val name = query.trim()
    val matches = options.indices.filter { options[it].ifBlank { "未指定" }.contains(name, ignoreCase = true) }
    val valid = AccountChoices.validNewName(query)
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.record_account_picker_title), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = dismiss) { Icon(Icons.Outlined.Close, "关闭") }
            }
            OutlinedTextField(query, { query = it }, singleLine = true, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                placeholder = { Text("搜索或输入新账户") },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(Icons.Outlined.Clear, "清空")
                } })
            LazyColumn(Modifier.heightIn(max = 380.dp), contentPadding = PaddingValues(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (name.isNotEmpty() && name !in options) {
                    item {
                        if (valid) {
                            ListItem(headlineContent = { Text("使用「$name」") },
                                supportingContent = { Text("保存账单后可再次选择") },
                                leadingContent = { Icon(Icons.Outlined.Add, null) },
                                modifier = Modifier.clickable { create(name) })
                        } else if (matches.isEmpty()) Text("请输入 1 至 30 个字符，不能使用保留名「未指定」。")
                    }
                }
                items(matches, key = { it }) { index ->
                    val chosen = current == options[index]
                    Surface(onClick = { pick(index) }, shape = RoundedCornerShape(16.dp),
                        color = if (chosen) colors.primaryContainer else colors.surface) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            AccountBadge(options[index])
                            Text(options[index].ifBlank { "未指定" }, Modifier.weight(1f).padding(horizontal = 12.dp),
                                fontWeight = FontWeight.SemiBold)
                            if (chosen) Icon(Icons.Outlined.Check, "已选")
                        }
                    }
                }
            }
        }
    }
}
