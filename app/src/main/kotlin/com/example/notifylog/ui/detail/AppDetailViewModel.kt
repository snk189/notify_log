package com.example.notifylog.ui.detail

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.repository.NotificationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppDetailViewModel(
    private val context: Context,
    private val packageName: String,
    private val appName: String
) : ViewModel() {

    private val repository = NotificationRepository.getInstance(context)

    private val _uiState = MutableStateFlow(
        AppDetailUiState(packageName = packageName, appName = appName)
    )
    val uiState: StateFlow<AppDetailUiState> = _uiState.asStateFlow()

    init {
        loadData()
    }

    fun loadData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val query = _uiState.value.searchQuery.ifBlank { null }
            val notifs = repository.getNotifications(packageName = packageName, query = query, limit = 200)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    notifications = notifs
                )
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadData()
    }

    fun selectNotification(item: NotificationItem?) {
        _uiState.update { it.copy(selectedNotification = item) }
    }

    fun setPreviewImage(uri: String?) {
        _uiState.update { it.copy(previewImageUri = uri) }
    }

    fun showClearDialog(show: Boolean) {
        _uiState.update { it.copy(showClearDialog = show) }
    }

    fun deleteNotification(id: Long) {
        viewModelScope.launch {
            repository.deleteNotification(id)
            loadData()
        }
    }

    fun clearAppNotifications() {
        viewModelScope.launch {
            repository.clearNotificationsForPackage(packageName)
            _uiState.update { it.copy(showClearDialog = false) }
            loadData()
        }
    }
}
