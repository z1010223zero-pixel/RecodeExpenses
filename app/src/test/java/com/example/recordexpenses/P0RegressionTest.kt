package com.example.recordexpenses

import com.example.recordexpenses.domain.MoneyMath
import com.example.recordexpenses.sync.SyncMerge
import org.junit.Assert.*
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class P0RegressionTest {
    @Test fun centsRoundDecimalHalfUp() {
        assertEquals(101L, MoneyMath.toCents(1.005))
        assertEquals(268L, MoneyMath.toCents(2.675))
        assertEquals(-101L, MoneyMath.toCents(-1.005))
        assertEquals(30L, MoneyMath.toCents(0.1 + 0.2))
    }

    @Test fun encryptedBackupUsesFreshSaltAndRejectsTampering() {
        val data = "账本金额 123.45".toByteArray()
        val password = "仅供测试的十二位口令-12345"
        val encrypted = BackupCipher.encrypt(data, password)
        assertFalse(encrypted.contentEquals(BackupCipher.encrypt(data, password)))
        assertArrayEquals(data, BackupCipher.decrypt(encrypted, password))
        assertThrows(IllegalArgumentException::class.java) { BackupCipher.decrypt(encrypted, password + "x") }
        encrypted[37] = (encrypted[37].toInt() xor 1).toByte()
        assertThrows(IllegalArgumentException::class.java) { BackupCipher.decrypt(encrypted, password) }
        assertThrows(IllegalArgumentException::class.java) { BackupCipher.decrypt(encrypted.take(30).toByteArray(), password) }
    }

    @Test fun android7KdfMatchesStandardFactory() {
        val salt = ByteArray(16) { it.toByte() }
        val pass = "测试口令 for Android 7"
        val spec = PBEKeySpec(pass.toCharArray(), salt, 2100, 256)
        val expected = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        assertArrayEquals(expected, BackupCipher.deriveCompat(pass, salt, 2100))
    }

    @Test fun oneSideEditOrDeletePropagates() {
        val base = SyncMerge.hash("v1")
        assertEquals("edited", SyncMerge.choose(base, "edited", "v1"))
        assertEquals("edited", SyncMerge.choose(base, "v1", "edited"))
        assertEquals("", SyncMerge.choose(base, "", "v1"))
        assertEquals("", SyncMerge.choose(base, "v1", ""))
        assertEquals("", SyncMerge.choose("", "", ""))
    }

    @Test fun conflictsAndMissingCloudRecordsDoNotSilentlyOverwrite() {
        val base = SyncMerge.hash("v1")
        assertNull(SyncMerge.choose(base, "edit1", "edit2"))
        assertNull(SyncMerge.choose(base, "", "edit2"))
        assertNull(SyncMerge.choose(base, "edit1", ""))
        assertThrows(IllegalStateException::class.java) { SyncMerge.choose(base, "v1", null) }
    }
}
