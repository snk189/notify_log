package com.example.notifylog.ui.apps

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.notifylog.data.model.TrackedApp
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.AppIconUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppSelectionViewModel(private val context: Context) : ViewModel() {

    private val repository = NotificationRepository.getInstance(context)

    private val _uiState = MutableStateFlow(AppSelectionUiState())
    val uiState: StateFlow<AppSelectionUiState> = _uiState.asStateFlow()

    init {
        loadApps()
    }

    fun loadApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val apps = repository.refreshTrackedApps()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    apps = apps
                )
            }
            // Pre-warm app icons in background so scrolling is 60+ FPS with zero IPC on UI thread
            launch(Dispatchers.IO) {
                apps.forEach { app ->
                    AppIconUtils.loadAndCacheAppIcon(context.applicationContext, app.packageName)
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleShowSystemApps() {
        _uiState.update { it.copy(showSystemApps = !it.showSystemApps) }
    }

    fun requestDeleteAppLogs(app: TrackedApp?) {
        _uiState.update { it.copy(appToDelete = app) }
    }

    fun confirmDeleteAppLogs() {
        val app = _uiState.value.appToDelete ?: return
        viewModelScope.launch {
            val deleted = repository.clearNotificationsForPackage(app.packageName)
            _uiState.update { state ->
                state.copy(
                    appToDelete = null,
                    apps = state.apps.map {
                        if (it.packageName == app.packageName) it.copy(notificationCount = 0) else it
                    }
                )
            }
            Toast.makeText(
                context,
                "Deleted $deleted notification${if (deleted == 1) "" else "s"} from ${app.appName}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun toggleAppTracked(app: TrackedApp) {
        viewModelScope.launch {
            val updated = !app.isTracked
            repository.setAppTracked(app.packageName, app.appName, updated, app.isSystemApp)
            _uiState.update { state ->
                state.copy(
                    apps = state.apps.map {
                        if (it.packageName == app.packageName) it.copy(isTracked = updated) else it
                    }
                )
            }
        }
    }

    fun setAllAppsTracked(isTracked: Boolean) {
        viewModelScope.launch {
            repository.setAllAppsTracked(isTracked)
            _uiState.update { state ->
                state.copy(apps = state.apps.map { it.copy(isTracked = isTracked) })
            }
        }
    }

    fun enableRecommendedOnly() {
        viewModelScope.launch {
            val recommended = setOf(
                "com.whatsapp",
                "com.whatsapp.w4b",
                "org.telegram.messenger",
                "com.instagram.android",
                "com.facebook.orca",
                "org.thoughtcrime.securesms",
                "com.google.android.apps.messaging",
                "com.discord"
            )
            _uiState.value.apps.forEach { app ->
                val track = recommended.contains(app.packageName)
                repository.setAppTracked(app.packageName, app.appName, track, app.isSystemApp)
            }
            loadApps()
        }
    }
}
