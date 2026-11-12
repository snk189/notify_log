package com.example.notifylog.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.example.notifylog.data.db.AppDbHelper
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.model.TrackedApp
import com.example.notifylog.util.AppIconUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NotificationRepository private constructor(private val context: Context) {

    private val dbHelper = AppDbHelper.getInstance(context)

    companion object {
        @Volatile
        private var INSTANCE: NotificationRepository? = null

        fun getInstance(context: Context): NotificationRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NotificationRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    suspend fun saveNotification(item: NotificationItem): Long = withContext(Dispatchers.IO) {
        dbHelper.insertNotification(item)
    }

    suspend fun markMessageDeleted(packageName: String, title: String): Boolean = withContext(Dispatchers.IO) {
        dbHelper.markLatestMatchingAsDeleted(packageName, title)
    }

    suspend fun getNotifications(
        packageName: String? = null,
        query: String? = null,
        limit: Int = 100,
        mediaOnly: Boolean = false,
        deletedOnly: Boolean = false
    ): List<NotificationItem> = withContext(Dispatchers.IO) {
        if (packageName != null) {
            dbHelper.getNotificationsByPackage(packageName, query, limit, mediaOnly, deletedOnly)
        } else {
            dbHelper.getAllNotifications(query, limit, mediaOnly, deletedOnly)
        }
    }

    suspend fun deleteNotification(id: Long): Boolean = withContext(Dispatchers.IO) {
        dbHelper.deleteNotification(id)
    }

    suspend fun clearAllNotifications(): Int = withContext(Dispatchers.IO) {
        dbHelper.deleteAllNotifications()
    }

    suspend fun clearNotificationsForPackage(packageName: String): Int = withContext(Dispatchers.IO) {
        dbHelper.deleteNotificationsForPackage(packageName)
    }

    suspend fun getTotalNotificationCount(): Int = withContext(Dispatchers.IO) {
        dbHelper.getTotalNotificationCount()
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
            } catch (e: Exception) {
                false
            }
            val defaultTracked = !isSystem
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
            } catch (e: PackageManager.NameNotFoundException) {
                dbHelper.setAppTracked(pkg, defaultName, true, false)
            }
        }
    }

    suspend fun refreshTrackedApps(): List<TrackedApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (info in installedApps) {
            val pkg = info.packageName
            if (pkg == context.packageName) continue
            if (dbHelper.isAppTracked(pkg) == null) {
                val appName = pm.getApplicationLabel(info).toString()
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                dbHelper.setAppTracked(pkg, appName, !isSystem, isSystem)
            }
        }
        dbHelper.getTrackedAppsWithCounts()
    }
}
