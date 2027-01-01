package com.mathamorim.hidratese

import com.mathamorim.hidratese.cloud.UserCryptoManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class UserCryptoManagerTest {

    @Test
    fun encryptAndDecrypt_roundTripPreservesUtf8Payload() {
        val dek = UserCryptoManager.generateUserDekBase64()
        val original = """{"name":"Matheus","weight":72.5,"dailyGoal":2500}"""

        val encrypted = UserCryptoManager.encrypt(original, dek)
        assertNotEquals(original, encrypted.ciphertextBase64)
        assertTrue(encrypted.ivBase64.isNotBlank())

        val decrypted = UserCryptoManager.decrypt(encrypted, dek)
        assertEquals(original, decrypted)
    }

    @Test
    fun encrypt_usesUniqueRandomIvPerCall() {
        val dek = UserCryptoManager.generateUserDekBase64()
        val plaintext = "same payload"

        val first = UserCryptoManager.encrypt(plaintext, dek)
        val second = UserCryptoManager.encrypt(plaintext, dek)

        assertNotEquals(first.ivBase64, second.ivBase64)
        assertNotEquals(first.ciphertextBase64, second.ciphertextBase64)
    }

    @Test
    fun cryptoShredding_differentKeyCannotDecryptPayload() {
        val originalDek = UserCryptoManager.generateUserDekBase64()
        val newDek = UserCryptoManager.generateUserDekBase64()
        val encrypted = UserCryptoManager.encrypt("""{"amount":300,"date":"01/01/2027"}""", originalDek)

        assertThrows(AEADBadTagException::class.java) {
            UserCryptoManager.decrypt(encrypted, newDek)
        }
    }

    @Test
    fun generatedUuids_areDistinct() {
        val first = UserCryptoManager.generatePublicUuid()
        val second = UserCryptoManager.generatePublicUuid()
        assertNotEquals(first, second)
        assertEquals(36, first.length)
    }
}
