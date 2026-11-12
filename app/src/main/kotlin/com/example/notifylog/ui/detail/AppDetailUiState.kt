package com.example.notifylog.ui.detail

import com.example.notifylog.data.model.NotificationItem

data class AppDetailUiState(
    val isLoading: Boolean = true,
    val packageName: String = "",
    val appName: String = "",
    val notifications: List<NotificationItem> = emptyList(),
    val searchQuery: String = "",
    val selectedNotification: NotificationItem? = null,
    val showClearDialog: Boolean = false,
    val previewMediaItem: NotificationItem? = null
)
