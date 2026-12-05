package com.tracker.app.data.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class BackupPasswordStore {
    fun encrypt(password: CharArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val source = StandardCharsets.UTF_8.encode(CharBuffer.wrap(password))
        val cleartext = ByteArray(source.remaining())
        return try {
            source.get(cleartext)
            val encrypted = cipher.doFinal(cleartext)
            Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        } finally {
            cleartext.fill(0)
            if (source.hasArray()) source.array().fill(0)
        }
    }

    fun decrypt(encoded: String): CharArray {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > GCM_NONCE_BYTES) { "Stored backup password is damaged" }
        val nonce = packed.copyOfRange(0, GCM_NONCE_BYTES)
        val ciphertext = packed.copyOfRange(GCM_NONCE_BYTES, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, nonce))
        val cleartext = cipher.doFinal(ciphertext)
        return try {
            val chars = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(cleartext))
            try {
                CharArray(chars.remaining()).also(chars::get)
            } finally {
                if (chars.hasArray()) chars.array().fill('\u0000')
            }
        } finally {
            cleartext.fill(0)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "tracker_backup_password"
        private const val GCM_NONCE_BYTES = 12
    }
}
