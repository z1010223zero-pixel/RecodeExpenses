package com.example.recordexpenses.ui.nav

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R

/** 底部导航 tab（采用现代矢量图标，区分选中实心与未选中线框态）。 */
enum class NavTab(
    val labelRes: Int,
    val iconRes: Int,
    val unselectedIcon: ImageVector,
    val selectedIcon: ImageVector
) {
    DETAILS(
        R.string.details,
        android.R.drawable.ic_menu_agenda,
        Icons.Outlined.Receipt,
        Icons.Filled.Receipt
    ),
    CHARTS(
        R.string.charts,
        android.R.drawable.ic_menu_sort_by_size,
        Icons.Outlined.PieChart,
        Icons.Filled.PieChart
    ),
    DISCOVER(
        R.string.discover,
        android.R.drawable.ic_menu_search,
        Icons.Outlined.Explore,
        Icons.Filled.Explore
    ),
    MY(
        R.string.my,
        android.R.drawable.ic_menu_myplaces,
        Icons.Outlined.PersonOutline,
        Icons.Filled.Person
    )
}

/** 主界面底部导航：悬浮胶囊底栏 + 选中态胶囊底色 + 中央凸起琥珀金记账主按钮。 */
@Composable
fun NavBottomBar(
        currentTab: NavTab,
        onTabSelected: (NavTab) -> Unit,
        onRecordClick: () -> Unit
) {
    Box(
            modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .background(Color.Transparent)
    ) {
        Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                        .fillMaxWidth()
                        .height(64.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavItem(
                    tab = NavTab.DETAILS,
                    currentTab = currentTab,
                    modifier = Modifier.weight(1f)
                ) { onTabSelected(NavTab.DETAILS) }
                NavItem(
                    tab = NavTab.CHARTS,
                    currentTab = currentTab,
                    modifier = Modifier.weight(1f)
                ) { onTabSelected(NavTab.CHARTS) }
                Spacer(Modifier.width(64.dp))
                NavItem(
                    tab = NavTab.DISCOVER,
                    currentTab = currentTab,
                    modifier = Modifier.weight(1f)
                ) { onTabSelected(NavTab.DISCOVER) }
                NavItem(
                    tab = NavTab.MY,
                    currentTab = currentTab,
                    modifier = Modifier.weight(1f)
                ) { onTabSelected(NavTab.MY) }
            }
        }

        // 中央凸起「记一笔」主按钮（带外圈柔和描边）
        Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 10.dp,
                border = BorderStroke(3.dp, MaterialTheme.colorScheme.surface),
                modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = 4.dp)
                        .size(58.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRecordClick)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                        imageVector = Icons.Filled.Add,
                        modifier = Modifier.size(28.dp),
                        contentDescription = stringResource(R.string.record),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun NavItem(
        tab: NavTab,
        currentTab: NavTab,
        modifier: Modifier,
        onClick: () -> Unit
) {
    val selected = tab == currentTab
    val iconColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "navIconColor"
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else Color.Transparent,
        label = "navPillColor"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Column(
            modifier = modifier
                    .fillMaxHeight()
                    .selectable(
                        selected = selected,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab,
                        onClick = onClick
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(pillColor)
                .padding(horizontal = 14.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    modifier = Modifier.size(22.dp),
                    contentDescription = null,
                    tint = iconColor
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
                stringResource(tab.labelRes),
                color = iconColor,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center
        )
    }
}
