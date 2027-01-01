package com.mathamorim.hidratese.cloud

import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Per-user AES-256-GCM encryption helper supporting Crypto-Shredding.
 *
 * Each authenticated user gets a random 256-bit Data Encryption Key (DEK) stored
 * separately from their encrypted profile/records. Deleting the user's DEK on account
 * deletion makes any historical backups of encrypted documents mathematically unrecoverable.
 */
object UserCryptoManager {

    private const val ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_SIZE_BITS = 256
    private const val IV_SIZE_BYTES = 12
    private const val TAG_SIZE_BITS = 128

    private val secureRandom = SecureRandom()

    data class EncryptedPayload(
        val ciphertextBase64: String,
        val ivBase64: String
    )

    fun generateUserDekBase64(): String {
        val keyGenerator = KeyGenerator.getInstance(ALGORITHM)
        keyGenerator.init(KEY_SIZE_BITS, secureRandom)
        val secretKey: SecretKey = keyGenerator.generateKey()
        return Base64.getEncoder().encodeToString(secretKey.encoded)
    }

    fun generatePublicUuid(): String = UUID.randomUUID().toString()

    fun generateRecordUuid(): String = UUID.randomUUID().toString()

    fun encrypt(plaintext: String, dekBase64: String): EncryptedPayload {
        val keyBytes = Base64.getDecoder().decode(dekBase64)
        require(keyBytes.size == KEY_SIZE_BITS / 8) { "Invalid AES-256 key length" }

        val iv = ByteArray(IV_SIZE_BYTES)
        secureRandom.nextBytes(iv)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(keyBytes, ALGORITHM)
        val gcmSpec = GCMParameterSpec(TAG_SIZE_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec)

        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertextBase64 = Base64.getEncoder().encodeToString(cipherBytes),
            ivBase64 = Base64.getEncoder().encodeToString(iv)
        )
    }

    fun decrypt(payload: EncryptedPayload, dekBase64: String): String {
        val keyBytes = Base64.getDecoder().decode(dekBase64)
        require(keyBytes.size == KEY_SIZE_BITS / 8) { "Invalid AES-256 key length" }

        val iv = Base64.getDecoder().decode(payload.ivBase64)
        val cipherBytes = Base64.getDecoder().decode(payload.ciphertextBase64)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(keyBytes, ALGORITHM)
        val gcmSpec = GCMParameterSpec(TAG_SIZE_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec)

        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8)
    }
}
