package com.example.notifylog

import android.app.Application
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.AppIconUtils
import com.example.notifylog.util.EncryptedBackupManager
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
            if (repo.getTotalNotificationCount() == 0) {
                EncryptedBackupManager.restoreFromPrimaryFile(applicationContext)
            }
            val apps = repo.refreshTrackedApps()
            apps.filter { it.notificationCount > 0 }.forEach { app ->
                AppIconUtils.loadAndCacheAppIcon(applicationContext, app.packageName)
            }
        }
    }
}
