package com.mathamorim.hidratese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCryptoTest {

    @Test
    fun `encrypt and decrypt roundtrip preserves JSON payload`() {
        val original = """{"user":{"name":"Matheus","dailyGoal":2450},"records":[{"amount":300}]}"""
        val encrypted = BackupManager.encryptPayload(original)
        val decrypted = BackupManager.decryptPayload(encrypted)

        assertEquals(original, decrypted)
    }

    @Test
    fun `decrypt throws IllegalArgumentException on empty or truncated payload`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.decryptPayload(ByteArray(0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.decryptPayload(ByteArray(12))
        }
    }
}
