package com.example.notifylog.util

import com.example.notifylog.data.model.NotificationItem
import java.util.Locale

enum class MessageKind {
    DELETED,
    REACTION,
    REPLY,
    MESSAGE
}

object MessageClassifier {

    private val DIRECTIONAL_MARKS_REGEX = Regex("""[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF]""")

    private val REACTION_PHRASES = listOf(
        "reacted ",
        "reacted with ",
        "liked your message",
        "liked a message",
        "loved your message",
        "loved a message",
        "laughed at your message",
        "laughed at a message",
        "emphasized a message",
        "questioned a message",
        "disliked a message"
    )

    private val EMOJI_TO_QUOTE_REGEX = Regex("""^.{1,8}\s+to\s+[“"].+[”"]$""")

    private val REPLY_PHRASES = listOf(
        "replied to ",
        "replied:",
        "in reply to ",
        "replying to ",
        "quoted "
    )

    fun classify(item: NotificationItem): MessageKind {
        return classify(item.text, item.subText, item.isDeletedMessage)
    }

    fun classify(text: String, subText: String? = null, isDeleted: Boolean = false): MessageKind {
        if (isDeleted) return MessageKind.DELETED

        val cleaned = text.replace(DIRECTIONAL_MARKS_REGEX, "").trim()
        val lower = cleaned.lowercase(Locale.ROOT)

        if (REACTION_PHRASES.any { lower.startsWith(it) || lower.contains(" $it") } ||
            EMOJI_TO_QUOTE_REGEX.matches(cleaned)
        ) {
            return MessageKind.REACTION
        }

        if (REPLY_PHRASES.any { lower.startsWith(it) || lower.contains(" $it") } ||
            cleaned.startsWith("↩") ||
            cleaned.startsWith("↪") ||
            subText?.lowercase(Locale.ROOT)?.contains("reply") == true
        ) {
            return MessageKind.REPLY
        }

        return MessageKind.MESSAGE
    }
}
