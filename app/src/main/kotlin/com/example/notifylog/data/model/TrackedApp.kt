package com.example.notifylog.data.model

import kotlinx.serialization.Serializable

@Serializable
data class TrackedApp(
    val packageName: String,
    val appName: String,
    val isTracked: Boolean = true,
    val isSystemApp: Boolean = false,
    val notificationCount: Int = 0,
    val lastMessageTime: Long = 0
)
