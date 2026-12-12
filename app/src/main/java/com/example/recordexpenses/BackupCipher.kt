package com.example.recordexpenses

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object BackupCipher {
    private const val ROUNDS = 600_000
    private val magic = "REBK0001".toByteArray()
    private val random = SecureRandom()
    const val MAX_BYTES = ArchiveIO.MAX_ZIP + 8 + 16 + 12 + 16

    // Android 7 没有系统 PBKDF2-HMAC-SHA256 工厂，使用同一算法的兼容实现。
    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256)
        try {
            val material = try {
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } catch (_: java.security.NoSuchAlgorithmException) {
                deriveCompat(password, salt, ROUNDS)
            }
            return try { SecretKeySpec(material, "AES") } finally { material.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }

    // RFC 8018: 256 位输出只需第一个块。
    internal fun deriveCompat(password: String, salt: ByteArray, rounds: Int): ByteArray {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password.toByteArray(), "HmacSHA256"))
        var block = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
        val result = block.copyOf()
        repeat(rounds - 1) {
            block = mac.doFinal(block)
            for (i in result.indices) result[i] = (result[i].toInt() xor block[i].toInt()).toByte()
        }
        block.fill(0)
        return result
    }

    fun encrypt(data: ByteArray, password: String): ByteArray {
        require(password.length >= 12) { "请先设置至少 12 位备份口令" }
        require(data.size <= ArchiveIO.MAX_ZIP) { "备份超过 32 MiB" }
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val header = magic + salt + iv
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        return header + cipher.doFinal(data)
    }

    fun decrypt(data: ByteArray, password: String): ByteArray {
        require(data.size in 52..MAX_BYTES && data.copyOfRange(0, 8).contentEquals(magic)) {
            "文件不是受支持的加密备份"
        }
        require(password.isNotEmpty()) { "请先设置原备份口令" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        try {
            cipher.init(Cipher.DECRYPT_MODE, key(password, data.copyOfRange(8, 24)), GCMParameterSpec(128, data, 24, 12))
            cipher.updateAAD(data, 0, 36)
            return cipher.doFinal(data, 36, data.size - 36)
        } catch (error: GeneralSecurityException) {
            throw IllegalArgumentException("备份口令错误或文件损坏，未导入数据", error)
        }
    }
}
