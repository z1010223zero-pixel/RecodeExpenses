package com.example.recordexpenses.ui.record

import org.junit.Assert.assertEquals
import org.junit.Test

class AmountKeypadTest {

    @Test
    fun appendDigitsFromZeroReplacesLeadingZero() {
        assertEquals("5", appendAmountValue("0", "5"))
        // 「0」上按 00 仍是 0，不产生前导零
        assertEquals("0", appendAmountValue("0", "00"))
        // 键盘只会送单数字与「00」，非零数字正常追加
        assertEquals("55", appendAmountValue("5", "5"))
    }

    @Test
    fun doubleZeroKeyRespectsIntegerCap() {
        var amount = "1"
        repeat(7) { amount = appendAmountValue(amount, "00") }
        assertEquals(12, amount.length)
    }

    @Test
    fun appendDecimalPointOnce() {
        assertEquals("0.", appendAmountValue("0", "."))
        assertEquals("0.", appendAmountValue("0.", "."))
        assertEquals("1.2", appendAmountValue("1.2", "."))
    }

    @Test
    fun decimalPlacesCappedAtTwo() {
        assertEquals("1.25", appendAmountValue("1.2", "5"))
        // 第三位小数被截断
        assertEquals("1.25", appendAmountValue("1.25", "6"))
        assertEquals("12.34", appendAmountValue("12.3", "45"))
    }

    @Test
    fun integerDigitsCappedAtTwelve() {
        var amount = "0"
        repeat(20) { amount = appendAmountValue(amount, "9") }
        assertEquals(12, amount.length)
        assertEquals("999999999999", amount)
    }

    @Test
    fun deleteFallsBackToZero() {
        assertEquals("0", deleteAmountCharacter("5"))
        assertEquals("0", deleteAmountCharacter(""))
        assertEquals("12", deleteAmountCharacter("123"))
        // 尾小数点连带删除
        assertEquals("1", deleteAmountCharacter("1."))
        assertEquals("1", deleteAmountCharacter("1.2"))
    }

    @Test
    fun displayFormatPadsDecimals() {
        assertEquals("12.00", formatAmountTextForDisplay("12"))
        assertEquals("12.30", formatAmountTextForDisplay("12.3"))
        assertEquals("12.34", formatAmountTextForDisplay("12.34"))
        assertEquals("12.00", formatAmountTextForDisplay("12."))
    }
}
