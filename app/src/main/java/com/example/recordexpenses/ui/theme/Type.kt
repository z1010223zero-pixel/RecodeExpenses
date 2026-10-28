package com.example.recordexpenses.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/*
 * 基于 Material 3 默认字阶：金额等数字场景配合等宽变体使用，
 * 中文正文依赖系统字体（PingFang / MiSans / HarmonyOS Sans）。
 */
val RecordTypography = Typography().let { base ->
    base.copy(
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    )
}

/** 金额展示用等宽字体，保持数字列对齐。 */
val AmountFontFamily: FontFamily = FontFamily.Monospace
