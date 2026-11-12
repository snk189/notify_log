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
    val mediaType: String? = null,
    val isDeletedMessage: Boolean = false
)
