package com.example.recordexpenses.domain

internal object AccountChoices {
    val defaults = listOf("微信", "支付宝", "银行卡", "现金")

    // Drafts store account indices. Never reorder or drop existing options during a session.
    fun append(existing: List<String>, names: List<String>): List<String> =
        (existing + names.map(String::trim).filter(String::isNotEmpty)).distinct()

    fun validNewName(raw: String): Boolean {
        val name = raw.trim()
        return name.length in 1..30 && name != "未指定" && name.none { it.isISOControl() }
    }
}
