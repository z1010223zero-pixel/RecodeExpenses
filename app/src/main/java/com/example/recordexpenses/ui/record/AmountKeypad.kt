package com.example.recordexpenses.ui.record

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R

/** 金额整数位上限（不含小数），防止无限追加产生超出业务语义的天文数字。 */
private const val MAX_INTEGER_DIGITS = 12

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
 * 金额键盘（明细编辑弹窗与记账页共用）：
 * 7 8 9 清除 / 4 5 6 删除 / 1 2 3 完成(跨两行) / . 0 00。
 */
@Composable
fun AmountKeypad(
        onKey: (String) -> Unit,
        onClear: () -> Unit,
        onDelete: () -> Unit,
        onDone: () -> Unit,
        modifier: Modifier = Modifier
) {
    val keyBg = colorResource(R.color.keySurface)
    val keyBorder = colorResource(R.color.keyBorder)
    val keyText = colorResource(R.color.textPrimary)
    val doneBg = colorResource(R.color.keyAction)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().height(64.dp)) {
            KeyCell("7", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("7") }
            KeyCell("8", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("8") }
            KeyCell("9", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("9") }
            KeyCell(stringResource(R.string.clear), keyBg, keyBorder, keyText, Modifier.weight(1f)) { onClear() }
        }
        Row(modifier = Modifier.fillMaxWidth().height(64.dp)) {
            KeyCell("4", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("4") }
            KeyCell("5", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("5") }
            KeyCell("6", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("6") }
            KeyCell(stringResource(R.string.delete), keyBg, keyBorder, keyText, Modifier.weight(1f)) { onDelete() }
        }
        Row(modifier = Modifier.fillMaxWidth().height(128.dp)) {
            Column(modifier = Modifier.weight(3f)) {
                Row(modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    KeyCell("1", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("1") }
                    KeyCell("2", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("2") }
                    KeyCell("3", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("3") }
                }
                Row(modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    KeyCell(".", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey(".") }
                    KeyCell("0", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("0") }
                    KeyCell("00", keyBg, keyBorder, keyText, Modifier.weight(1f)) { onKey("00") }
                }
            }
            KeyCell(
                    stringResource(R.string.done), doneBg, keyBorder, keyText,
                    Modifier.weight(1f).fillMaxHeight(), bold = true, onClick = onDone
            )
        }
    }
}

@Composable
private fun KeyCell(
        label: String,
        bg: androidx.compose.ui.graphics.Color,
        border: androidx.compose.ui.graphics.Color,
        textColor: androidx.compose.ui.graphics.Color,
        modifier: Modifier,
        bold: Boolean = false,
        onClick: () -> Unit
) {
    Box(
            modifier = modifier
                    .background(bg)
                    .clickable(onClick = onClick)
    ) {
        // 底部与右侧 1px 分隔线（对齐原 keypad_button_bg layer-list）
        Box(
                Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(border)
        )
        Box(
                Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(1.dp)
                        .background(border)
        )
        Text(
                label,
                color = textColor,
                fontSize = 22.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.align(Alignment.Center)
        )
    }
}
