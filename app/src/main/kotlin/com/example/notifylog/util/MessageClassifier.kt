package com.example.notifylog.util

import com.example.notifylog.data.model.NotificationItem
import java.util.Locale

enum class MessageKind {
    DELETED,
    REACTION,
    REPLY,
    MESSAGE
}

data class ReplyDetails(
    val isReply: Boolean = false,
    val isReplyToMe: Boolean = false,
    val quotedMessage: String? = null,
    val replyBody: String = ""
)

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
        "reply to ",
        "replied:",
        "in reply to ",
        "replying to ",
        "quoted "
    )

    private val REPLY_TO_ME_PHRASES = listOf(
        "replied to you",
        "replied to your",
        "in reply to you",
        "in reply to your",
        "replying to you",
        "replying to your",
        "quoted you",
        "quoted your"
    )

    private val QUOTED_REPLY_REGEX = Regex(
        """(?:replied to|in reply to|replying to|quoted)\s+(?:you|your message|[“"]([^”"]+)[”"])\s*(?::|\n|-)?\s*(.*)$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val QUOTED_REACTION_REGEX = Regex(
        """(?:reacted(?:\s+with)?\s+.+?\s+to|to)\s+[“"]([^”"]+)[”"]""",
        RegexOption.IGNORE_CASE
    )

    private val URL_REGEX = Regex(
        """((?:https?://|www\.)[^\s<>()\[\]{}"']+)""",
        RegexOption.IGNORE_CASE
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

        if (REPLY_PHRASES.any { lower.startsWith(it) || lower.contains(" $it") || lower.contains("\n$it") } ||
            cleaned.contains("↩") ||
            cleaned.contains("↪")
        ) {
            return MessageKind.REPLY
        }

        return MessageKind.MESSAGE
    }

    fun extractReplyDetails(text: String, subText: String? = null): ReplyDetails {
        val cleaned = text.replace(DIRECTIONAL_MARKS_REGEX, "").trim()
        val lower = cleaned.lowercase(Locale.ROOT)
        val kind = classify(cleaned, subText, isDeleted = false)

        if (kind == MessageKind.REACTION) {
            val quote = QUOTED_REACTION_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            return ReplyDetails(
                isReply = false,
                isReplyToMe = lower.contains("your message") || lower.contains("to you"),
                quotedMessage = quote,
                replyBody = cleaned
            )
        }

        if (kind != MessageKind.REPLY) {
            return ReplyDetails(isReply = false, replyBody = cleaned)
        }

        val isToMe = REPLY_TO_ME_PHRASES.any { lower.contains(it) }
        val match = QUOTED_REPLY_REGEX.find(cleaned)
        val quoted = match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        val body = match?.groupValues?.getOrNull(2)?.trim()?.takeIf { it.isNotBlank() } ?: cleaned

        return ReplyDetails(
            isReply = true,
            isReplyToMe = isToMe,
            quotedMessage = quoted,
            replyBody = body
        )
    }

    fun extractLinks(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return URL_REGEX.findAll(text)
            .map { it.groupValues[1].trimEnd('.', ',', ';', '!', '?', ')') }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    fun hasLinks(text: String): Boolean = extractLinks(text).isNotEmpty()
}
