package com.testradar.app.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed AES-256-GCM cipher backed by Android Keystore for protecting
 * the user's Gemini API key at rest in Preferences DataStore.
 *
 * Ciphertext wire format: `enc:v1:<base64(12-byte-iv)>:<base64(ciphertext+tag)>`
 * Unprefixed values are treated as legacy plaintext keys so existing installs
 * migrate transparently without forcing the user to re-paste their key.
 */
object ApiKeyCipher {

    private const val TAG = "ApiKeyCipher"
    internal const val PREFIX = "enc:v1:"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "testradar_gemini_api_key_aes256_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    fun isEncrypted(storedValue: String): Boolean = storedValue.startsWith(PREFIX)

    /**
     * Encrypts [plainText] using the Android Keystore AES-256-GCM key.
     * Returns `""` for blank input, or `null` if Android Keystore fails
     * (never silently falls back to storing unencrypted plaintext).
     */
    @Synchronized
    fun encryptOrNull(plainText: String): String? {
        val trimmed = plainText.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            val key = getOrCreateKeystoreKey()
            encryptWithKey(trimmed, key)
        } catch (e: KeyPermanentlyInvalidatedException) {
            Log.w(TAG, "Keystore key invalidated; regenerating key alias", e)
            runCatching {
                deleteKeystoreKey()
                encryptWithKey(trimmed, getOrCreateKeystoreKey())
            }.onFailure {
                Log.e(TAG, "Failed to re-encrypt after key regeneration", it)
            }.getOrNull()
        } catch (t: Throwable) {
            Log.e(TAG, "Keystore encryption failed; refusing plaintext fallback", t)
            null
        }
    }

    @Synchronized
    fun decrypt(storedValue: String): String {
        if (storedValue.isBlank()) return ""
        if (!isEncrypted(storedValue)) {
            return storedValue.trim()
        }
        return runCatching {
            val key = getExistingKeystoreKey() ?: return ""
            decryptWithKey(storedValue, key)
        }.onFailure {
            Log.e(TAG, "Keystore decryption failed", it)
        }.getOrDefault("")
    }

    internal fun encryptWithKey(plainText: String, key: SecretKey): String {
        val trimmed = plainText.trim()
        if (trimmed.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return "$PREFIX${enc.encodeToString(iv)}:${enc.encodeToString(cipherBytes)}"
    }

    internal fun decryptWithKey(storedValue: String, key: SecretKey): String {
        if (storedValue.isBlank()) return ""
        if (!isEncrypted(storedValue)) return storedValue.trim()
        val payload = storedValue.removePrefix(PREFIX)
        val sep = payload.indexOf(':')
        if (sep <= 0 || sep >= payload.lastIndex) return ""
        val dec = Base64.getDecoder()
        val iv = dec.decode(payload.substring(0, sep))
        val cipherBytes = dec.decode(payload.substring(sep + 1))
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8).trim()
    }

    @Synchronized
    private fun getExistingKeystoreKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    @Synchronized
    private fun deleteKeystoreKey() {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (ks.containsAlias(KEY_ALIAS)) {
            ks.deleteEntry(KEY_ALIAS)
        }
    }

    @Synchronized
    private fun getOrCreateKeystoreKey(): SecretKey {
        getExistingKeystoreKey()?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}
