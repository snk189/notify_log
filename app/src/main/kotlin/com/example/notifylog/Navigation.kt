package com.example.notifylog

import kotlinx.serialization.Serializable

sealed interface Screen

@Serializable
data object HomeNavKey : Screen

@Serializable
data object MediaVaultNavKey : Screen

@Serializable
data object SettingsNavKey : Screen

@Serializable
data object AppSelectionNavKey : Screen

@Serializable
data class AppDetailNavKey(
    val packageName: String,
    val appName: String
) : Screen
