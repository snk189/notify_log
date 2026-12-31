package com.example.notifylog.util

import com.example.notifylog.data.model.NotificationItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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

    @Test
    fun `buildRecoveryQueue keeps deleted items for 24h and purges after 24h`() {
        val msg1 = NotificationItem(1, "com.whatsapp", "WhatsApp", "Alice", "Msg 1", timestamp = 1000L)
        val msg2 = NotificationItem(2, "com.whatsapp", "WhatsApp", "Bob", "Msg 2", timestamp = 2000L)
        val prev = BackupPayload(exportedAt = 5000L, notifications = listOf(msg1, msg2), trackedApps = emptyList())

        // Bob's message was deleted at t = 10_000L
        val afterDelete = EncryptedBackupManager.buildRecoveryQueue(prev, listOf(msg1), nowMs = 10_000L)
        assertEquals(1, afterDelete.size)
        assertEquals("Msg 2", afterDelete[0].item.text)

        val prevWithRecovery = BackupPayload(
            exportedAt = 10_000L,
            notifications = listOf(msg1),
            trackedApps = emptyList(),
            recoveryItems = afterDelete
        )

        // 12 hours later -> still retained for recovery
        val at12h = EncryptedBackupManager.buildRecoveryQueue(
            prevWithRecovery,
            listOf(msg1),
            nowMs = 10_000L + 12L * 3_600_000L
        )
        assertEquals(1, at12h.size)

        // 25 hours later -> purged from backup
        val at25h = EncryptedBackupManager.buildRecoveryQueue(
            prevWithRecovery,
            listOf(msg1),
            nowMs = 10_000L + 25L * 3_600_000L
        )
        assertEquals(0, at25h.size)
    }
}
