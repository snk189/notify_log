package com.example.notifylog.data.model

import kotlinx.serialization.Serializable

@Serializable
data class NotificationItem(
    val id: Long = 0,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val subText: String? = null,
    val timestamp: Long,
    val postTime: Long = timestamp,
    val isGroup: Boolean = false,
    val groupTitle: String? = null,
    val notificationKey: String? = null,
    val mediaUri: String? = null,
    val mediaType: String? = null,       // photo, sticker, gif, video, audio, document, thumbnail
    val mediaMimeType: String? = null,
    val mediaName: String? = null,
    val mediaMeta: String? = null,       // e.g. "0:15", "3 pages • 420 KB"
    val isDeletedMessage: Boolean = false,
    val isBookmarked: Boolean = false,
    val isSavedToDevice: Boolean = false
)
