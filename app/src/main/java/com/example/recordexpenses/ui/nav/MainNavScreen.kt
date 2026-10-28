package com.example.recordexpenses.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R
import com.example.recordexpenses.ui.common.IconRes

/** 底部导航 tab。 */
enum class NavTab(val labelRes: Int, val iconRes: Int) {
    DETAILS(R.string.details, android.R.drawable.ic_menu_agenda),
    CHARTS(R.string.charts, android.R.drawable.ic_menu_sort_by_size),
    DISCOVER(R.string.discover, android.R.drawable.ic_menu_search),
    MY(R.string.my, android.R.drawable.ic_menu_myplaces)
}

/** 主界面底部导航栏（Compose + M3）：四个 tab + 中央凸起记账按钮。 */
@Composable
fun NavBottomBar(
        currentTab: NavTab,
        onTabSelected: (NavTab) -> Unit,
        onRecordClick: () -> Unit
) {
    val selectedColor = colorResource(R.color.primaryDark)
    val normalColor = colorResource(R.color.textSecondary)
    // 外层高度 = 栏 68dp + 加号凸出 24dp，加号顶部对齐 Box 顶、栏贴 Box 底
    Box(
            modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
    ) {
        Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 12.dp,
                modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(68.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth().height(68.dp)) {
                NavItem(NavTab.DETAILS, currentTab, selectedColor, normalColor,
                        Modifier.weight(1f)) { onTabSelected(NavTab.DETAILS) }
                NavItem(NavTab.CHARTS, currentTab, selectedColor, normalColor,
                        Modifier.weight(1f)) { onTabSelected(NavTab.CHARTS) }
                Spacer(Modifier.weight(1f))
                NavItem(NavTab.DISCOVER, currentTab, selectedColor, normalColor,
                        Modifier.weight(1f)) { onTabSelected(NavTab.DISCOVER) }
                NavItem(NavTab.MY, currentTab, selectedColor, normalColor,
                        Modifier.weight(1f)) { onTabSelected(NavTab.MY) }
            }
        }
        Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(48.dp)
                        .clickable(onClick = onRecordClick)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                IconRes(
                        R.drawable.ic_add,
                        modifier = Modifier.size(24.dp),
                        contentDescription = stringResource(R.string.record),
                        tint = colorResource(R.color.textPrimary)
                )
            }
        }
    }
}

@Composable
private fun NavItem(
        tab: NavTab,
        currentTab: NavTab,
        selectedColor: androidx.compose.ui.graphics.Color,
        normalColor: androidx.compose.ui.graphics.Color,
        modifier: Modifier,
        onClick: () -> Unit
) {
    val selected = tab == currentTab
    val color = if (selected) selectedColor else normalColor
    Column(
            modifier = modifier
                    .fillMaxSize()
                    .clickable(onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        IconRes(
                tab.iconRes,
                modifier = Modifier.size(24.dp),
                contentDescription = stringResource(tab.labelRes),
                tint = color
        )
        Spacer(Modifier.height(4.dp))
        Text(
                stringResource(tab.labelRes),
                color = color,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
        )
    }
}
