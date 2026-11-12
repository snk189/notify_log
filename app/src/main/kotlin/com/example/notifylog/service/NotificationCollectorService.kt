package com.example.notifylog.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.prefs.AppPreferences
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.AppIconUtils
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
        private const val DEDUPLICATION_WINDOW_MS = 3500L
        private val recentNotificationTimestamps = ConcurrentHashMap<String, Long>()

        private val IGNORED_PHRASES = setOf(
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
            "ongoing video call"
        )

        private val DELETED_MESSAGE_PHRASES = setOf(
            "this message was deleted",
            "this message was deleted by the sender",
            "this message was deleted by",
            "message was deleted"
        )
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
        val title = rawTitle.trim()

        val rawBigText = extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString()
        val rawNormalText = extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString()
        val charSequenceArray = extras.getCharSequenceArray(NotificationCompat.EXTRA_TEXT_LINES)
        val textLines = charSequenceArray?.joinToString("\n") { it.toString() }

        val text = when {
            !rawBigText.isNullOrBlank() -> rawBigText.trim()
            !rawNormalText.isNullOrBlank() -> rawNormalText.trim()
            !textLines.isNullOrBlank() -> textLines.trim()
            else -> ""
        }

        val subText = extras.getCharSequence(NotificationCompat.EXTRA_SUB_TEXT)?.toString()?.trim()
        val lowerText = text.lowercase(Locale.ROOT)

        // Flag deleted-for-everyone messages instead of losing original message
        if (DELETED_MESSAGE_PHRASES.any { lowerText.contains(it) }) {
            serviceScope.launch {
                try {
                    repository.markMessageDeleted(packageName, title)
                    Log.d(TAG, "Flagged deleted message for $packageName / $title")
                } catch (e: Exception) {
                    Log.e(TAG, "Error flagging deleted message", e)
                }
            }
            return
        }

        if (IGNORED_PHRASES.any { lowerText.contains(it) }) {
            return
        }

        val extracted = MediaExtractor.extractFromNotification(
            context = applicationContext,
            notification = notification,
            packageName = packageName,
            text = text
        )

        if (title.isBlank() && text.isBlank() && extracted.mediaUri == null) {
            return
        }

        val isGroup = extras.getBoolean(NotificationCompat.EXTRA_IS_GROUP_CONVERSATION, false)
        val conversationTitle = extras.getCharSequence(NotificationCompat.EXTRA_CONVERSATION_TITLE)?.toString()
        val postTime = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis()

        val deduplicationKey = "$packageName|$title|$text|${extracted.mediaType ?: ""}"
        val currentTime = System.currentTimeMillis()
        val lastSeen = recentNotificationTimestamps[deduplicationKey]

        if (lastSeen != null && (currentTime - lastSeen) < DEDUPLICATION_WINDOW_MS) {
            return
        }
        recentNotificationTimestamps[deduplicationKey] = currentTime

        if (recentNotificationTimestamps.size > 200) {
            val cutoff = currentTime - 30_000L
            recentNotificationTimestamps.entries.removeIf { it.value < cutoff }
        }

        serviceScope.launch {
            try {
                if (repository.isAppTracked(packageName)) {
                    val appName = AppIconUtils.getAppName(applicationContext, packageName)
                    val effectiveTitle = if (title.isBlank()) appName else title

                    var autoSaved = false
                    if (extracted.mediaUri != null && prefs.isAutoSaveMediaEnabled) {
                        autoSaved = MediaStorageUtils.saveFileToDevice(
                            context = applicationContext,
                            filePath = extracted.mediaUri,
                            mediaType = extracted.mediaType,
                            mimeType = extracted.mediaMimeType,
                            customName = extracted.mediaName,
                            showToast = false
                        )
                    }

                    val item = NotificationItem(
                        id = 0L,
                        packageName = packageName,
                        appName = appName,
                        title = effectiveTitle,
                        text = text,
                        subText = subText,
                        timestamp = postTime,
                        postTime = postTime,
                        isGroup = isGroup,
                        groupTitle = conversationTitle,
                        notificationKey = sbn.key,
                        mediaUri = extracted.mediaUri,
                        mediaType = extracted.mediaType,
                        mediaMimeType = extracted.mediaMimeType,
                        mediaName = extracted.mediaName,
                        mediaMeta = extracted.mediaMeta,
                        isDeletedMessage = false,
                        isBookmarked = false,
                        isSavedToDevice = autoSaved
                    )

                    repository.saveNotification(item)
                    Log.d(
                        TAG,
                        "Saved: $appName | $effectiveTitle | type=${extracted.mediaType} | uri=${extracted.mediaUri}"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving notification", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
