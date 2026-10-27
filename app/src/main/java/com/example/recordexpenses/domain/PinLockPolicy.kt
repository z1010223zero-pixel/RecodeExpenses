package com.example.recordexpenses.domain

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * 启动密码（PIN）策略：只存 SHA-256 摘要，不落明文。
 * 纯 JVM 逻辑便于单元测试。
 */
object PinLockPolicy {

    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 6

    @JvmStatic
    fun isValidPin(pin: String?): Boolean {
        if (pin == null || pin.length !in MIN_LENGTH..MAX_LENGTH) {
            return false
        }
        return pin.all { it in '0'..'9' }
    }

    /** SHA-256 十六进制摘要；入参先按原文校验格式。 */
    @JvmStatic
    fun hash(pin: String): String {
        require(isValidPin(pin)) { "invalid pin format" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(pin.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { String.format("%02x", it) }
    }

    @JvmStatic
    fun verify(pin: String, pinHash: String): Boolean {
        return isValidPin(pin) && hash(pin) == pinHash
    }
}
