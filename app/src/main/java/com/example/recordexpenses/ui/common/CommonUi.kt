package com.example.recordexpenses.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Elderly
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Liquor
import androidx.compose.material.icons.outlined.LocalGroceryStore
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.LocalMall
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R

/** 分类视觉样式：柔和浅底色 + 高对比度饱和图标色，彻底告别白字配浅黄底看不清的问题。 */
data class CategoryVisualStyle(
    val containerColor: Color,
    val iconColor: Color,
    val vector: ImageVector
)

private data class DualTone(val bg: Color, val fg: Color)

private val ToneAmber = DualTone(Color(0xFFFEF3C7), Color(0xFFD97706))
private val ToneBlue = DualTone(Color(0xFFDBEAFE), Color(0xFF2563EB))
private val ToneEmerald = DualTone(Color(0xFFD1FAE5), Color(0xFF059669))
private val ToneRose = DualTone(Color(0xFFFFE4E6), Color(0xFFE11D48))
private val ToneViolet = DualTone(Color(0xFFEDE9FE), Color(0xFF7C3AED))
private val ToneCyan = DualTone(Color(0xFFCFFAFE), Color(0xFF0891B2))
private val ToneOrange = DualTone(Color(0xFFFFEDD5), Color(0xFFEA580C))
private val ToneSlate = DualTone(Color(0xFFE2E8F0), Color(0xFF475569))

private val paletteList = listOf(
    ToneAmber, ToneBlue, ToneEmerald, ToneRose,
    ToneViolet, ToneCyan, ToneOrange, ToneSlate
)

/** 根据分类名称与图标资源 ID 解析高清 Material 矢量图标与双色配色。 */
fun resolveCategoryVisual(name: String?, iconResId: Int = 0): CategoryVisualStyle {
    val clean = name?.removeSuffix("（推荐）")?.trim().orEmpty()
    val tone: DualTone = when (clean) {
        "餐饮", "零食", "烟酒" -> ToneAmber
        "购物", "服饰", "日用", "办公" -> ToneBlue
        "交通", "蔬菜", "水果", "旅行", "运动" -> ToneEmerald
        "工资", "奖金", "礼金", "礼物", "美容", "社交" -> ToneRose
        "娱乐", "数码", "通讯", "学习", "书籍" -> ToneViolet
        "住房", "居家", "汽车", "维修", "兼职", "理财" -> ToneCyan
        "医疗", "孩子", "长辈", "宠物", "报销", "退款" -> ToneOrange
        "转账", "其他" -> ToneSlate
        else -> {
            if (clean.isEmpty()) ToneAmber
            else paletteList[((clean.hashCode() % paletteList.size) + paletteList.size) % paletteList.size]
        }
    }
    val vector = resolveVectorForCategoryOrRes(clean, iconResId)
    return CategoryVisualStyle(tone.bg, tone.fg, vector)
}

/** 将分类名或旧版 android.R.drawable.ic_menu_* 资源 ID 映射为现代高清矢量图标。 */
fun resolveVectorForCategoryOrRes(name: String?, resId: Int): ImageVector {
    val clean = name?.removeSuffix("（推荐）")?.trim().orEmpty()
    when (clean) {
        "餐饮" -> return Icons.Outlined.Restaurant
        "购物" -> return Icons.Outlined.ShoppingCart
        "交通" -> return Icons.Outlined.DirectionsBus
        "日用" -> return Icons.Outlined.CleaningServices
        "蔬菜" -> return Icons.Outlined.Eco
        "水果" -> return Icons.Outlined.LocalGroceryStore
        "零食" -> return Icons.Outlined.Cookie
        "娱乐" -> return Icons.Outlined.SportsEsports
        "通讯" -> return Icons.Outlined.PhoneAndroid
        "服饰" -> return Icons.Outlined.Checkroom
        "美容" -> return Icons.Outlined.FaceRetouchingNatural
        "住房" -> return Icons.Outlined.Home
        "居家" -> return Icons.Outlined.Weekend
        "孩子" -> return Icons.Outlined.ChildCare
        "长辈" -> return Icons.Outlined.Elderly
        "社交" -> return Icons.Outlined.Group
        "旅行" -> return Icons.Outlined.Flight
        "烟酒" -> return Icons.Outlined.Liquor
        "数码" -> return Icons.Outlined.Devices
        "汽车" -> return Icons.Outlined.DirectionsCar
        "医疗" -> return Icons.Outlined.MedicalServices
        "书籍" -> return Icons.AutoMirrored.Outlined.MenuBook
        "学习" -> return Icons.Outlined.School
        "宠物" -> return Icons.Outlined.Pets
        "礼金" -> return Icons.Outlined.VolunteerActivism
        "礼物" -> return Icons.Outlined.CardGiftcard
        "办公" -> return Icons.Outlined.WorkOutline
        "维修" -> return Icons.Outlined.Handyman
        "运动" -> return Icons.Outlined.FitnessCenter
        "工资" -> return Icons.Outlined.Payments
        "奖金" -> return Icons.Outlined.EmojiEvents
        "兼职" -> return Icons.Outlined.WorkHistory
        "理财" -> return Icons.AutoMirrored.Outlined.TrendingUp
        "报销" -> return Icons.Outlined.Receipt
        "退款" -> return Icons.Outlined.CurrencyExchange
        "转账" -> return Icons.Outlined.SwapHoriz
        "其他" -> return Icons.Outlined.Category
    }
    return when (resId) {
        R.drawable.ic_category_food -> Icons.Outlined.Restaurant
        R.drawable.ic_category_shopping -> Icons.Outlined.ShoppingCart
        R.drawable.ic_category_transport -> Icons.Outlined.DirectionsBus
        R.drawable.ic_add -> Icons.Filled.Add
        R.drawable.ic_visibility_on -> Icons.Outlined.Visibility
        R.drawable.ic_visibility_off -> Icons.Outlined.VisibilityOff
        R.drawable.ic_notification -> Icons.Outlined.Notifications
        android.R.drawable.ic_menu_edit -> Icons.Outlined.Edit
        android.R.drawable.ic_menu_crop -> Icons.Outlined.Eco
        android.R.drawable.ic_menu_compass -> Icons.Outlined.Explore
        android.R.drawable.ic_menu_gallery -> Icons.Outlined.Image
        android.R.drawable.ic_menu_search -> Icons.Outlined.Search
        android.R.drawable.ic_menu_call -> Icons.Outlined.Call
        android.R.drawable.ic_menu_camera -> Icons.Outlined.CameraAlt
        android.R.drawable.ic_menu_myplaces -> Icons.Outlined.Home
        android.R.drawable.ic_menu_manage -> Icons.Outlined.Build
        android.R.drawable.ic_menu_help -> Icons.AutoMirrored.Outlined.HelpOutline
        android.R.drawable.ic_menu_share -> Icons.Outlined.Share
        android.R.drawable.ic_menu_info_details -> Icons.Outlined.Paid
        android.R.drawable.ic_menu_view -> Icons.Outlined.Devices
        android.R.drawable.ic_menu_agenda -> Icons.Outlined.Receipt
        android.R.drawable.ic_menu_send -> Icons.Outlined.Redeem
        android.R.drawable.ic_menu_sort_by_size -> Icons.Outlined.PieChart
        android.R.drawable.star_big_on -> Icons.Outlined.StarBorder
        android.R.drawable.ic_menu_more -> Icons.Outlined.MoreHoriz
        else -> Icons.Outlined.Category
    }
}

/**
 * 统一圆角超椭圆分类徽章（Squircle Badge）：
 * 明细列表、记账宫格、排行榜、分类管理统一使用，视觉干净现代且对比度清晰。
 */
@Composable
fun CategoryBadge(
    categoryName: String?,
    iconResId: Int,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    selected: Boolean = false
) {
    val style = resolveCategoryVisual(categoryName, iconResId)
    val shape = RoundedCornerShape(size * 0.34f)
    val bgColor = if (selected) style.iconColor else style.containerColor
    val fgColor = if (selected) Color.White else style.iconColor

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
            .then(
                if (selected) {
                    Modifier.border(2.dp, style.iconColor.copy(alpha = 0.35f), shape)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = style.vector,
            contentDescription = categoryName,
            tint = fgColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

/** 渲染任意图标资源 ID：优先映射为高清 Compose 矢量图标，彻底淘汰模糊的 Android 2.3 位图图标。 */
@Composable
fun IconRes(
        resId: Int,
        modifier: Modifier = Modifier,
        contentDescription: String? = null,
        tint: Color? = null
) {
    val style = resolveCategoryVisual(contentDescription, resId)
    val resolvedTint = tint ?: style.iconColor
    Icon(
        imageVector = style.vector,
        contentDescription = contentDescription,
        tint = resolvedTint,
        modifier = modifier
    )
}

/** 二级页统一标题行：自适应系统状态栏安全间距 + 圆角返回按钮 + 粗体标题 + 右侧动作区。 */
@Composable
fun PageHeader(
        title: String,
        onBack: (() -> Unit)? = null,
        actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.padding(end = 12.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Text(
                title,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
        )
        actions()
    }
}

/** 通用消息弹窗状态：标题/正文 + 最多四个按钮（正/负/中性/附加），替代 AlertDialog.Builder。 */
class MessageDialogState(
        val title: String,
        val message: String,
        val positive: String? = null,
        val onPositive: (() -> Unit)? = null,
        val negative: String? = null,
        val onNegative: (() -> Unit)? = null,
        val neutral: String? = null,
        val onNeutral: (() -> Unit)? = null,
        val extra: String? = null,
        val onExtra: (() -> Unit)? = null
)

/** MessageDialogState 的 Compose 渲染（支持正/负/中性/附加四按钮）。 */
@Composable
fun MessageAlertDialog(state: MessageDialogState, onDismiss: () -> Unit) {
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    state.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        state.message,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                        if (state.neutral != null) {
                            TextButton(onClick = {
                                onDismiss()
                                state.onNeutral?.invoke()
                            }) { Text(state.neutral) }
                        }
                        if (state.extra != null) {
                            TextButton(onClick = {
                                onDismiss()
                                state.onExtra?.invoke()
                            }) { Text(state.extra) }
                        }
                        if (state.negative != null) {
                            TextButton(onClick = {
                                onDismiss()
                                state.onNegative?.invoke()
                            }) { Text(state.negative) }
                        }
                        if (state.positive != null) {
                            TextButton(onClick = {
                                onDismiss()
                                state.onPositive?.invoke()
                            }) {
                                Text(
                                    state.positive,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {}
    )
}
