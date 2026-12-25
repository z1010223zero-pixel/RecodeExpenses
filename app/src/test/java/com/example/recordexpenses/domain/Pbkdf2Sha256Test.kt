package com.example.recordexpenses.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.NoSuchAlgorithmException

class Pbkdf2Sha256Test {

    @Test
    fun compatMatchesStandardFactoryAcrossInputs() {
        val salts = listOf(
            ByteArray(16) { it.toByte() },
            ByteArray(16) { (0xFF - it * 17).toByte() },
            "salt".toByteArray(StandardCharsets.UTF_8),
            byteArrayOf(0, 1, -1, 127, -128)
        )
        val passwords = listOf(
            "1234",
            "000000",
            "888888",
            "",
            "测试口令 for Android 7 🔑",
            "仅供测试的十二位口令-12345"
        )
        val keyBitsCases = listOf(128, 160, 256, 320, 512)
        val iterationsCases = listOf(1, 2, 2100)

        for (password in passwords) {
            for (salt in salts) {
                for (iterations in iterationsCases) {
                    for (keyBits in keyBitsCases) {
                        val standard = Pbkdf2Sha256.derive(password, salt, iterations, keyBits)
                        val compat = Pbkdf2Sha256.deriveCompat(password, salt, iterations, keyBits)
                        assertEquals(keyBits / 8, standard.size)
                        assertArrayEquals(
                            "Mismatch for len=${password.length}, iters=$iterations, bits=$keyBits",
                            standard,
                            compat
                        )
                    }
                }
            }
        }
    }

    @Test
    fun matchesRfcTestVectors() {
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            toHex(Pbkdf2Sha256.deriveCompat("password", "salt".toByteArray(StandardCharsets.UTF_8), 1, 256))
        )
        assertEquals(
            "ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43",
            toHex(Pbkdf2Sha256.deriveCompat("password", "salt".toByteArray(StandardCharsets.UTF_8), 2, 256))
        )
        assertEquals(
            "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a",
            toHex(Pbkdf2Sha256.deriveCompat("password", "salt".toByteArray(StandardCharsets.UTF_8), 4096, 256))
        )
        assertEquals(
            "348c89dbcbd32b2f32d814b8116e84cf2b17347ebc1800181c4e2a1fb8dd53e1c635518c7dac47e9",
            toHex(
                Pbkdf2Sha256.deriveCompat(
                    "passwordPASSWORDpassword",
                    "saltSALTsaltSALTsaltSALTsaltSALTsalt".toByteArray(StandardCharsets.UTF_8),
                    4096,
                    320
                )
            )
        )
        assertEquals(
            "89b69d0516f829893c696226650a8687",
            toHex(
                Pbkdf2Sha256.deriveCompat(
                    "pass\u0000word",
                    "sa\u0000lt".toByteArray(StandardCharsets.UTF_8),
                    4096,
                    128
                )
            )
        )
        assertEquals(
            "4c9d748ae0f9043b42a414cc80500da37a3ed69977ca443c31516f585f6449c5",
            toHex(Pbkdf2Sha256.deriveCompat("", "salt".toByteArray(StandardCharsets.UTF_8), 10, 256))
        )
    }

    @Test
    fun fallsBackToCompatOnNoSuchAlgorithmException() {
        val salt = ByteArray(16) { (it * 3 + 7).toByte() }

        val pinExpected = Pbkdf2Sha256.derive("135790", salt, 60_000, 256)
        val pinFallback = Pbkdf2Sha256.deriveWithFactory("135790", salt, 60_000, 256) {
            throw NoSuchAlgorithmException("Simulated Android 7 missing PBKDF2WithHmacSHA256")
        }
        assertArrayEquals(pinExpected, pinFallback)

        val backupExpected = Pbkdf2Sha256.derive("备份测试口令-Android7", salt, 2100, 256)
        val backupFallback = Pbkdf2Sha256.deriveWithFactory("备份测试口令-Android7", salt, 2100, 256) {
            throw NoSuchAlgorithmException("Simulated Android 7 missing PBKDF2WithHmacSHA256")
        }
        assertArrayEquals(backupExpected, backupFallback)
    }

    @Test
    fun rejectsInvalidParameters() {
        val validSalt = byteArrayOf(1, 2, 3, 4)
        assertThrows(IllegalArgumentException::class.java) {
            Pbkdf2Sha256.derive("1234", ByteArray(0), 100, 256)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Pbkdf2Sha256.deriveCompat("1234", ByteArray(0), 100, 256)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Pbkdf2Sha256.derive("1234", validSalt, 0, 256)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Pbkdf2Sha256.deriveCompat("1234", validSalt, -1, 256)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Pbkdf2Sha256.derive("1234", validSalt, 100, 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Pbkdf2Sha256.deriveCompat("1234", validSalt, 100, 255)
        }
    }

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { String.format("%02x", it) }
}
