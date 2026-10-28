package com.example.recordexpenses.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.ui.common.PageHeader

/**
 * 账本管理页（Ivy 风格）：标题行 + 新增按钮 + 账本列表（当前账本徽标，点击切换）。
 */
@Composable
fun LedgerManageScreen(
        ledgers: List<Ledger>,
        activeLedgerId: Long,
        onBack: () -> Unit,
        onAddClick: () -> Unit,
        onSwitchLedger: (Ledger) -> Unit
) {
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        PageHeader(
                title = stringResource(R.string.ledger_manage),
                onBack = onBack
        ) {
            Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                            .padding(end = 12.dp)
                            .clickable(onClick = onAddClick)
            ) {
                Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(R.string.ledger_add),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp)
                )
            }
        }

        Text(
                stringResource(R.string.ledger_tip),
                modifier = Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
        )

        Spacer(Modifier.height(16.dp))
        Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
        ) {
            LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 20.dp, vertical = 8.dp
                    )
            ) {
                itemsIndexed(ledgers, key = { _, ledger -> ledger.id }) { _, ledger ->
                    val isCurrent = ledger.id == activeLedgerId
                    Row(
                            modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSwitchLedger(ledger) }
                                    .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                                ledger.name,
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                        )
                        if (isCurrent) {
                            Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                        stringResource(R.string.ledger_current_badge),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
