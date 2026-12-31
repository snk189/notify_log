package com.example.notifylog.service

import android.app.Notification
import android.app.Person
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.prefs.AppPreferences
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.AppIconUtils
import com.example.notifylog.util.ContactTrustUtils
import com.example.notifylog.util.EncryptedBackupManager
import com.example.notifylog.util.ExtractedMedia
import com.example.notifylog.util.MediaExtractor
import com.example.notifylog.util.MediaStorageUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class NotificationCollectorService : NotificationListenerService() {

    private lateinit var repository: NotificationRepository
    private lateinit var prefs: AppPreferences
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "NotifyCollector"
        private const val MEMORY_DEDUP_WINDOW_MS = 3000L
        private val recentKeys = ConcurrentHashMap<String, Long>()

        private val DIRECTIONAL_MARKS_REGEX = Regex("""[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF]""")
        private val MESSAGE_COUNT_SUFFIX_REGEX = Regex("""\s*\(\d+\s+(?:unread\s+)?messages?\)$""", RegexOption.IGNORE_CASE)
        private val AGGREGATE_SUMMARY_REGEX = Regex("""^\d+\s+(?:new\s+)?messages?(?:\s+from\s+\d+\s+chats?)?$""", RegexOption.IGNORE_CASE)

        private val ONGOING_NOISE_PHRASES = setOf(
            "whatsapp web is currently active",
            "whatsapp web is active",
            "searching for new messages",
            "checking for new messages",
            "backup in progress",
            "backups in progress",
            "chat backup",
            "syncing messages",
            "running in the background",
            "incoming call",
            "ongoing voice call",
            "ongoing video call",
            "downloading document",
            "downloading media",
            "downloading video",
            "downloading photo",
            "sending document",
            "sending media"
        )

        private val DELETED_MESSAGE_PHRASES = setOf(
            "this message was deleted",
            "this message was deleted by the sender",
            "this message was deleted by",
            "message was deleted",
            "you deleted this message",
            "deleted a message",
            "unsent a message",
            "this message was removed"
        )

        fun stripDirectionalMarks(raw: String): String {
            return raw.replace(DIRECTIONAL_MARKS_REGEX, "").trim()
        }

        fun normalizeChatTitle(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            return stripDirectionalMarks(raw)
                .replace(MESSAGE_COUNT_SUFFIX_REGEX, "")
                .trim()
        }

        fun isDeletedMessageText(raw: String): Boolean {
            if (raw.isBlank()) return false
            val cleaned = stripDirectionalMarks(raw)
                .removePrefix("🚫")
                .trim()
                .lowercase(Locale.ROOT)
            return DELETED_MESSAGE_PHRASES.any { cleaned.contains(it) }
        }

        fun isAggregateSummaryText(raw: String): Boolean {
            val cleaned = stripDirectionalMarks(raw)
            return AGGREGATE_SUMMARY_REGEX.matches(cleaned)
        }

        fun splitSenderAndBody(text: String): Pair<String?, String> {
            val idx = text.indexOf(':')
            if (idx in 1..40) {
                val possibleSender = text.substring(0, idx).trim()
                val body = text.substring(idx + 1).trim()
                if (possibleSender.isNotBlank() && body.isNotBlank() && !possibleSender.contains('\n')) {
                    return possibleSender to body
                }
            }
            return null to text
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = NotificationRepository.getInstance(applicationContext)
        prefs = AppPreferences.getInstance(applicationContext)
        Log.d(TAG, "NotificationCollectorService created")
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "NotificationCollectorService listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.d(TAG, "NotificationCollectorService listener disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val packageName = sbn.packageName ?: return
        if (packageName == applicationContext.packageName) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        val rawTitle = extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString()
            ?: extras.getCharSequence(NotificationCompat.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: ""
        val cleanTitle = normalizeChatTitle(rawTitle)

        val rawConvTitle = extras.getCharSequence(NotificationCompat.EXTRA_CONVERSATION_TITLE)?.toString()
        val cleanConvTitle = normalizeChatTitle(rawConvTitle).ifBlank { null }

        val rawBigText = extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString()
        val rawNormalText = extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString()
        val charSequenceLines = extras.getCharSequenceArray(NotificationCompat.EXTRA_TEXT_LINES)
            ?.map { stripDirectionalMarks(it.toString()) }
            ?.filter { it.isNotBlank() }
            ?: emptyList()

        val fallbackText = when {
            !rawBigText.isNullOrBlank() -> stripDirectionalMarks(rawBigText)
            !rawNormalText.isNullOrBlank() -> stripDirectionalMarks(rawNormalText)
            charSequenceLines.isNotEmpty() -> charSequenceLines.joinToString("\n")
            else -> ""
        }

        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isProgress = extras.containsKey(Notification.EXTRA_PROGRESS) || extras.containsKey(Notification.EXTRA_PROGRESS_MAX)
        val lowerFallback = fallbackText.lowercase(Locale.ROOT)
        if ((isOngoing || isProgress) && ONGOING_NOISE_PHRASES.any { lowerFallback.contains(it) }) {
            return
        }
        // Skip silent media transport controls if there is no text content
        if (isOngoing && notification.category == Notification.CATEGORY_TRANSPORT) {
            return
        }

        val deepSubText = buildDeepMetadataSubText(sbn, notification, extras)
        val isGroup = extras.getBoolean(NotificationCompat.EXTRA_IS_GROUP_CONVERSATION, false) || cleanConvTitle != null
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val sbnPostTime = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis()

        // Build list of individual message entries (deep MessagingStyle unwrapping -> InboxStyle lines -> single fallback)
        val pendingEntries = mutableListOf<ParsedEntry>()

        val historicBundles = MediaExtractor.getParcelableArrayCompat(extras, NotificationCompat.EXTRA_HISTORIC_MESSAGES)
            ?.mapNotNull { it as? Bundle } ?: emptyList()
        val currentBundles = MediaExtractor.getParcelableArrayCompat(extras, NotificationCompat.EXTRA_MESSAGES)
            ?.mapNotNull { it as? Bundle } ?: emptyList()
        val allMessageBundles = if (currentBundles.isNotEmpty()) currentBundles else historicBundles

        if (allMessageBundles.isNotEmpty()) {
            val totalCount = allMessageBundles.size
            allMessageBundles.forEachIndexed { index, bundle ->
                val rawMsgText = bundle.getCharSequence("text")?.toString().orEmpty()
                val msgText = stripDirectionalMarks(rawMsgText)
                val msgTime = bundle.getLong("time", 0L).takeIf { it > 0L } ?: sbnPostTime
                val (msgSenderRaw, msgPersonUri) = extractSenderFromBundle(bundle)
                val msgSender = msgSenderRaw?.let { normalizeChatTitle(it) }

                val (inlineSender, bodyWithoutSender) = splitSenderAndBody(msgText)
                val resolvedSender = msgSender?.takeIf { it.isNotBlank() } ?: inlineSender
                val resolvedText = if (msgSender.isNullOrBlank() && inlineSender != null) bodyWithoutSender else msgText

                val displayTitle = when {
                    !cleanConvTitle.isNullOrBlank() && !resolvedSender.isNullOrBlank() &&
                        !resolvedSender.equals(cleanConvTitle, ignoreCase = true) ->
                        "$cleanConvTitle • $resolvedSender"
                    !cleanConvTitle.isNullOrBlank() -> cleanConvTitle
                    !resolvedSender.isNullOrBlank() -> resolvedSender
                    cleanTitle.isNotBlank() -> cleanTitle
                    else -> packageName
                }

                val isTrustedSender = ContactTrustUtils.isSenderTrustedForMedia(
                    context = applicationContext,
                    title = displayTitle,
                    senderHint = resolvedSender,
                    isGroup = isGroup,
                    personUri = msgPersonUri
                )

                var extracted = if (isTrustedSender) {
                    var bundleMedia = MediaExtractor.extractFromMessageBundle(
                        context = applicationContext,
                        bundle = bundle,
                        packageName = packageName,
                        messageText = resolvedText
                    )
                    if (bundleMedia.mediaUri == null && index == totalCount - 1) {
                        val pic = MediaExtractor.extractFromNotification(
                            context = applicationContext,
                            notification = notification,
                            packageName = packageName,
                            text = resolvedText
                        )
                        if (pic.mediaUri != null) {
                            bundleMedia = pic
                        }
                    }
                    bundleMedia
                } else {
                    MediaExtractor.parseMediaHintFromText(resolvedText)
                }

                if (msgText.isNotBlank() || extracted.mediaUri != null) {
                    pendingEntries.add(
                        ParsedEntry(
                            title = displayTitle,
                            text = resolvedText.ifBlank { msgText },
                            senderHint = resolvedSender,
                            groupTitle = cleanConvTitle,
                            personUri = msgPersonUri,
                            isTrustedForMedia = isTrustedSender,
                            timestamp = msgTime,
                            isGroup = isGroup,
                            isDeleted = isDeletedMessageText(msgText),
                            media = extracted
                        )
                    )
                }
            }
        } else if (isGroupSummary && charSequenceLines.isNotEmpty()) {
            // Unwrap individual summary lines (e.g., "Rahul: Hi" or "Alice @ Family: Hi")
            charSequenceLines.forEachIndexed { idx, line ->
                if (!isAggregateSummaryText(line)) {
                    val (lineSenderRaw, lineBody) = splitSenderAndBody(line)
                    val atParts = lineSenderRaw?.split(" @ ", limit = 2)
                    val resolvedSender = if (atParts != null && atParts.size == 2) atParts[0].trim() else lineSenderRaw
                    val resolvedGroup = if (atParts != null && atParts.size == 2) atParts[1].trim() else cleanConvTitle

                    val entryTitle = when {
                        !resolvedGroup.isNullOrBlank() && !resolvedSender.isNullOrBlank() &&
                            !resolvedSender.equals(resolvedGroup, ignoreCase = true) ->
                            "$resolvedGroup • $resolvedSender"
                        !resolvedGroup.isNullOrBlank() -> resolvedGroup
                        !resolvedSender.isNullOrBlank() -> resolvedSender
                        cleanTitle.isNotBlank() -> cleanTitle
                        else -> packageName
                    }
                    val isTrustedSender = ContactTrustUtils.isSenderTrustedForMedia(
                        context = applicationContext,
                        title = entryTitle,
                        senderHint = resolvedSender,
                        isGroup = isGroup || (atParts?.size == 2)
                    )
                    val extracted = MediaExtractor.parseMediaHintFromText(lineBody)
                    pendingEntries.add(
                        ParsedEntry(
                            title = entryTitle,
                            text = lineBody,
                            senderHint = resolvedSender,
                            groupTitle = resolvedGroup,
                            personUri = null,
                            isTrustedForMedia = isTrustedSender,
                            timestamp = sbnPostTime + idx,
                            isGroup = isGroup || (atParts?.size == 2),
                            isDeleted = isDeletedMessageText(lineBody),
                            media = extracted
                        )
                    )
                }
            }
        } else {
            // Single notification (BigTextStyle, BigPictureStyle, InboxStyle non-summary, or Standard)
            if (isGroupSummary && isAggregateSummaryText(fallbackText)) {
                return
            }
            val (inlineSender, cleanBody) = if (isGroup) splitSenderAndBody(fallbackText) else (null to fallbackText)
            val displayTitle = when {
                !cleanConvTitle.isNullOrBlank() && inlineSender != null &&
                    !inlineSender.equals(cleanConvTitle, ignoreCase = true) ->
                    "$cleanConvTitle • $inlineSender"
                !cleanConvTitle.isNullOrBlank() -> cleanConvTitle
                cleanTitle.isNotBlank() -> cleanTitle
                else -> ""
            }
            val isTrustedSender = ContactTrustUtils.isSenderTrustedForMedia(
                context = applicationContext,
                title = displayTitle,
                senderHint = inlineSender,
                isGroup = isGroup
            )
            val extracted = if (isTrustedSender) {
                MediaExtractor.extractFromNotification(
                    context = applicationContext,
                    notification = notification,
                    packageName = packageName,
                    text = fallbackText
                )
            } else {
                MediaExtractor.parseMediaHintFromText(fallbackText)
            }
            if (displayTitle.isNotBlank() || fallbackText.isNotBlank() || extracted.mediaUri != null) {
                pendingEntries.add(
                    ParsedEntry(
                        title = displayTitle,
                        text = if (inlineSender != null && cleanBody.isNotBlank()) cleanBody else fallbackText,
                        senderHint = inlineSender,
                        groupTitle = cleanConvTitle,
                        personUri = null,
                        isTrustedForMedia = isTrustedSender,
                        timestamp = sbnPostTime,
                        isGroup = isGroup,
                        isDeleted = isDeletedMessageText(fallbackText),
                        media = extracted
                    )
                )
            }
        }

        if (pendingEntries.isEmpty()) return

        serviceScope.launch {
            try {
                if (!repository.isAppTracked(packageName)) return@launch
                val appName = AppIconUtils.getAppName(applicationContext, packageName)

                for (entry in pendingEntries) {
                    val effectiveTitle = entry.title.ifBlank { appName }
                    if (entry.isDeleted) {
                        val delDedup = "DEL|$packageName|$effectiveTitle|${entry.timestamp / 2000L}"
                        if (shouldProcessMemoryDedup(delDedup)) {
                            val fallback = NotificationItem(
                                id = 0L,
                                packageName = packageName,
                                appName = appName,
                                title = effectiveTitle,
                                text = entry.text.ifBlank { "This message was deleted" },
                                subText = deepSubText,
                                timestamp = entry.timestamp,
                                postTime = sbnPostTime,
                                isGroup = entry.isGroup,
                                groupTitle = entry.groupTitle,
                                notificationKey = sbn.key,
                                isDeletedMessage = true
                            )
                            repository.markMessageDeletedOrInsert(
                                fallbackItem = fallback,
                                senderHint = entry.senderHint,
                                groupTitle = entry.groupTitle
                            )
                            Log.d(TAG, "Processed deleted message for $appName / $effectiveTitle")
                        }
                        continue
                    }

                    val memKey = "MSG|$packageName|$effectiveTitle|${entry.text}|${entry.media.mediaUri != null}"
                    if (!shouldProcessMemoryDedup(memKey)) {
                        continue
                    }

                    var autoSaved = false
                    val isRisky = MediaExtractor.isRiskyDocument(
                        entry.media.mediaName,
                        entry.text,
                        entry.media.mediaMimeType
                    )
                    if (entry.isTrustedForMedia && entry.media.mediaUri != null && prefs.isAutoSaveMediaEnabled && !isRisky) {
                        autoSaved = MediaStorageUtils.saveFileToDevice(
                            context = applicationContext,
                            filePath = entry.media.mediaUri,
                            mediaType = entry.media.mediaType,
                            mimeType = entry.media.mediaMimeType,
                            customName = entry.media.mediaName,
                            showToast = false
                        )
                    }

                    val item = NotificationItem(
                        id = 0L,
                        packageName = packageName,
                        appName = appName,
                        title = effectiveTitle,
                        text = entry.text,
                        subText = deepSubText,
                        timestamp = entry.timestamp,
                        postTime = sbnPostTime,
                        isGroup = entry.isGroup,
                        groupTitle = entry.groupTitle,
                        notificationKey = sbn.key,
                        mediaUri = entry.media.mediaUri,
                        mediaType = entry.media.mediaType,
                        mediaMimeType = entry.media.mediaMimeType,
                        mediaName = entry.media.mediaName,
                        mediaMeta = entry.media.mediaMeta,
                        isDeletedMessage = false,
                        isBookmarked = false,
                        isSavedToDevice = autoSaved
                    )

                    val insertedId = repository.saveNotificationIfUnique(
                        item = item,
                        senderHint = entry.senderHint,
                        groupTitle = entry.groupTitle
                    )
                    if (insertedId > 0) {
                        Log.d(TAG, "Captured #$insertedId: $appName | $effectiveTitle | type=${entry.media.mediaType}")
                        if (prefs.isAutoBackupEnabled &&
                            System.currentTimeMillis() - prefs.lastBackupTimestamp > 60_000L
                        ) {
                            EncryptedBackupManager.exportEncryptedBackup(applicationContext)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving notification", e)
            }
        }
    }

    private fun shouldProcessMemoryDedup(key: String): Boolean {
        val now = System.currentTimeMillis()
        val prev = recentKeys[key]
        if (prev != null && (now - prev) < MEMORY_DEDUP_WINDOW_MS) {
            return false
        }
        recentKeys[key] = now
        if (recentKeys.size > 400) {
            val cutoff = now - 60_000L
            recentKeys.entries.removeIf { it.value < cutoff }
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun extractSenderFromBundle(bundle: Bundle): Pair<String?, String?> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                bundle.getParcelable("sender_person", Person::class.java)
            } else {
                bundle.getParcelable("sender_person") as? Person
            }
            if (person != null) {
                val personName = person.name?.toString()?.trim()?.takeIf { it.isNotBlank() }
                val personUri = person.uri?.toString()?.trim()?.takeIf { it.isNotBlank() }
                if (personName != null || personUri != null) {
                    return personName to personUri
                }
            }
        }
        val personBundle = bundle.getBundle("sender_person")
        val bundleName = personBundle?.getCharSequence("name")?.toString()?.trim()?.takeIf { it.isNotBlank() }
        val bundleUri = personBundle?.getString("uri")?.trim()?.takeIf { it.isNotBlank() }
        if (bundleName != null || bundleUri != null) {
            return bundleName to bundleUri
        }

        val sender = bundle.getCharSequence("sender")?.toString()?.trim()?.takeIf { it.isNotBlank() }
        return sender to null
    }

    private fun buildDeepMetadataSubText(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle
    ): String? {
        val parts = mutableListOf<String>()
        extras.getCharSequence(NotificationCompat.EXTRA_SUB_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        extras.getCharSequence(NotificationCompat.EXTRA_INFO_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        extras.getCharSequence(NotificationCompat.EXTRA_SUMMARY_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }?.let { parts.add(it) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification.channelId?.takeIf { it.isNotBlank() }?.let { parts.add("Ch: $it") }
        }
        notification.category?.takeIf { it.isNotBlank() }?.let { parts.add("Cat: $it") }
        val actionNames = notification.actions?.mapNotNull { it.title?.toString()?.trim() }?.filter { it.isNotBlank() }
        if (!actionNames.isNullOrEmpty()) {
            parts.add("Actions: ${actionNames.joinToString(", ")}")
        }
        parts.add("ID:${sbn.id}${sbn.tag?.let { "/$it" } ?: ""}")

        return parts.distinct().joinToString(" • ").ifBlank { null }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private data class ParsedEntry(
        val title: String,
        val text: String,
        val senderHint: String?,
        val groupTitle: String?,
        val personUri: String?,
        val isTrustedForMedia: Boolean,
        val timestamp: Long,
        val isGroup: Boolean,
        val isDeleted: Boolean,
        val media: ExtractedMedia
    )
}
