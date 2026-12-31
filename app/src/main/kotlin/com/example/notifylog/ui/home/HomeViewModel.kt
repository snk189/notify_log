package com.example.notifylog.ui.home

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.prefs.AppPreferences
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.ContactTrustUtils
import com.example.notifylog.util.MediaStorageUtils
import com.example.notifylog.util.MessageClassifier
import com.example.notifylog.util.MessageKind
import com.example.notifylog.util.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(private val context: Context) : ViewModel() {

    private val repository = NotificationRepository.getInstance(context)
    private val prefs = AppPreferences.getInstance(context)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        checkPermissions()
        loadPrefs()
        loadData()
        loadFilterApps()
        observeRepositoryChanges()
    }

    private fun observeRepositoryChanges() {
        viewModelScope.launch {
            repository.changes.collectLatest {
                loadData(silent = true)
                loadFilterApps()
            }
        }
    }

    fun checkPermissions() {
        val notifGranted = PermissionUtils.isNotificationAccessGranted(context)
        val bgReady = PermissionUtils.isBackgroundUsageReady(context)
        val bgRestricted = PermissionUtils.isBackgroundRestricted(context)
        _uiState.update {
            it.copy(
                isNotificationAccessGranted = notifGranted,
                isBackgroundUsageReady = bgReady,
                isBackgroundRestricted = bgRestricted
            )
        }
    }

    fun loadPrefs() {
        _uiState.update {
            it.copy(isAutoSaveEnabled = prefs.isAutoSaveMediaEnabled)
        }
    }

    fun toggleAutoSave() {
        val next = !prefs.isAutoSaveMediaEnabled
        prefs.isAutoSaveMediaEnabled = next
        _uiState.update { it.copy(isAutoSaveEnabled = next) }
        Toast.makeText(
            context,
            if (next) "Auto-Save ON: Captured media will save to Gallery/Downloads" else "Auto-Save OFF: Manual save only",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun dismissBatteryBannerIfNotRestricted() {
        if (!PermissionUtils.isBackgroundRestricted(context)) {
            prefs.hasVisitedBatterySettings = true
            checkPermissions()
        }
    }

    fun loadData(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent && _uiState.value.notifications.isEmpty()) {
                _uiState.update { it.copy(isLoading = true) }
            }
            val state = _uiState.value
            val query = state.searchQuery.ifBlank { null }

            val fetched = repository.getNotifications(
                packageName = state.selectedAppFilter,
                query = query,
                limit = if (state.messageKindFilter != null || state.linksOnlyFilter || state.dateRangeStartMs != null) 800 else 250,
                mediaOnly = state.mediaOnlyFilter || state.mediaTypeFilter != null,
                mediaTypeFilter = state.mediaTypeFilter,
                deletedOnly = state.deletedOnlyFilter,
                bookmarkedOnly = state.bookmarkedOnlyFilter
            )
            val notifs = fetched.filter { item ->
                val kindOk = state.messageKindFilter == null || MessageClassifier.classify(item) == state.messageKindFilter
                val linksOk = !state.linksOnlyFilter || MessageClassifier.hasLinks(item.text)
                val startOk = state.dateRangeStartMs == null || item.timestamp >= state.dateRangeStartMs
                val endOk = state.dateRangeEndMs == null || item.timestamp <= state.dateRangeEndMs
                kindOk && linksOk && startOk && endOk
            }
            val total = repository.getTotalNotificationCount()
            val mediaCount = repository.getNotifications(mediaOnly = true, limit = 500).size
            val deletedCount = repository.getNotifications(deletedOnly = true, limit = 500).size

            // Keep selected dialog/viewer item fresh if its DB record updated (e.g., saved/bookmarked/linked)
            val updatedSelected = state.selectedNotification?.let { sel ->
                notifs.firstOrNull { it.id == sel.id } ?: sel
            }
            val updatedPreview = state.previewMediaItem?.let { prev ->
                notifs.firstOrNull { it.id == prev.id } ?: prev
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    notifications = notifs,
                    totalCount = total,
                    mediaCount = mediaCount,
                    deletedCount = deletedCount,
                    selectedNotification = updatedSelected,
                    previewMediaItem = updatedPreview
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
        _uiState.update {
            val next = !it.mediaOnlyFilter
            it.copy(
                mediaOnlyFilter = next,
                mediaTypeFilter = if (!next) null else it.mediaTypeFilter
            )
        }
        loadData()
    }

    fun selectMediaTypeFilter(type: String?) {
        _uiState.update {
            val toggled = if (it.mediaTypeFilter == type) null else type
            it.copy(
                mediaTypeFilter = toggled,
                mediaOnlyFilter = toggled != null
            )
        }
        loadData()
    }

    fun toggleDeletedOnlyFilter() {
        _uiState.update { it.copy(deletedOnlyFilter = !it.deletedOnlyFilter) }
        loadData()
    }

    fun toggleBookmarkedOnlyFilter() {
        _uiState.update { it.copy(bookmarkedOnlyFilter = !it.bookmarkedOnlyFilter) }
        loadData()
    }

    fun selectMessageKindFilter(kind: MessageKind?) {
        _uiState.update {
            val next = if (it.messageKindFilter == kind) null else kind
            it.copy(messageKindFilter = next)
        }
        loadData()
    }

    fun toggleLinksOnlyFilter() {
        _uiState.update { it.copy(linksOnlyFilter = !it.linksOnlyFilter) }
        loadData()
    }

    fun showDateFilterDialog(show: Boolean) {
        _uiState.update { it.copy(showDateFilterDialog = show) }
    }

    fun showDateDeleteDialog(show: Boolean) {
        _uiState.update { it.copy(showDateDeleteDialog = show) }
    }

    fun applyDateRangeFilter(startMs: Long, endMs: Long, label: String) {
        _uiState.update {
            it.copy(
                dateRangeStartMs = startMs,
                dateRangeEndMs = endMs,
                dateRangeLabel = label,
                showDateFilterDialog = false
            )
        }
        loadData()
    }

    fun clearDateRangeFilter() {
        _uiState.update {
            it.copy(
                dateRangeStartMs = null,
                dateRangeEndMs = null,
                dateRangeLabel = null,
                showDateFilterDialog = false
            )
        }
        loadData()
    }

    suspend fun countInDateRange(startMs: Long, endMs: Long, packageName: String?): Int {
        return repository.countNotificationsInRange(startMs, endMs, packageName)
    }

    fun deleteInDateRange(startMs: Long, endMs: Long, label: String, packageName: String?) {
        viewModelScope.launch {
            val deleted = repository.deleteNotificationsInRange(startMs, endMs, packageName)
            val msg = if (deleted > 0) {
                "Deleted $deleted notification${if (deleted == 1) "" else "s"} ($label)"
            } else {
                "No notifications found in $label"
            }
            _uiState.update {
                it.copy(
                    showDateDeleteDialog = false,
                    duplicateCleanupResult = msg
                )
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            loadData(silent = true)
            loadFilterApps()
        }
    }

    fun removeDuplicates() {
        if (_uiState.value.isCleaningDuplicates) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCleaningDuplicates = true) }
            val deletedCount = repository.removeDuplicates()
            val msg = if (deletedCount > 0) {
                "Deleted $deletedCount duplicate notification${if (deletedCount == 1) "" else "s"}."
            } else {
                "No duplicate notifications found."
            }
            _uiState.update {
                it.copy(
                    isCleaningDuplicates = false,
                    duplicateCleanupResult = msg
                )
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            loadData(silent = true)
            loadFilterApps()
        }
    }

    fun dismissDuplicateCleanupResult() {
        _uiState.update { it.copy(duplicateCleanupResult = null) }
    }

    fun selectNotification(item: NotificationItem?) {
        _uiState.update { it.copy(selectedNotification = item) }
    }

    fun setPreviewMediaItem(item: NotificationItem?) {
        _uiState.update { it.copy(previewMediaItem = item) }
    }

    fun showClearAllDialog(show: Boolean) {
        _uiState.update { it.copy(showClearAllDialog = show) }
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
                "Grant Media/Storage permission in Settings tab to link WhatsApp local files.",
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
                    val dir = java.io.File(context.filesDir, "media").apply { mkdirs() }
                    val ext = matched.extension.lowercase().ifBlank { "bin" }
                    val dest = java.io.File(dir, "wa_linked_${item.id}.$ext")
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
                val detectedType = when {
                    cachedCopy.extension.equals("mp4", true) -> "video"
                    cachedCopy.extension.equals("webp", true) -> "sticker"
                    cachedCopy.extension.equals("gif", true) -> "gif"
                    cachedCopy.extension.lowercase() in listOf("opus", "ogg", "mp3", "m4a", "aac") -> "audio"
                    cachedCopy.extension.equals("pdf", true) -> "document"
                    else -> item.mediaType ?: "photo"
                }
                repository.updateMediaAttachment(
                    id = item.id,
                    mediaUri = cachedCopy.absolutePath,
                    mediaType = detectedType,
                    mediaMimeType = mime,
                    mediaName = matched.name
                )
                Toast.makeText(context, "Linked WhatsApp file: ${matched.name}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    context,
                    "No downloaded WhatsApp media matched this timestamp (auto-download is off).",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun exportLogs() {
        viewModelScope.launch {
            val items = _uiState.value.notifications
            withContext(Dispatchers.IO) {
                MediaStorageUtils.exportLogsToDownloads(context, items)
            }
        }
    }

    fun deleteNotification(id: Long) {
        viewModelScope.launch {
            repository.deleteNotification(id)
        }
    }

    fun clearAllNotifications() {
        viewModelScope.launch {
            repository.clearAllNotifications()
            _uiState.update { it.copy(showClearAllDialog = false) }
        }
    }
}
