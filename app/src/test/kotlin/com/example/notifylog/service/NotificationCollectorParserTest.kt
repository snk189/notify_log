package com.example.notifylog.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationCollectorParserTest {

    @Test
    fun `isDeletedMessageText handles bidi marks and deleted variations`() {
        assertTrue(NotificationCollectorService.isDeletedMessageText("\u200E🚫 This message was deleted"))
        assertTrue(NotificationCollectorService.isDeletedMessageText("This message was deleted by the sender"))
        assertTrue(NotificationCollectorService.isDeletedMessageText("You deleted this message"))
        assertTrue(NotificationCollectorService.isDeletedMessageText("Rahul unsent a message"))
        assertFalse(NotificationCollectorService.isDeletedMessageText("Can we meet at 6 PM?"))
    }

    @Test
    fun `normalizeChatTitle strips unread count suffixes and directional marks`() {
        assertEquals("Family Group", NotificationCollectorService.normalizeChatTitle("\u200EFamily Group (4 messages)"))
        assertEquals("Work Chat", NotificationCollectorService.normalizeChatTitle("Work Chat (12 unread messages)"))
        assertEquals("Alice", NotificationCollectorService.normalizeChatTitle("Alice"))
    }

    @Test
    fun `isAggregateSummaryText detects Android group summary noise`() {
        assertTrue(NotificationCollectorService.isAggregateSummaryText("5 messages from 2 chats"))
        assertTrue(NotificationCollectorService.isAggregateSummaryText("3 new messages"))
        assertFalse(NotificationCollectorService.isAggregateSummaryText("Alice: Hey there"))
    }

    @Test
    fun `splitSenderAndBody splits colon-delimited chat lines safely`() {
        val (sender, body) = NotificationCollectorService.splitSenderAndBody("Rahul: \u200EThis message was deleted")
        assertEquals("Rahul", sender)
        assertEquals("\u200EThis message was deleted", body)

        val (noSender, fullText) = NotificationCollectorService.splitSenderAndBody("Hello everyone without a colon prefix")
        assertNull(noSender)
        assertEquals("Hello everyone without a colon prefix", fullText)
    }
}
