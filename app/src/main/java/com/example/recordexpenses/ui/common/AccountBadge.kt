package com.example.recordexpenses.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

@Composable
internal fun AccountBadge(name: String) {
    val (icon, tint) = when (name) {
        "微信" -> Icons.Outlined.ChatBubbleOutline to Color(0xFF08754B)
        "支付宝" -> Icons.Outlined.QrCode to Color(0xFF175EC4)
        "银行卡" -> Icons.Outlined.CreditCard to Color(0xFFAC4B20)
        "现金" -> Icons.Outlined.Payments to Color(0xFF986000)
        "", "未指定" -> Icons.Outlined.MoreHoriz to Color(0xFF515E74)
        else -> Icons.Outlined.AccountBalanceWallet to Color(0xFF6451A4)
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val containerColor = if (isDark) {
        lerp(MaterialTheme.colorScheme.surfaceVariant, tint, 0.28f)
    } else {
        lerp(Color.White, tint, 0.12f)
    }
    val iconTint = if (isDark) lerp(tint, Color.White, 0.35f) else tint
    Box(
        Modifier.size(38.dp).background(containerColor, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = iconTint)
    }
}
