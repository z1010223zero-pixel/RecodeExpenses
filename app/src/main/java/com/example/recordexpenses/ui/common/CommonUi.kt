package com.example.recordexpenses.ui.common

import android.widget.ImageView
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/** 渲染任意 drawable 资源 ID（系统/自绘图标混用，经 ImageView 互操作最稳）。 */
@Composable
fun IconRes(
        resId: Int,
        modifier: Modifier = Modifier,
        contentDescription: String? = null,
        tint: Color? = null
) {
    AndroidView(
            modifier = modifier,
            factory = { context ->
                ImageView(context).apply {
                    if (tint != null) {
                        setColorFilter(tint.toArgb())
                    }
                }
            },
            update = { imageView ->
                imageView.setImageResource(resId)
                imageView.contentDescription = contentDescription
            }
    )
}

/** 二级页统一标题行：可选返回箭头 + 粗体标题 + 右侧动作区。 */
@Composable
fun PageHeader(
        title: String,
        onBack: (() -> Unit)? = null,
        actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Text(
                title,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
        )
        actions()
    }
}
