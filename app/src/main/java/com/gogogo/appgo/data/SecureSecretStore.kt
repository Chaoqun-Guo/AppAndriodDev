package com.gogogo.appgo.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Pure JVM/Android AES-256-GCM codec with versioned prefix for seamless migration
 * from legacy plaintext SharedPreferences values.
 */
object AesGcmCodec {
    const val PREFIX = "enc:v1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128

    fun encrypt(key: SecretKey, plainText: String, ivOverride: ByteArray? = null): String {
        if (plainText.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        if (ivOverride != null) {
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, ivOverride))
        } else {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        }
        val iv = cipher.iv ?: ByteArray(IV_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
        val ciphertext = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    fun decrypt(key: SecretKey, storedValue: String): String {
        if (storedValue.isEmpty()) return ""
        if (!storedValue.startsWith(PREFIX)) {
            // Legacy plaintext entry; caller will re-encrypt on next persist.
            return storedValue
        }
        return runCatching {
            val payload = Base64.getDecoder().decode(storedValue.removePrefix(PREFIX))
            if (payload.size <= IV_LENGTH_BYTES) error("Ciphertext too short")
            val iv = payload.copyOfRange(0, IV_LENGTH_BYTES)
            val ciphertext = payload.copyOfRange(IV_LENGTH_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }
}

/**
 * Hardware-backed Android Keystore wrapper for encrypting sensitive preferences
 * (SMTP password, API keys, backup secrets) using only platform APIs.
 */
object SecureSecretStore {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "appgo_credentials_v1"

    /**
     * Encrypts [plainText] using the hardware-backed Keystore key.
     * Returns `null` when encryption fails so callers can avoid overwriting an existing valid secret.
     */
    fun encryptOrNull(plainText: String): String? {
        if (plainText.isEmpty()) return ""
        val key = getOrCreateKey() ?: run {
            AppLogger.warn("SecureSecretStore", "Keystore key unavailable; refusing plaintext secret persistence")
            return null
        }
        return runCatching { AesGcmCodec.encrypt(key, plainText) }.getOrElse { err ->
            AppLogger.warn("SecureSecretStore", "Secret encryption failed: ${err.javaClass.simpleName}")
            null
        }
    }

    fun encrypt(plainText: String): String = encryptOrNull(plainText).orEmpty()

    fun decrypt(storedValue: String): String {
        if (storedValue.isEmpty()) return ""
        if (!storedValue.startsWith(AesGcmCodec.PREFIX)) return storedValue
        val key = getOrCreateKey() ?: return ""
        return AesGcmCodec.decrypt(key, storedValue)
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return@runCatching existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        generator.generateKey()
    }.getOrNull()
}
