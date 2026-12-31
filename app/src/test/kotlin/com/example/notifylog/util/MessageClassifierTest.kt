package com.example.notifylog.util

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageClassifierTest {

    @Test
    fun `classifies deleted messages with highest priority`() {
        assertEquals(
            MessageKind.DELETED,
            MessageClassifier.classify("Reacted ❤️ to \"hello\"", isDeleted = true)
        )
    }

    @Test
    fun `classifies WhatsApp and social reactions`() {
        assertEquals(
            MessageKind.REACTION,
            MessageClassifier.classify("Reacted ❤️ to \"See you at 5\"")
        )
        assertEquals(
            MessageKind.REACTION,
            MessageClassifier.classify("Alice reacted 😂 to your message")
        )
        assertEquals(
            MessageKind.REACTION,
            MessageClassifier.classify("👍 to \"Sounds good\"")
        )
        assertEquals(
            MessageKind.REACTION,
            MessageClassifier.classify("Liked a message")
        )
    }

    @Test
    fun `classifies replies`() {
        assertEquals(
            MessageKind.REPLY,
            MessageClassifier.classify("Replied to \"Where are you?\": On my way")
        )
        assertEquals(
            MessageKind.REPLY,
            MessageClassifier.classify("Rahul replied to your message")
        )
        assertEquals(
            MessageKind.REPLY,
            MessageClassifier.classify("↩ On my way")
        )
    }

    @Test
    fun `classifies normal messages`() {
        assertEquals(
            MessageKind.MESSAGE,
            MessageClassifier.classify("Hey, are we still on for today?")
        )
    }
}
