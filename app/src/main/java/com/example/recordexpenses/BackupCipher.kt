package com.example.recordexpenses

import com.example.recordexpenses.domain.Pbkdf2Sha256
import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object BackupCipher {
    private const val ROUNDS = 600_000
    private val magic = "REBK0001".toByteArray(Charsets.US_ASCII)
    val streamMagic = "REBK0002".toByteArray(Charsets.US_ASCII)
    private val random = SecureRandom()
    const val MAX_BYTES = ArchiveIO.MAX_ZIP + 8 + 16 + 12 + 16

    private fun streaming(password: String, salt: ByteArray): AesGcmHkdfStreaming {
        require(password.isNotBlank()) { "请先设置原备份口令" }
        val material = key(password, salt).encoded
        return try {
            AesGcmHkdfStreaming(material, "HmacSha256", 32, 1024 * 1024, 0)
        } finally {
            material.fill(0)
        }
    }

    fun encryptingStream(output: OutputStream, password: String): OutputStream {
        require(password.length >= 12) { "请先设置至少 12 位备份口令" }
        val salt = ByteArray(16).also(random::nextBytes)
        val cipher = streaming(password, salt)
        val header = streamMagic + salt
        output.write(header)
        return cipher.newEncryptingStream(output, header)
    }

    fun decryptingStream(input: InputStream, password: String): InputStream {
        val header = ByteArray(24)
        try {
            DataInputStream(input).readFully(header)
        } catch (error: EOFException) {
            throw IllegalArgumentException("备份口令错误或文件损坏，未导入数据", error)
        }
        require(header.copyOf(8).contentEquals(streamMagic)) { "备份版本不支持" }
        return streaming(password, header.copyOfRange(8, 24)).newDecryptingStream(input, header)
    }

    // Android 7 没有系统 PBKDF2-HMAC-SHA256 工厂，使用共享兼容实现。
    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val material = Pbkdf2Sha256.derive(password, salt, ROUNDS, 256)
        return try {
            SecretKeySpec(material, "AES")
        } finally {
            material.fill(0)
        }
    }

    // 保留 internal 委托入口，兼容已有回归测试（P0RegressionTest）。
    internal fun deriveCompat(password: String, salt: ByteArray, rounds: Int): ByteArray =
        Pbkdf2Sha256.deriveCompat(password, salt, rounds, 256)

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
