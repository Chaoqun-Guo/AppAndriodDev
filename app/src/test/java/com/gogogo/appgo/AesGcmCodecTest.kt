package com.gogogo.appgo

import com.gogogo.appgo.data.AesGcmCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator

class AesGcmCodecTest {

    private fun generateKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun encryptAndDecrypt_roundTripsWithUniqueIv() {
        val key = generateKey()
        val secret = "p@ssw0rd_户外安全_2026!"
        val enc1 = AesGcmCodec.encrypt(key, secret)
        val enc2 = AesGcmCodec.encrypt(key, secret)

        assertTrue(enc1.startsWith(AesGcmCodec.PREFIX))
        assertNotEquals(enc1, enc2)
        assertEquals(secret, AesGcmCodec.decrypt(key, enc1))
        assertEquals(secret, AesGcmCodec.decrypt(key, enc2))
    }

    @Test
    fun decrypt_handlesLegacyPlaintextAndEmptyAndWrongKey() {
        val key1 = generateKey()
        val key2 = generateKey()

        assertEquals("", AesGcmCodec.decrypt(key1, ""))
        assertEquals("legacy_plain_secret", AesGcmCodec.decrypt(key1, "legacy_plain_secret"))

        val encrypted = AesGcmCodec.encrypt(key1, "top-secret")
        assertEquals("", AesGcmCodec.decrypt(key2, encrypted))
    }
}
