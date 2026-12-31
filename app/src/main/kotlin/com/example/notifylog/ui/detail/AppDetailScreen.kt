package com.example.notifylog.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.notifylog.ui.components.AppIconBadge
import com.example.notifylog.ui.components.ClearAllConfirmDialog
import com.example.notifylog.ui.components.FullscreenMediaViewerDialog
import com.example.notifylog.ui.components.NotificationCard
import com.example.notifylog.ui.components.NotificationDetailDialog
import com.example.notifylog.util.BiometricAuthUtils
import com.example.notifylog.util.MediaStorageUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(
    viewModel: AppDetailViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIconBadge(
                            packageName = uiState.packageName,
                            appName = uiState.appName,
                            size = 32.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(uiState.appName)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.loadData() }) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    if (uiState.notifications.isNotEmpty()) {
                        IconButton(onClick = { viewModel.showClearDialog(true) }) {
                            Icon(imageVector = Icons.Default.DeleteSweep, contentDescription = "Clear")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { viewModel.onSearchQueryChanged(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                placeholder = { Text("Search ${uiState.appName} logs...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.notifications.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (uiState.searchQuery.isNotEmpty()) "No matching results" else "No captured notifications for ${uiState.appName}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.notifications, key = { it.id }) { item ->
                        NotificationCard(
                            item = item,
                            onClick = { viewModel.selectNotification(item) },
                            onDelete = {
                                BiometricAuthUtils.authenticateForDeletion(
                                    context = context,
                                    title = "Delete Notification",
                                    subtitle = "Verify fingerprint to delete log from ${item.title}"
                                ) {
                                    viewModel.deleteNotification(item.id)
                                }
                            },
                            onToggleBookmark = { viewModel.toggleBookmark(item) },
                            onMediaClick = { clicked -> viewModel.setPreviewMediaItem(clicked) },
                            onSaveMedia = { saveItem -> viewModel.saveMedia(saveItem) },
                            onLinkWhatsAppMedia = { waItem -> viewModel.linkWhatsAppMedia(waItem) }
                        )
                    }
                }
            }
        }
    }

    uiState.selectedNotification?.let { item ->
        NotificationDetailDialog(
            item = item,
            onDismiss = { viewModel.selectNotification(null) },
            onOpenMediaViewer = { media ->
                viewModel.selectNotification(null)
                viewModel.setPreviewMediaItem(media)
            },
            onSaveMedia = { viewModel.saveMedia(it) },
            onLinkWhatsAppMedia = { viewModel.linkWhatsAppMedia(it) }
        )
    }

    uiState.previewMediaItem?.let { mediaItem ->
        FullscreenMediaViewerDialog(
            item = mediaItem,
            onDismiss = { viewModel.setPreviewMediaItem(null) },
            onSave = { viewModel.saveMedia(mediaItem) },
            onShare = {
                mediaItem.mediaUri?.let { path ->
                    MediaStorageUtils.shareFile(
                        context = context,
                        filePath = path,
                        mimeType = mediaItem.mediaMimeType,
                        title = mediaItem.mediaName ?: "Share Media"
                    )
                }
            }
        )
    }

    if (uiState.showClearDialog) {
        ClearAllConfirmDialog(
            appName = uiState.appName,
            onConfirm = {
                BiometricAuthUtils.authenticateForDeletion(
                    context = context,
                    title = "Clear ${uiState.appName} Logs",
                    subtitle = "Verify fingerprint to delete all logs for ${uiState.appName}"
                ) {
                    viewModel.clearAppNotifications()
                }
            },
            onDismiss = { viewModel.showClearDialog(false) }
        )
    }
}
