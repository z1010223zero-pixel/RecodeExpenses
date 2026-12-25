package com.example.recordexpenses.domain

import java.nio.charset.StandardCharsets
import java.security.NoSuchAlgorithmException
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Shared RFC 8018 PBKDF2-HMAC-SHA256 key derivation helper.
 *
 * Uses the platform JCA [SecretKeyFactory] ("PBKDF2WithHmacSHA256") when available
 * (Android 8.0+ / API 26+ and standard JVMs) and transparently falls back on
 * [NoSuchAlgorithmException] to a pure-JCA [Mac] ("HmacSHA256") derivation so
 * Android 7.0/7.1 (API 24-25) devices work without crashing.
 */
object Pbkdf2Sha256 {

    const val DEFAULT_KEY_BITS = 256
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val HMAC_ALGORITHM = "HmacSHA256"

    @JvmStatic
    @JvmOverloads
    fun derive(
        password: String,
        salt: ByteArray,
        iterations: Int,
        keyBits: Int = DEFAULT_KEY_BITS
    ): ByteArray = deriveWithFactory(password, salt, iterations, keyBits) {
        SecretKeyFactory.getInstance(ALGORITHM)
    }

    internal fun deriveWithFactory(
        password: String,
        salt: ByteArray,
        iterations: Int,
        keyBits: Int = DEFAULT_KEY_BITS,
        factoryProvider: () -> SecretKeyFactory
    ): ByteArray {
        validateInputs(salt, iterations, keyBits)
        val passwordChars = password.toCharArray()
        val spec = PBEKeySpec(passwordChars, salt, iterations, keyBits)
        passwordChars.fill('\u0000')
        return try {
            try {
                factoryProvider().generateSecret(spec).encoded
            } catch (_: NoSuchAlgorithmException) {
                deriveCompat(password, salt, iterations, keyBits)
            }
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Pure-JCA RFC 8018 PBKDF2-HMAC-SHA256 implementation via [Mac] ("HmacSHA256").
     */
    @JvmStatic
    @JvmOverloads
    fun deriveCompat(
        password: String,
        salt: ByteArray,
        iterations: Int,
        keyBits: Int = DEFAULT_KEY_BITS
    ): ByteArray {
        validateInputs(salt, iterations, keyBits)
        val passwordBytes = password.toByteArray(StandardCharsets.UTF_8)
        // SecretKeySpec rejects an empty byte array; in HMAC-SHA256 a single 0x00 byte pads identically.
        val keyMaterial = if (passwordBytes.isEmpty()) byteArrayOf(0) else passwordBytes
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        try {
            mac.init(SecretKeySpec(keyMaterial, HMAC_ALGORITHM))
        } finally {
            passwordBytes.fill(0)
            if (keyMaterial !== passwordBytes) {
                keyMaterial.fill(0)
            }
        }

        val dkLen = keyBits / 8
        val hLen = mac.macLength
        val blockCount = (dkLen + hLen - 1) / hLen
        val out = ByteArray(dkLen)
        val intBlock = ByteArray(4)
        var offset = 0

        for (blockIndex in 1..blockCount) {
            intBlock[0] = (blockIndex ushr 24).toByte()
            intBlock[1] = (blockIndex ushr 16).toByte()
            intBlock[2] = (blockIndex ushr 8).toByte()
            intBlock[3] = blockIndex.toByte()

            mac.update(salt)
            mac.update(intBlock)
            var block = mac.doFinal()
            val accumulated = block.copyOf()
            for (round in 1 until iterations) {
                val next = mac.doFinal(block)
                block.fill(0)
                block = next
                for (i in accumulated.indices) {
                    accumulated[i] = (accumulated[i].toInt() xor block[i].toInt()).toByte()
                }
            }
            block.fill(0)

            val copyLen = minOf(hLen, dkLen - offset)
            System.arraycopy(accumulated, 0, out, offset, copyLen)
            accumulated.fill(0)
            offset += copyLen
        }
        return out
    }

    private fun validateInputs(salt: ByteArray, iterations: Int, keyBits: Int) {
        require(salt.isNotEmpty()) { "salt must not be empty" }
        require(iterations > 0) { "iterations must be positive" }
        require(keyBits > 0 && keyBits % 8 == 0) { "keyBits must be a positive multiple of 8" }
    }
}
