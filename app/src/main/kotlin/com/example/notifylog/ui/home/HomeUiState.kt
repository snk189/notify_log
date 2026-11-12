package com.example.notifylog.ui.home

import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.model.TrackedApp

data class HomeUiState(
    val isLoading: Boolean = true,
    val notifications: List<NotificationItem> = emptyList(),
    val totalCount: Int = 0,
    val searchQuery: String = "",
    val isNotificationAccessGranted: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = true,
    val selectedNotification: NotificationItem? = null,
    val showClearAllDialog: Boolean = false,
    val filterApps: List<TrackedApp> = emptyList(),
    val selectedAppFilter: String? = null,
    val previewImageUri: String? = null
)
