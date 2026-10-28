package com.example.recordexpenses.domain

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * 启动密码（PIN）策略：只存摘要，不落明文。
 * 现行格式为「v2:盐:PBKDF2 摘要」，随机盐保证同一 PIN 两次哈希结果不同；
 * 历史无盐 SHA-256 摘要在 verify 中仍可识别，验证成功后由调用方透明升级
 * （见 [hasSaltedFormat]）。比较一律走 [MessageDigest.isEqual] 常量时间实现。
 * 纯 JVM 逻辑便于单元测试。
 */
object PinLockPolicy {

    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 6

    /** PIN 连续失败退避：3 次起 30s 起步翻倍，封顶 15 分钟。 */
    private const val LOCKOUT_START_FAILS = 3
    private const val LOCKOUT_BASE_SECONDS = 30L
    private const val LOCKOUT_MAX_MILLIS = 15 * 60 * 1000L
    private const val LOCKOUT_MAX_DOUBLING = 5

    private const val FORMAT_V2 = "v2"
    private const val PBKDF2_ITERATIONS = 60_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    @JvmStatic
    fun isValidPin(pin: String?): Boolean {
        if (pin == null || pin.length !in MIN_LENGTH..MAX_LENGTH) {
            return false
        }
        return pin.all { it in '0'..'9' }
    }

    /** 加盐 PBKDF2 摘要，格式 "v2:<hex 盐>:<hex 密钥>"；入参先按原文校验格式。 */
    @JvmStatic
    fun hash(pin: String): String {
        require(isValidPin(pin)) { "invalid pin format" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val key = pbkdf2(pin, salt)
        return "$FORMAT_V2:${toHex(salt)}:${toHex(key)}"
    }

    /** 存量摘要是否已是加盐格式；无盐历史摘要验证成功后应由调用方重新 hash 入库。 */
    @JvmStatic
    fun hasSaltedFormat(storedHash: String): Boolean {
        return storedHash.startsWith("$FORMAT_V2:")
    }

    @JvmStatic
    fun verify(pin: String, storedHash: String): Boolean {
        if (!isValidPin(pin) || storedHash.isEmpty()) {
            return false
        }
        return if (hasSaltedFormat(storedHash)) {
            val parts = storedHash.split(":")
            if (parts.size != 3) {
                return false
            }
            val salt = hexToBytes(parts[1]) ?: return false
            val expected = hexToBytes(parts[2]) ?: return false
            MessageDigest.isEqual(pbkdf2(pin, salt), expected)
        } else {
            // 历史格式：无盐 SHA-256，常量时间比较
            val legacy = MessageDigest.getInstance("SHA-256")
                .digest(pin.toByteArray(StandardCharsets.UTF_8))
            MessageDigest.isEqual(legacy, hexToBytes(storedHash) ?: return false)
        }
    }

    /**
     * 连续失败 [failCount] 次后的退避时长（毫秒），0 表示不锁定。
     * 3 次起依次 30s、1m、2m、4m、8m，封顶 15 分钟。
     */
    @JvmStatic
    fun lockoutMillisFor(failCount: Int): Long {
        if (failCount < LOCKOUT_START_FAILS) {
            return 0L
        }
        val step = (failCount - LOCKOUT_START_FAILS).coerceAtMost(LOCKOUT_MAX_DOUBLING)
        val seconds = LOCKOUT_BASE_SECONDS shl step
        return (seconds * 1000L).coerceAtMost(LOCKOUT_MAX_MILLIS)
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
    }

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { String.format("%02x", it) }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) {
            return null
        }
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val high = Character.digit(hex[i * 2], 16)
            val low = Character.digit(hex[i * 2 + 1], 16)
            if (high < 0 || low < 0) {
                return null
            }
            out[i] = ((high shl 4) + low).toByte()
        }
        return out
    }
}

/** 一次 PIN 校验的完整结果：除成败外还带回失败计数与退避截止时间，供 UI 展示倒计时。 */
data class PinVerifyOutcome(
    val success: Boolean,
    val failCount: Int,
    val lockoutUntilMs: Long
)
