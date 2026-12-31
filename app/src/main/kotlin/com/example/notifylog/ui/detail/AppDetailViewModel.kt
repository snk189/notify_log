package com.example.notifylog.ui.detail

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.ContactTrustUtils
import com.example.notifylog.util.MediaStorageUtils
import com.example.notifylog.util.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
        viewModelScope.launch {
            repository.changes.collectLatest {
                loadData(silent = true)
            }
        }
    }

    fun loadData(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent && _uiState.value.notifications.isEmpty()) {
                _uiState.update { it.copy(isLoading = true) }
            }
            val query = _uiState.value.searchQuery.ifBlank { null }
            val notifs = repository.getNotifications(
                packageName = packageName,
                query = query,
                limit = 300
            )
            val currentSelected = _uiState.value.selectedNotification?.let { sel ->
                notifs.firstOrNull { it.id == sel.id } ?: sel
            }
            val currentPreview = _uiState.value.previewMediaItem?.let { prev ->
                notifs.firstOrNull { it.id == prev.id } ?: prev
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    notifications = notifs,
                    selectedNotification = currentSelected,
                    previewMediaItem = currentPreview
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

    fun setPreviewMediaItem(item: NotificationItem?) {
        _uiState.update { it.copy(previewMediaItem = item) }
    }

    fun showClearDialog(show: Boolean) {
        _uiState.update { it.copy(showClearDialog = show) }
    }

    fun toggleBookmark(item: NotificationItem) {
        viewModelScope.launch {
            repository.setBookmarked(item.id, !item.isBookmarked)
        }
    }

    fun saveMedia(item: NotificationItem) {
        val path = item.mediaUri ?: return
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                MediaStorageUtils.saveFileToDevice(
                    context = context,
                    filePath = path,
                    mediaType = item.mediaType,
                    mimeType = item.mediaMimeType,
                    customName = item.mediaName,
                    showToast = true
                )
            }
            if (saved) {
                repository.markSavedToDevice(item.id)
            }
        }
    }

    fun linkWhatsAppMedia(item: NotificationItem) {
        if (!ContactTrustUtils.isSenderTrustedForMedia(context, item.title, isGroup = item.isGroup)) {
            Toast.makeText(
                context,
                "Blocked: '${item.title}' is not a saved Contact.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (!PermissionUtils.hasMediaReadPermission(context)) {
            Toast.makeText(
                context,
                "Grant Storage/Media access in Settings to link WhatsApp local files.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        viewModelScope.launch {
            val matched = withContext(Dispatchers.IO) {
                MediaStorageUtils.findMatchingWhatsAppLocalFile(context, item)
            }
            if (matched != null) {
                val cachedCopy = withContext(Dispatchers.IO) {
                    val dir = File(context.filesDir, "media").apply { mkdirs() }
                    val ext = matched.extension.lowercase().ifBlank { "bin" }
                    val dest = File(dir, "wa_linked_${item.id}.$ext")
                    matched.copyTo(dest, overwrite = true)
                    dest
                }
                val mime = when (cachedCopy.extension.lowercase()) {
                    "jpg", "jpeg" -> "image/jpeg"
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    "gif" -> "image/gif"
                    "mp4" -> "video/mp4"
                    "opus", "ogg" -> "audio/ogg"
                    "mp3" -> "audio/mpeg"
                    "m4a", "aac" -> "audio/mp4"
                    "pdf" -> "application/pdf"
                    else -> item.mediaMimeType
                }
                repository.updateMediaAttachment(
                    id = item.id,
                    mediaUri = cachedCopy.absolutePath,
                    mediaType = item.mediaType,
                    mediaMimeType = mime,
                    mediaName = matched.name
                )
                Toast.makeText(context, "Linked ${matched.name}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    context,
                    "No downloaded WhatsApp media matched this message.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun deleteNotification(id: Long) {
        viewModelScope.launch {
            repository.deleteNotification(id)
        }
    }

    fun clearAppNotifications() {
        viewModelScope.launch {
            repository.clearNotificationsForPackage(packageName)
            _uiState.update { it.copy(showClearDialog = false) }
        }
    }
}
