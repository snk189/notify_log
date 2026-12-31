package com.example.notifylog.ui.apps

import com.example.notifylog.data.model.TrackedApp

data class AppSelectionUiState(
    val isLoading: Boolean = true,
    val apps: List<TrackedApp> = emptyList(),
    val searchQuery: String = "",
    val showSystemApps: Boolean = false,
    val appToDelete: TrackedApp? = null
)
