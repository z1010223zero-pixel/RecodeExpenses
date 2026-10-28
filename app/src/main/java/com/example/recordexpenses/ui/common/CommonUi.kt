package com.example.recordexpenses.ui.common

import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
