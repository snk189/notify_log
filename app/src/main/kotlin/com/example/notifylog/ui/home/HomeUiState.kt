package com.example.notifylog.ui.home

import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.model.TrackedApp
import com.example.notifylog.util.MessageKind

data class HomeUiState(
    val isLoading: Boolean = true,
    val notifications: List<NotificationItem> = emptyList(),
    val totalCount: Int = 0,
    val mediaCount: Int = 0,
    val deletedCount: Int = 0,
    val searchQuery: String = "",
    val isNotificationAccessGranted: Boolean = false,
    val isBackgroundUsageReady: Boolean = true,
    val isBackgroundRestricted: Boolean = false,
    val isAutoSaveEnabled: Boolean = false,
    val selectedNotification: NotificationItem? = null,
    val showClearAllDialog: Boolean = false,
    val filterApps: List<TrackedApp> = emptyList(),
    val selectedAppFilter: String? = null,
    val mediaOnlyFilter: Boolean = false,
    val mediaTypeFilter: String? = null, // null | "photo" | "sticker" | "video" | "audio" | "document"
    val deletedOnlyFilter: Boolean = false,
    val bookmarkedOnlyFilter: Boolean = false,
    val linksOnlyFilter: Boolean = false,
    val messageKindFilter: MessageKind? = null,
    val dateRangeStartMs: Long? = null,
    val dateRangeEndMs: Long? = null,
    val dateRangeLabel: String? = null,
    val showDateFilterDialog: Boolean = false,
    val showDateDeleteDialog: Boolean = false,
    val isCleaningDuplicates: Boolean = false,
    val duplicateCleanupResult: String? = null,
    val previewMediaItem: NotificationItem? = null
)
