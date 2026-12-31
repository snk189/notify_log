package com.example.notifylog.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.example.notifylog.data.db.AppDbHelper
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.model.TrackedApp
import com.example.notifylog.util.AppIconUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class NotificationRepository private constructor(private val context: Context) {

    private val dbHelper = AppDbHelper.getInstance(context)
    private val writeMutex = Mutex()

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    companion object {
        @Volatile
        private var INSTANCE: NotificationRepository? = null

        fun getInstance(context: Context): NotificationRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NotificationRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun notifyChanged() {
        _changes.tryEmit(Unit)
    }

    suspend fun saveNotification(item: NotificationItem): Long = withContext(Dispatchers.IO) {
        val id = dbHelper.insertNotification(item)
        notifyChanged()
        id
    }

    suspend fun saveNotificationIfUnique(
        item: NotificationItem,
        senderHint: String? = null,
        groupTitle: String? = null
    ): Long = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val existing = dbHelper.findRecentDuplicate(
                packageName = item.packageName,
                title = item.title,
                text = item.text,
                timestamp = item.timestamp,
                senderHint = senderHint,
                groupTitle = groupTitle
            )
            if (existing != null) {
                if (!existing.hasMediaUri && !item.mediaUri.isNullOrBlank()) {
                    dbHelper.updateMediaAttachment(
                        id = existing.id,
                        mediaUri = item.mediaUri,
                        mediaType = item.mediaType,
                        mediaMimeType = item.mediaMimeType,
                        mediaName = item.mediaName
                    )
                    if (item.isSavedToDevice) {
                        dbHelper.markSavedToDevice(existing.id)
                    }
                    notifyChanged()
                }
                return@withLock -1L
            }
            val id = dbHelper.insertNotification(item)
            if (id > 0) notifyChanged()
            id
        }
    }

    suspend fun removeDuplicates(): Int = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val removed = dbHelper.deleteDuplicateNotifications()
            if (removed > 0) notifyChanged()
            removed
        }
    }

    suspend fun markMessageDeletedOrInsert(
        fallbackItem: NotificationItem,
        senderHint: String? = null,
        groupTitle: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val updated = dbHelper.markLatestMatchingAsDeleted(
                packageName = fallbackItem.packageName,
                title = fallbackItem.title,
                senderHint = senderHint,
                groupTitle = groupTitle
            )
            if (updated) {
                notifyChanged()
                return@withLock true
            }
            if (!dbHelper.hasRecentDeletedRecord(fallbackItem.packageName, fallbackItem.title, fallbackItem.timestamp)) {
                dbHelper.insertNotification(fallbackItem.copy(isDeletedMessage = true))
                notifyChanged()
                return@withLock true
            }
            false
        }
    }

    suspend fun setBookmarked(id: Long, bookmarked: Boolean): Boolean = withContext(Dispatchers.IO) {
        val ok = dbHelper.setBookmarked(id, bookmarked)
        if (ok) notifyChanged()
        ok
    }

    suspend fun markSavedToDevice(id: Long): Boolean = withContext(Dispatchers.IO) {
        val ok = dbHelper.markSavedToDevice(id)
        if (ok) notifyChanged()
        ok
    }

    suspend fun updateMediaAttachment(
        id: Long,
        mediaUri: String,
        mediaType: String?,
        mediaMimeType: String?,
        mediaName: String?
    ): Boolean = withContext(Dispatchers.IO) {
        val ok = dbHelper.updateMediaAttachment(id, mediaUri, mediaType, mediaMimeType, mediaName)
        if (ok) notifyChanged()
        ok
    }

    suspend fun getNotifications(
        packageName: String? = null,
        query: String? = null,
        limit: Int = 250,
        mediaOnly: Boolean = false,
        mediaTypeFilter: String? = null,
        deletedOnly: Boolean = false,
        bookmarkedOnly: Boolean = false
    ): List<NotificationItem> = withContext(Dispatchers.IO) {
        if (packageName != null) {
            dbHelper.getNotificationsByPackage(packageName, query, limit, mediaOnly, mediaTypeFilter, deletedOnly, bookmarkedOnly)
        } else {
            dbHelper.getAllNotifications(query, limit, mediaOnly, mediaTypeFilter, deletedOnly, bookmarkedOnly)
        }
    }

    suspend fun getSenderNotifications(packageName: String, title: String): List<NotificationItem> =
        withContext(Dispatchers.IO) {
            dbHelper.getNotificationsBySender(packageName, title)
        }

    suspend fun cleanupOlderThanDays(days: Int): Int = withContext(Dispatchers.IO) {
        if (days <= 0) return@withContext 0
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        val count = dbHelper.deleteOlderThan(cutoff)
        if (count > 0) notifyChanged()
        count
    }

    suspend fun countNotificationsInRange(
        startMs: Long,
        endMs: Long,
        packageName: String? = null
    ): Int = withContext(Dispatchers.IO) {
        dbHelper.countNotificationsInRange(startMs, endMs, packageName)
    }

    suspend fun deleteNotificationsInRange(
        startMs: Long,
        endMs: Long,
        packageName: String? = null
    ): Int = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val count = dbHelper.deleteNotificationsInRange(startMs, endMs, packageName)
            if (count > 0) notifyChanged()
            count
        }
    }

    suspend fun deleteNotification(id: Long): Boolean = withContext(Dispatchers.IO) {
        val ok = dbHelper.deleteNotification(id)
        if (ok) notifyChanged()
        ok
    }

    suspend fun clearAllNotifications(): Int = withContext(Dispatchers.IO) {
        val count = dbHelper.deleteAllNotifications()
        notifyChanged()
        count
    }

    suspend fun clearNotificationsForPackage(packageName: String): Int = withContext(Dispatchers.IO) {
        val count = dbHelper.deleteNotificationsForPackage(packageName)
        notifyChanged()
        count
    }

    suspend fun getTotalNotificationCount(): Int = withContext(Dispatchers.IO) {
        dbHelper.getTotalNotificationCount()
    }

    suspend fun getMediaNotificationCount(): Int = withContext(Dispatchers.IO) {
        dbHelper.getMediaNotificationCount()
    }

    suspend fun getDeletedNotificationCount(): Int = withContext(Dispatchers.IO) {
        dbHelper.getDeletedNotificationCount()
    }

    suspend fun isAppTracked(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val tracked = dbHelper.isAppTracked(packageName)
        if (tracked != null) {
            tracked
        } else {
            val appName = AppIconUtils.getAppName(context, packageName)
            val isSystem = try {
                val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
                (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            } catch (_: Exception) {
                false
            }
            // Track all real apps deeply (including pre-installed Messages, Phone, Gmail), muting only internal Android OS chrome
            val defaultTracked = packageName != "android" && packageName != "com.android.systemui"
            dbHelper.setAppTracked(packageName, appName, defaultTracked, isSystem)
            defaultTracked
        }
    }

    suspend fun setAppTracked(packageName: String, appName: String, isTracked: Boolean, isSystemApp: Boolean = false) =
        withContext(Dispatchers.IO) {
            dbHelper.setAppTracked(packageName, appName, isTracked, isSystemApp)
        }

    suspend fun setAllAppsTracked(isTracked: Boolean) = withContext(Dispatchers.IO) {
        dbHelper.setAllAppsTracked(isTracked)
    }

    suspend fun getTrackedAppsWithNotificationCounts(): List<TrackedApp> = withContext(Dispatchers.IO) {
        val existing = dbHelper.getTrackedAppsWithCounts()
        if (existing.isEmpty()) {
            initDefaultTrackedApps()
            dbHelper.getTrackedAppsWithCounts()
        } else {
            existing
        }
    }

    suspend fun initDefaultTrackedApps() = withContext(Dispatchers.IO) {
        val defaultList = listOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "org.telegram.messenger" to "Telegram",
            "com.instagram.android" to "Instagram",
            "com.facebook.orca" to "Messenger",
            "org.thoughtcrime.securesms" to "Signal",
            "com.google.android.apps.messaging" to "Messages",
            "com.discord" to "Discord"
        )

        val pm = context.packageManager
        for ((pkg, defaultName) in defaultList) {
            try {
                val info = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(info).toString()
                dbHelper.setAppTracked(pkg, label, true, false)
            } catch (_: PackageManager.NameNotFoundException) {
                dbHelper.setAppTracked(pkg, defaultName, true, false)
            }
        }
    }

    suspend fun refreshTrackedApps(): List<TrackedApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val installedPackages = HashSet<String>(installedApps.size)
        for (info in installedApps) {
            val pkg = info.packageName
            if (pkg == context.packageName) continue
            installedPackages.add(pkg)
            if (dbHelper.isAppTracked(pkg) == null) {
                val appName = pm.getApplicationLabel(info).toString()
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val defaultTracked = pkg != "android" && pkg != "com.android.systemui"
                dbHelper.setAppTracked(pkg, appName, defaultTracked, isSystem)
            }
        }
        // Clean out uninstalled apps from tracked_apps while keeping their notifications intact
        dbHelper.removeUninstalledTrackedApps(installedPackages)
        dbHelper.getTrackedAppsWithCounts()
    }

    suspend fun getAllNotificationsForBackup(): List<NotificationItem> = withContext(Dispatchers.IO) {
        dbHelper.getAllNotificationsForBackup()
    }

    suspend fun importBackup(
        notifications: List<NotificationItem>,
        trackedApps: List<TrackedApp>
    ): Int = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val count = dbHelper.importBackup(notifications, trackedApps)
            if (count > 0) notifyChanged()
            count
        }
    }
}
