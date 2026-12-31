package com.example.notifylog.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun `does not misclassify notification Reply action button in subText as a reply`() {
        assertEquals(
            MessageKind.MESSAGE,
            MessageClassifier.classify(
                text = "Hey, are we meeting today?",
                subText = "Ch: messages • Actions: Mark as read, Reply"
            )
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
    fun `classifies replies and distinguishes reply-to-me with quoted text`() {
        val toQuote = MessageClassifier.extractReplyDetails("Replied to \"Where are you?\": On my way")
        assertTrue(toQuote.isReply)
        assertFalse(toQuote.isReplyToMe)
        assertEquals("Where are you?", toQuote.quotedMessage)
        assertEquals("On my way", toQuote.replyBody)

        val toMe = MessageClassifier.extractReplyDetails("Rahul replied to your message: Yes, 6 PM works!")
        assertTrue(toMe.isReply)
        assertTrue(toMe.isReplyToMe)
    }

    @Test
    fun `extracts URLs cleanly without trailing punctuation`() {
        val links = MessageClassifier.extractLinks("Check https://github.com/snk189/notify_log, and www.google.com.")
        assertEquals(listOf("https://github.com/snk189/notify_log", "www.google.com"), links)
        assertTrue(MessageClassifier.hasLinks("Visit https://example.com"))
        assertFalse(MessageClassifier.hasLinks("No links here"))
    }
}
