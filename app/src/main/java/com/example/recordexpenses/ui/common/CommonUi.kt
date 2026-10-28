package com.example.recordexpenses.ui.common

import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** 渲染任意 drawable 资源 ID（系统/自绘图标混用，经 ImageView 互操作最稳）。 */
@Composable
fun IconRes(resId: Int, modifier: Modifier = Modifier, contentDescription: String? = null) {
    AndroidView(
            modifier = modifier,
            factory = { context -> ImageView(context) },
            update = { imageView ->
                imageView.setImageResource(resId)
                imageView.contentDescription = contentDescription
            }
    )
}
