package com.example.notifylog

import android.app.Application
import com.example.notifylog.data.prefs.AppPreferences
import com.example.notifylog.data.repository.NotificationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotifyLogApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            val repo = NotificationRepository.getInstance(applicationContext)
            repo.getTrackedAppsWithNotificationCounts()
            val days = AppPreferences.getInstance(applicationContext).autoCleanupDays
            if (days > 0) {
                repo.cleanupOlderThanDays(days)
            }
        }
    }
}
