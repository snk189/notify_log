package com.example.notifylog.service

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.AppIconUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class NotificationCollectorService : NotificationListenerService() {

    private lateinit var repository: NotificationRepository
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
            "this message was deleted by"
        )
    }

    override fun onCreate() {
        super.onCreate()
        repository = NotificationRepository.getInstance(applicationContext)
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

        // Check if this is a "This message was deleted" notification from WhatsApp / Telegram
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

        // Extract media thumbnail if present
        var mediaUri: String? = null
        var mediaType: String? = null

        try {
            var extractedBitmap: Bitmap? = null

            // 1. Check EXTRA_PICTURE (BigPictureStyle)
            if (extras.containsKey(NotificationCompat.EXTRA_PICTURE)) {
                val pic = extras.get(NotificationCompat.EXTRA_PICTURE)
                if (pic is Bitmap) {
                    extractedBitmap = pic
                    mediaType = "image"
                }
            }

            // 2. Check EXTRA_LARGE_ICON if no picture yet
            if (extractedBitmap == null && extras.containsKey(NotificationCompat.EXTRA_LARGE_ICON)) {
                val largeIcon = extras.get(NotificationCompat.EXTRA_LARGE_ICON)
                if (largeIcon is Bitmap) {
                    extractedBitmap = largeIcon
                    mediaType = "thumbnail"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && largeIcon is Icon) {
                    val drawable = largeIcon.loadDrawable(applicationContext)
                    if (drawable is BitmapDrawable) {
                        extractedBitmap = drawable.bitmap
                        mediaType = "thumbnail"
                    }
                }
            }

            if (extractedBitmap != null) {
                mediaUri = AppIconUtils.saveMediaBitmap(applicationContext, extractedBitmap, prefix = packageName)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting notification media", e)
        }

        if (title.isBlank() && text.isBlank() && mediaUri == null) {
            return
        }

        if (IGNORED_PHRASES.any { lowerText.contains(it) }) {
            return
        }

        val isGroup = extras.getBoolean(NotificationCompat.EXTRA_IS_GROUP_CONVERSATION, false)
        val conversationTitle = extras.getCharSequence(NotificationCompat.EXTRA_CONVERSATION_TITLE)?.toString()
        val postTime = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis()

        val deduplicationKey = "$packageName|$title|$text"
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
                        mediaUri = mediaUri,
                        mediaType = mediaType,
                        isDeletedMessage = false
                    )

                    repository.saveNotification(item)
                    Log.d(TAG, "Saved notification from $appName ($packageName): $title - $text (media: $mediaUri)")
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
