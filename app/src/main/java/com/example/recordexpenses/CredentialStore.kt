package com.example.recordexpenses

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object CredentialStore {
    private const val ALIAS = "recordexpenses.credentials.v1"
    private const val PROVIDER = "AndroidKeyStore"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }

    @JvmStatic
    @Synchronized
    fun save(prefs: SharedPreferences, name: String, raw: String?, endpoint: String) {
        val secret = raw.orEmpty().trim()
        val editor = prefs.edit().remove(name)
        if (secret.isBlank()) {
            editor.remove("$name.gcm").apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD("$name:$endpoint".toByteArray())
        val data = cipher.iv + cipher.doFinal(secret.toByteArray())
        editor.putString("$name.gcm", Base64.encodeToString(data, Base64.NO_WRAP)).apply()
    }

    @JvmStatic
    @Synchronized
    fun read(prefs: SharedPreferences, name: String, endpoint: String): String {
        return try {
            val encoded = prefs.getString("$name.gcm", null)
            if (encoded == null) {
                val legacy = prefs.getString(name, null) ?: return ""
                save(prefs, name, legacy, endpoint)
                return legacy
            }
            val data = Base64.decode(encoded, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
            cipher.updateAAD("$name:$endpoint".toByteArray())
            String(cipher.doFinal(data, 12, data.size - 12), Charsets.UTF_8)
        } catch (_: Exception) {
            // 密钥暂不可用或数据损坏时不回退到明文，也不覆盖原密文。
            ""
        }
    }
}
