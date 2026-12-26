package com.example.recordexpenses.domain

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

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
        return try {
            "$FORMAT_V2:${toHex(salt)}:${toHex(key)}"
        } finally {
            key.fill(0)
        }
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
            val derived = pbkdf2(pin, salt)
            try {
                MessageDigest.isEqual(derived, expected)
            } finally {
                derived.fill(0)
            }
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

    /**
     * 将持久化的墙上时钟 / 单调时钟退避截止时间统一折算为当前单调时钟（elapsedRealtime）截止时间：
     * - 同次开机内优先使用单调时钟，彻底免疫系统时间前调/回拨；
     * - 跨重启或旧版本数据回退到墙上时钟，并将剩余时长封顶在 [maxLockoutMs] 以防止恶意回拨拉长锁定。
     */
    @JvmStatic
    fun resolveEffectiveLockoutUntilElapsedMs(
        wallLockoutUntilMs: Long,
        elapsedLockoutUntilMs: Long,
        nowWallMs: Long,
        nowElapsedMs: Long,
        maxLockoutMs: Long = LOCKOUT_MAX_MILLIS
    ): Long {
        if (elapsedLockoutUntilMs > nowElapsedMs) {
            val remaining = elapsedLockoutUntilMs - nowElapsedMs
            if (remaining <= maxLockoutMs) {
                return elapsedLockoutUntilMs
            }
        }
        if (wallLockoutUntilMs > nowWallMs) {
            val remaining = (wallLockoutUntilMs - nowWallMs).coerceAtMost(maxLockoutMs)
            return nowElapsedMs + remaining
        }
        return 0L
    }

    /**
     * Evaluates one PIN unlock attempt against active lockout, legacy SHA-256 upgrade,
     * and failure backoff state without mutating caller storage directly.
     */
    @JvmStatic
    fun evaluateAttempt(
        pin: String,
        storedHash: String,
        currentFailCount: Int,
        currentLockoutUntilMs: Long,
        nowMs: Long
    ): PinAttemptEvaluation {
        if (nowMs < currentLockoutUntilMs) {
            return PinAttemptEvaluation(
                outcome = PinVerifyOutcome(
                    success = false,
                    failCount = currentFailCount,
                    lockoutUntilMs = currentLockoutUntilMs
                ),
                blockedByLockout = true
            )
        }
        val ok = verify(pin, storedHash)
        return if (ok) {
            val upgraded = if (!hasSaltedFormat(storedHash)) hash(pin) else null
            PinAttemptEvaluation(
                outcome = PinVerifyOutcome(success = true, failCount = 0, lockoutUntilMs = 0L),
                upgradedPinHash = upgraded
            )
        } else {
            val nextFailCount = currentFailCount + 1
            val lockoutMs = lockoutMillisFor(nextFailCount)
            val nextLockoutUntil = if (lockoutMs > 0L) nowMs + lockoutMs else 0L
            PinAttemptEvaluation(
                outcome = PinVerifyOutcome(
                    success = false,
                    failCount = nextFailCount,
                    lockoutUntilMs = nextLockoutUntil
                )
            )
        }
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray =
        Pbkdf2Sha256.derive(pin, salt, PBKDF2_ITERATIONS, KEY_BITS)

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

/**
 * Result of evaluating one PIN verification attempt, including an optional
 * salted v2 hash upgrade when a legacy SHA-256 hash succeeds.
 */
data class PinAttemptEvaluation(
    val outcome: PinVerifyOutcome,
    val upgradedPinHash: String? = null,
    val blockedByLockout: Boolean = false
)

/**
 * Thread-safe single-flight gate for PIN verification attempts.
 * Uses a monotonic token so stale completion or cancellation callbacks
 * cannot release a newer attempt or allow duplicate unlock completions.
 */
class PinVerifyGuard {
    private val lock = Any()
    private var activeToken: Long = 0L
    private var nextToken: Long = 1L
    private var unlocked: Boolean = false

    fun tryAcquire(): Long {
        synchronized(lock) {
            if (unlocked || activeToken != 0L) {
                return 0L
            }
            val token = nextToken
            nextToken = if (nextToken == Long.MAX_VALUE) 1L else nextToken + 1L
            activeToken = token
            return token
        }
    }

    fun release(token: Long, succeeded: Boolean) {
        if (token == 0L) {
            return
        }
        synchronized(lock) {
            if (activeToken != token) {
                return
            }
            activeToken = 0L
            if (succeeded) {
                unlocked = true
            }
        }
    }

    fun isInFlight(): Boolean = synchronized(lock) { activeToken != 0L }

    fun isUnlocked(): Boolean = synchronized(lock) { unlocked }
}
