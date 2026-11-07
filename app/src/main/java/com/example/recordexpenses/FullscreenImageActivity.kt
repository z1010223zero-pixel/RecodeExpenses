package com.example.recordexpenses

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.ui.discover.UriImage
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 全屏图片查看器（Compose 迁移版）：黑底横向翻页 + 关闭按钮 + 页码（含系统状态栏与导航栏安全区避让）。 */
class FullscreenImageActivity : ComponentActivity() {

    private var uris by mutableStateOf<List<String>>(emptyList())
    private var initialIndex by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intentUris = intent.getStringArrayListExtra(EXTRA_URIS) ?: arrayListOf()
        uris = intentUris
        initialIndex = intent.getIntExtra(EXTRA_INDEX, 0)

        val composeView = ComposeView(this).apply {
            setContent {
                RecordExpensesTheme {
                    FullscreenImageViewer(
                            uris = uris,
                            initialIndex = initialIndex,
                            onClose = { finish() }
                    )
                }
            }
        }
        setContentView(composeView)
    }

    companion object {
        const val EXTRA_URIS = "image_uris"
        const val EXTRA_INDEX = "image_index"
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FullscreenImageViewer(uris: List<String>, initialIndex: Int, onClose: () -> Unit) {
    val pagerState = rememberPagerState(
            initialPage = initialIndex.coerceIn(0, maxOf(uris.size - 1, 0))
    ) { uris.size }

    Box(
            modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .systemBarsPadding()
    ) {
        if (uris.isEmpty()) {
            Text(
                    "No image",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center)
            )
        } else {
            HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
            ) { page ->
                UriImage(
                        uri = uris.getOrNull(page),
                        modifier = Modifier.fillMaxSize(),
                        crop = false
                )
            }
            IconButton(
                    onClick = onClose,
                    modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
            ) {
                Icon(
                        Icons.Filled.Close,
                        contentDescription = null,
                        tint = Color.White
                )
            }
            if (uris.size > 1) {
                Text(
                        "${pagerState.currentPage + 1}/${uris.size}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(16.dp)
                )
            }
        }
    }
}
