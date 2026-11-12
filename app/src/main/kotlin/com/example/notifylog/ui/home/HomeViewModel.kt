package com.example.notifylog.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(private val context: Context) : ViewModel() {

    private val repository = NotificationRepository.getInstance(context)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        checkPermissions()
        loadData()
        loadFilterApps()
    }

    fun checkPermissions() {
        val notifGranted = PermissionUtils.isNotificationAccessGranted(context)
        val batteryIgnored = PermissionUtils.isBatteryOptimizationIgnored(context)
        _uiState.update {
            it.copy(
                isNotificationAccessGranted = notifGranted,
                isBatteryOptimizationIgnored = batteryIgnored
            )
        }
    }

    fun loadData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val currentFilter = _uiState.value.selectedAppFilter
            val query = _uiState.value.searchQuery.ifBlank { null }
            val mediaOnly = _uiState.value.mediaOnlyFilter
            val deletedOnly = _uiState.value.deletedOnlyFilter

            val notifs = repository.getNotifications(
                packageName = currentFilter,
                query = query,
                limit = 200,
                mediaOnly = mediaOnly,
                deletedOnly = deletedOnly
            )
            val total = repository.getTotalNotificationCount()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    notifications = notifs,
                    totalCount = total
                )
            }
        }
    }

    fun loadFilterApps() {
        viewModelScope.launch {
            val apps = repository.getTrackedAppsWithNotificationCounts()
            _uiState.update { it.copy(filterApps = apps) }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadData()
    }

    fun onAppFilterSelected(packageName: String?) {
        _uiState.update { it.copy(selectedAppFilter = packageName) }
        loadData()
    }

    fun toggleMediaOnlyFilter() {
        _uiState.update { it.copy(mediaOnlyFilter = !it.mediaOnlyFilter) }
        loadData()
    }

    fun toggleDeletedOnlyFilter() {
        _uiState.update { it.copy(deletedOnlyFilter = !it.deletedOnlyFilter) }
        loadData()
    }

    fun selectNotification(item: NotificationItem?) {
        _uiState.update { it.copy(selectedNotification = item) }
    }

    fun setPreviewImage(uri: String?) {
        _uiState.update { it.copy(previewImageUri = uri) }
    }

    fun showClearAllDialog(show: Boolean) {
        _uiState.update { it.copy(showClearAllDialog = show) }
    }

    fun deleteNotification(id: Long) {
        viewModelScope.launch {
            repository.deleteNotification(id)
            loadData()
            loadFilterApps()
        }
    }

    fun clearAllNotifications() {
        viewModelScope.launch {
            repository.clearAllNotifications()
            _uiState.update { it.copy(showClearAllDialog = false) }
            loadData()
            loadFilterApps()
        }
    }
}
