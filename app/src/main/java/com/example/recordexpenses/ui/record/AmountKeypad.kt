package com.example.recordexpenses.ui.record

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R
import com.example.recordexpenses.ui.theme.AmountFontFamily

/** 金额整数位上限（不含小数），防止无限追加产生超出业务语义的天文数字。 */
private const val MAX_INTEGER_DIGITS = 12

internal fun enterAmountKey(input: String, key: String): String {
    val start = input.lastIndexOfAny(charArrayOf('+', '-')) + 1
    if (key == "+" || key == "-") {
        return when {
            start == input.length -> input.dropLast(1) + key
            input.length >= 120 -> input
            else -> input + key
        }
    }
    return input.take(start) + appendAmountValue(input.substring(start).ifEmpty { "0" }, key)
}

/** 金额输入规则：追加按键内容（小数点去重、整数位 0 覆盖、整数位封顶、最多两位小数）。 */
fun appendAmountValue(current: String, value: String): String {
    if (value == ".") {
        if (current.contains(".")) {
            return current
        }
        return "$current."
    }
    var amountText = if (current == "0") {
        if (value == "00") "0" else value
    } else {
        current + value
    }
    val dotIndex = amountText.indexOf('.')
    if (dotIndex >= 0 && amountText.length - dotIndex > 3) {
        amountText = amountText.substring(0, dotIndex + 3)
    }
    if (dotIndex < 0 && amountText.length > MAX_INTEGER_DIGITS) {
        amountText = amountText.substring(0, MAX_INTEGER_DIGITS)
    }
    return amountText
}

/** 金额输入规则：删除末位（尾小数点连带删除，空串回落 0）。 */
fun deleteAmountCharacter(current: String): String {
    if (current.length <= 1) {
        return "0"
    }
    var amountText = current.substring(0, current.length - 1)
    if (amountText.endsWith(".")) {
        amountText = amountText.substring(0, amountText.length - 1)
    }
    return amountText.ifEmpty { "0" }
}

/** 金额展示规则：无小数/一位小数补齐两位。 */
fun formatAmountTextForDisplay(amountText: String): String {
    var displayValue = amountText
    when {
        displayValue.endsWith(".") -> displayValue += "00"
        !displayValue.contains(".") -> displayValue += ".00"
        else -> {
            val decimals = displayValue.length - displayValue.indexOf('.') - 1
            if (decimals == 0) {
                displayValue += "00"
            } else if (decimals == 1) {
                displayValue += "0"
            }
        }
    }
    return displayValue
}

/**
 * 现代圆角按键金额键盘（明细编辑弹窗与记账页共用）：
 * 告别生硬的 1px 表格线，改为独立圆角软键 + 琥珀金主完成键。
 */
@Composable
fun AmountKeypad(
        onKey: (String) -> Unit,
        onClear: () -> Unit,
        onDelete: () -> Unit,
        onDone: () -> Unit,
        modifier: Modifier = Modifier
) {
    val numBg = MaterialTheme.colorScheme.background
    val actionBg = MaterialTheme.colorScheme.surfaceVariant
    val doneBg = MaterialTheme.colorScheme.primaryContainer
    val textColor = MaterialTheme.colorScheme.onSurface
    val doneTextColor = MaterialTheme.colorScheme.onPrimaryContainer

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(54.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KeyCell("7", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("7") }
            KeyCell("8", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("8") }
            KeyCell("9", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("9") }
            KeyCell(stringResource(R.string.clear), actionBg, textColor, Modifier.weight(1f)) { onClear() }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(54.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KeyCell("4", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("4") }
            KeyCell("5", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("5") }
            KeyCell("6", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("6") }
            KeyCell("⌫", actionBg, textColor, Modifier.weight(1f)) { onDelete() }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(116.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(3f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KeyCell("1", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("1") }
                    KeyCell("2", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("2") }
                    KeyCell("3", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("3") }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KeyCell(".", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey(".") }
                    KeyCell("0", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("0") }
                    KeyCell("00", numBg, textColor, Modifier.weight(1f), isNumber = true) { onKey("00") }
                }
            }
            KeyCell(
                label = stringResource(R.string.done),
                bg = doneBg,
                textColor = doneTextColor,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                bold = true,
                onClick = onDone
            )
        }
    }
}

@Composable
internal fun CalculationKeypad(onKey: (String) -> Unit, onDelete: () -> Unit, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().background(colors.background).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        listOf(listOf("7", "8", "9", "⌫"), listOf("4", "5", "6", "+"),
            listOf("1", "2", "3", "-"), listOf(".", "0", "00", "=")).forEach { keys ->
            Row(Modifier.fillMaxWidth().height(49.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                keys.forEach { key ->
                    val cell = Modifier.weight(1f)
                    when (key) {
                        "=" -> KeyCell(stringResource(R.string.done), colors.primaryContainer,
                            colors.onPrimaryContainer, cell, bold = true, onClick = onDone)
                        "⌫" -> KeyCell(key, colors.surfaceVariant, colors.onSurface, cell, onClick = onDelete)
                        "+", "-" -> KeyCell(if (key == "-") "−" else key, colors.primaryContainer.copy(alpha = .36f),
                            colors.onSurface, cell, isNumber = true) { onKey(key) }
                        else -> KeyCell(key, colors.surface, colors.onSurface, cell, isNumber = true) { onKey(key) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCell(
        label: String,
        bg: Color,
        textColor: Color,
        modifier: Modifier,
        bold: Boolean = false,
        isNumber: Boolean = false,
        onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                    label,
                    color = textColor,
                    fontSize = if (isNumber) 21.sp else 16.sp,
                    fontFamily = if (isNumber) AmountFontFamily else null,
                    fontWeight = if (bold || isNumber) FontWeight.Bold else FontWeight.SemiBold
            )
        }
    }
}
