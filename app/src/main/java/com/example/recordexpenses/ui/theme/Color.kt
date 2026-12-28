package com.example.recordexpenses.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * 现代清新记账配色体系（琥珀暖金品牌色 + 高对比度纯白卡片 + 柔和云灰背景）：
 * - 亮色模式：背景采用柔和云灰 #F5F6FA，卡片采用纯白 #FFFFFF，彻底解决原先背景与卡片同色（#FBF7EA）导致的页面发黄、卡片隐形无层次问题。
 * - 暗色模式：背景采用深邃夜空黑 #0E1015，卡片采用深岩灰 #181B23，保证夜间阅读层次清晰。
 */

val md_light_primary = Color(0xFFB45309)          // 琥珀深金主色（白字对比度 5.02:1，满足 WCAG AA）
val md_light_onPrimary = Color(0xFFFFFFFF)
val md_light_primaryContainer = Color(0xFFFFE566) // 明亮品牌暖黄容器
val md_light_onPrimaryContainer = Color(0xFF1F1600)
val md_light_secondary = Color(0xFF525866)
val md_light_onSecondary = Color(0xFFFFFFFF)
val md_light_secondaryContainer = Color(0xFFE8ECF4)
val md_light_onSecondaryContainer = Color(0xFF1E2430)
val md_light_tertiary = Color(0xFF059669)         // 收入翠绿
val md_light_onTertiary = Color(0xFFFFFFFF)
val md_light_tertiaryContainer = Color(0xFFD1FAE5)
val md_light_onTertiaryContainer = Color(0xFF064E3B)
val md_light_error = Color(0xFFE11D48)            // 支出珊瑚红
val md_light_onError = Color(0xFFFFFFFF)
val md_light_errorContainer = Color(0xFFFFE4E6)
val md_light_onErrorContainer = Color(0xFF881337)
val md_light_background = Color(0xFFF5F6FA)       // 柔和云灰底色（衬托纯白卡片）
val md_light_onBackground = Color(0xFF111827)
val md_light_surface = Color(0xFFFFFFFF)          // 纯白卡片表面
val md_light_onSurface = Color(0xFF111827)
val md_light_surfaceVariant = Color(0xFFEEF0F6)   // 次级胶囊/输入框灰底
val md_light_onSurfaceVariant = Color(0xFF64748B)
val md_light_outline = Color(0xFF94A3B8)
val md_light_outlineVariant = Color(0xFFE2E8F0)   // 细腻卡片描边与分割线

val md_dark_primary = Color(0xFFFBBF24)
val md_dark_onPrimary = Color(0xFF281B00)
val md_dark_primaryContainer = Color(0xFF4D3800)
val md_dark_onPrimaryContainer = Color(0xFFFFE566)
val md_dark_secondary = Color(0xFFCBD5E1)
val md_dark_onSecondary = Color(0xFF1E293B)
val md_dark_secondaryContainer = Color(0xFF283040)
val md_dark_onSecondaryContainer = Color(0xFFE2E8F0)
val md_dark_tertiary = Color(0xFF34D399)
val md_dark_onTertiary = Color(0xFF022C22)
val md_dark_tertiaryContainer = Color(0xFF064E3B)
val md_dark_onTertiaryContainer = Color(0xFFD1FAE5)
val md_dark_error = Color(0xFFFB7185)
val md_dark_onError = Color(0xFF4C0519)
val md_dark_errorContainer = Color(0xFF881337)
val md_dark_onErrorContainer = Color(0xFFFFE4E6)
val md_dark_background = Color(0xFF0E1015)
val md_dark_onBackground = Color(0xFFF1F5F9)
val md_dark_surface = Color(0xFF181B23)
val md_dark_onSurface = Color(0xFFF1F5F9)
val md_dark_surfaceVariant = Color(0xFF232733)
val md_dark_onSurfaceVariant = Color(0xFF94A3B8)
val md_dark_outline = Color(0xFF64748B)
val md_dark_outlineVariant = Color(0xFF2A2F3D)

// 语义收支色（跨页面统一引用）
val IncomeGreen = Color(0xFF059669)
val IncomeGreenBg = Color(0xFFECFDF5)
val ExpenseRed = Color(0xFFE11D48)
val ExpenseRedBg = Color(0xFFFFF1F2)
val BrandGold = Color(0xFFFFDF38)
val BrandGoldDark = Color(0xFFD97706)
