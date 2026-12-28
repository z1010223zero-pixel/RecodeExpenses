package com.example.recordexpenses.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 无障碍颜色对比度回归测试（Issue #36）：
 * 验证亮色/暗色模式下核心文本与背景 token 均满足 WCAG 2.1 AA 普通文字对比度（≥ 4.5:1）。
 */
class ColorContrastTest {

    private fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    @Test
    fun lightThemeCoreTokensMeetWcagAA() {
        val pairs = listOf(
            "light onPrimary / primary" to (md_light_onPrimary to md_light_primary),
            "light onPrimaryContainer / primaryContainer" to (md_light_onPrimaryContainer to md_light_primaryContainer),
            "light onSurface / surface" to (md_light_onSurface to md_light_surface),
            "light onBackground / background" to (md_light_onBackground to md_light_background),
            "light primary / surface" to (md_light_primary to md_light_surface)
        )
        for ((name, colors) in pairs) {
            val ratio = contrastRatio(colors.first, colors.second)
            assertTrue("$name contrast=$ratio < 4.5", ratio >= 4.5)
        }
    }

    @Test
    fun darkThemeCoreTokensMeetWcagAA() {
        val pairs = listOf(
            "dark onPrimary / primary" to (md_dark_onPrimary to md_dark_primary),
            "dark onPrimaryContainer / primaryContainer" to (md_dark_onPrimaryContainer to md_dark_primaryContainer),
            "dark onSurface / surface" to (md_dark_onSurface to md_dark_surface),
            "dark onBackground / background" to (md_dark_onBackground to md_dark_background),
            "dark primary / surface" to (md_dark_primary to md_dark_surface)
        )
        for ((name, colors) in pairs) {
            val ratio = contrastRatio(colors.first, colors.second)
            assertTrue("$name contrast=$ratio < 4.5", ratio >= 4.5)
        }
    }
}
