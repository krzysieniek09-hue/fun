package com.testradar.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class ApiKeyCipherTest {

    private fun testKey(): SecretKey {
        return KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }

    @Test
    fun `encrypt and decrypt round trips Gemini API key with random IVs`() {
        val key = testKey()
        val secret = "AIzaSyTestExampleKey1234567890"

        val enc1 = ApiKeyCipher.encryptWithKey(secret, key)
        val enc2 = ApiKeyCipher.encryptWithKey(secret, key)

        assertTrue(ApiKeyCipher.isEncrypted(enc1))
        assertFalse(enc1.contains(secret))
        assertNotEquals("Each encryption must use a fresh random IV", enc1, enc2)
        assertEquals(secret, ApiKeyCipher.decryptWithKey(enc1, key))
        assertEquals(secret, ApiKeyCipher.decryptWithKey(enc2, key))
    }

    @Test
    fun `legacy plaintext values pass through decryptWithKey for transparent migration`() {
        val key = testKey()
        val legacy = "AIzaSyLegacyPlaintextKey"
        assertFalse(ApiKeyCipher.isEncrypted(legacy))
        assertEquals(legacy, ApiKeyCipher.decryptWithKey(legacy, key))
    }

    @Test
    fun `blank input encrypts and decrypts to empty string`() {
        val key = testKey()
        assertEquals("", ApiKeyCipher.encryptWithKey("   ", key))
        assertEquals("", ApiKeyCipher.decryptWithKey("", key))
    }

    @Test(expected = AEADBadTagException::class)
    fun `tampered ciphertext is rejected by GCM authentication tag`() {
        val key = testKey()
        val encrypted = ApiKeyCipher.encryptWithKey("AIzaSySecretKey", key)
        val flipped = encrypted.dropLast(2) + if (encrypted.endsWith("AA")) "BB" else "AA"
        ApiKeyCipher.decryptWithKey(flipped, key)
    }
}
