package com.example.notifylog.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.AEADBadTagException

class EncryptedBackupManagerTest {

    @Test
    fun `encryptBytes and decryptBytes roundtrip with default and custom passphrases`() {
        val sample = """{"version":1,"notifications":[{"id":1,"title":"Alice","text":"Secret message"}]}"""
            .toByteArray(Charsets.UTF_8)

        val encryptedDefault = EncryptedBackupManager.encryptBytes(sample, "")
        val decryptedDefault = EncryptedBackupManager.decryptBytes(encryptedDefault, "")
        assertArrayEquals(sample, decryptedDefault)

        val encryptedCustom = EncryptedBackupManager.encryptBytes(sample, "my-strong-passphrase")
        val decryptedCustom = EncryptedBackupManager.decryptBytes(encryptedCustom, "my-strong-passphrase")
        assertArrayEquals(sample, decryptedCustom)
    }

    @Test
    fun `decryptBytes rejects wrong passphrase via AES-GCM tag`() {
        val sample = "Sensitive notification log payload".toByteArray(Charsets.UTF_8)
        val encrypted = EncryptedBackupManager.encryptBytes(sample, "correct-password")

        assertThrows(AEADBadTagException::class.java) {
            EncryptedBackupManager.decryptBytes(encrypted, "wrong-password")
        }
    }
}
