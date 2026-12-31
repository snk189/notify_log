package com.example.notifylog.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notifylog.ui.components.ClearAllConfirmDialog
import com.example.notifylog.ui.components.DateRangeDialog
import com.example.notifylog.ui.components.FullscreenMediaViewerDialog
import com.example.notifylog.ui.components.NotificationCard
import com.example.notifylog.ui.components.NotificationDetailDialog
import com.example.notifylog.ui.components.PermissionBanner
import com.example.notifylog.util.BiometricAuthUtils
import com.example.notifylog.util.MediaStorageUtils
import com.example.notifylog.util.MessageKind
import com.example.notifylog.util.PermissionUtils
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToAppSelection: () -> Unit,
    onNavigateToAppDetail: (String, String) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var showMenu by remember { mutableStateOf(false) }
    var isSearchOpen by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.duplicateCleanupResult) {
        if (uiState.duplicateCleanupResult != null) {
            delay(4000)
            viewModel.dismissDuplicateCleanupResult()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkPermissions()
                viewModel.loadPrefs()
                viewModel.loadData(silent = true)
                viewModel.loadFilterApps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Column(modifier = Modifier.padding(end = 6.dp)) {
                        Text(
                            text = "NotifyLog",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${uiState.totalCount} • ${uiState.mediaCount} media • ${uiState.deletedCount} del",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    AssistChip(
                        onClick = { viewModel.toggleAutoSave() },
                        label = {
                            Text(
                                text = if (uiState.isAutoSaveEnabled) "Auto" else "Manual",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (uiState.isAutoSaveEnabled) Icons.Default.DownloadDone else Icons.Default.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (uiState.isAutoSaveEnabled) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            labelColor = if (uiState.isAutoSaveEnabled) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        ),
                        border = null
                    )

                    IconButton(onClick = {
                        if (isSearchOpen) {
                            isSearchOpen = false
                            if (uiState.searchQuery.isNotEmpty()) {
                                viewModel.onSearchQueryChanged("")
                            }
                        } else {
                            isSearchOpen = true
                        }
                    }) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search"
                        )
                    }

                    IconButton(onClick = { viewModel.loadData() }) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh")
                    }

                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(imageVector = Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            if (uiState.notifications.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Remove Duplicates") },
                                    leadingIcon = { Icon(Icons.Default.CleaningServices, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        BiometricAuthUtils.authenticateForDeletion(
                                            context = context,
                                            title = "Remove Duplicate Logs",
                                            subtitle = "Verify fingerprint to delete duplicates"
                                        ) {
                                            viewModel.removeDuplicates()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Logs (.txt)") },
                                    leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                                    onClick = {
                                        viewModel.exportLogs()
                                        showMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                                    onClick = {
                                        viewModel.showDateDeleteDialog(true)
                                        showMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear All Logs") },
                                    leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                    onClick = {
                                        viewModel.showClearAllDialog(true)
                                        showMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Manage Tracked Apps") },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    onNavigateToAppSelection()
                                    showMenu = false
                                }
                            )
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
            uiState.duplicateCleanupResult?.let { resultText ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = resultText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.dismissDuplicateCleanupResult() },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            if (!uiState.isNotificationAccessGranted) {
                PermissionBanner(
                    title = "Notification Access Required",
                    description = "Grant listener permission to capture messages, photos, stickers, voice notes, and deleted alerts.",
                    buttonText = "Enable",
                    onButtonClick = { PermissionUtils.openNotificationAccessSettings(context) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            } else if (!uiState.isBackgroundUsageReady) {
                PermissionBanner(
                    title = if (uiState.isBackgroundRestricted) {
                        "Background Usage Restricted"
                    } else {
                        "Allow Unrestricted Background"
                    },
                    description = if (uiState.isBackgroundRestricted) {
                        "Background usage is currently restricted. Turn on Allow background usage so notifications are captured reliably."
                    } else {
                        "Allow NotifyLog to run without battery restrictions so media previews are saved immediately."
                    },
                    buttonText = "Allow",
                    onButtonClick = {
                        if (uiState.isBackgroundRestricted) {
                            PermissionUtils.openAppBatterySettings(context)
                        } else {
                            PermissionUtils.requestIgnoreBatteryOptimization(context)
                        }
                    },
                    onDismiss = if (!uiState.isBackgroundRestricted) {
                        { viewModel.dismissBatteryBannerIfNotRestricted() }
                    } else {
                        null
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Collapsible Search Bar
            AnimatedVisibility(visible = isSearchOpen || uiState.searchQuery.isNotEmpty()) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.onSearchQueryChanged(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    placeholder = { Text("Search...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = {
                            viewModel.onSearchQueryChanged("")
                            isSearchOpen = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Close Search")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    )
                )
            }

            // Row 1: Media Type Filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.mediaOnlyFilter && uiState.mediaTypeFilter == null,
                    onClick = { viewModel.toggleMediaOnlyFilter() },
                    leadingIcon = {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("All Media") }
                )

                FilterChip(
                    selected = uiState.mediaTypeFilter == "photo",
                    onClick = { viewModel.selectMediaTypeFilter("photo") },
                    leadingIcon = {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Photos") }
                )

                FilterChip(
                    selected = uiState.mediaTypeFilter == "sticker",
                    onClick = { viewModel.selectMediaTypeFilter("sticker") },
                    leadingIcon = {
                        Icon(Icons.Default.EmojiEmotions, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Stickers") }
                )

                FilterChip(
                    selected = uiState.mediaTypeFilter == "video",
                    onClick = { viewModel.selectMediaTypeFilter("video") },
                    leadingIcon = {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Videos") }
                )

                FilterChip(
                    selected = uiState.mediaTypeFilter == "audio",
                    onClick = { viewModel.selectMediaTypeFilter("audio") },
                    leadingIcon = {
                        Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Audio") }
                )

                FilterChip(
                    selected = uiState.mediaTypeFilter == "document",
                    onClick = { viewModel.selectMediaTypeFilter("document") },
                    leadingIcon = {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Docs") }
                )
            }

            // Row 2: Message Kind, Date Range, Links & Status Filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.dateRangeStartMs != null,
                    onClick = { viewModel.showDateFilterDialog(true) },
                    leadingIcon = {
                        Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(uiState.dateRangeLabel ?: "Date Range") }
                )

                FilterChip(
                    selected = uiState.linksOnlyFilter,
                    onClick = { viewModel.toggleLinksOnlyFilter() },
                    leadingIcon = {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Links") }
                )

                FilterChip(
                    selected = uiState.bookmarkedOnlyFilter,
                    onClick = { viewModel.toggleBookmarkedOnlyFilter() },
                    leadingIcon = {
                        Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Starred") }
                )

                FilterChip(
                    selected = uiState.messageKindFilter == MessageKind.REACTION,
                    onClick = { viewModel.selectMessageKindFilter(MessageKind.REACTION) },
                    leadingIcon = {
                        Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Reactions") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFB366FF).copy(alpha = 0.25f),
                        selectedLabelColor = Color(0xFFD5A6FF),
                        selectedLeadingIconColor = Color(0xFFD5A6FF)
                    )
                )

                FilterChip(
                    selected = uiState.messageKindFilter == MessageKind.REPLY,
                    onClick = { viewModel.selectMessageKindFilter(MessageKind.REPLY) },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Replies") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF00BFA5).copy(alpha = 0.25f),
                        selectedLabelColor = Color(0xFF64FFDA),
                        selectedLeadingIconColor = Color(0xFF64FFDA)
                    )
                )

                FilterChip(
                    selected = uiState.deletedOnlyFilter,
                    onClick = { viewModel.toggleDeletedOnlyFilter() },
                    leadingIcon = {
                        Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        Text(if (uiState.deletedCount > 0) "Deleted (${uiState.deletedCount})" else "Deleted")
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.error,
                        selectedLabelColor = MaterialTheme.colorScheme.onError,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onError
                    )
                )
            }

            // App Filter Chips
            if (uiState.filterApps.any { it.notificationCount > 0 }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedAppFilter == null,
                        onClick = { viewModel.onAppFilterSelected(null) },
                        label = { Text("All Apps (${uiState.totalCount})") }
                    )

                    uiState.filterApps.filter { it.notificationCount > 0 }.forEach { app ->
                        FilterChip(
                            selected = uiState.selectedAppFilter == app.packageName,
                            onClick = {
                                if (uiState.selectedAppFilter == app.packageName) {
                                    onNavigateToAppDetail(app.packageName, app.appName)
                                } else {
                                    viewModel.onAppFilterSelected(app.packageName)
                                }
                            },
                            label = { Text("${app.appName} (${app.notificationCount})") }
                        )
                    }
                }
            }

            // Feed List or Empty State
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (uiState.notifications.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (uiState.searchQuery.isNotEmpty() || uiState.mediaOnlyFilter || uiState.deletedOnlyFilter || uiState.bookmarkedOnlyFilter) {
                                "No matching notifications found"
                            } else {
                                "Waiting for notifications"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "New messages, photos, stickers, voice notes, and deleted alerts from tracked apps will appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = uiState.notifications,
                        key = { it.id },
                        contentType = { it.mediaType ?: "text" }
                    ) { item ->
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

    // Detail Dialog
    uiState.selectedNotification?.let { item ->
        NotificationDetailDialog(
            item = item,
            onDismiss = { viewModel.selectNotification(null) },
            onOpenMediaViewer = { mediaItem ->
                viewModel.selectNotification(null)
                viewModel.setPreviewMediaItem(mediaItem)
            },
            onSaveMedia = { saveItem -> viewModel.saveMedia(saveItem) },
            onLinkWhatsAppMedia = { waItem -> viewModel.linkWhatsAppMedia(waItem) }
        )
    }

    // In-App Safe Media Viewer Dialog (Photo, Sticker, GIF, Video, Audio, PDF)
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

    if (uiState.showClearAllDialog) {
        ClearAllConfirmDialog(
            onConfirm = {
                BiometricAuthUtils.authenticateForDeletion(
                    context = context,
                    title = "Clear All Logs",
                    subtitle = "Verify fingerprint to delete all notifications"
                ) {
                    viewModel.clearAllNotifications()
                }
            },
            onDismiss = { viewModel.showClearAllDialog(false) }
        )
    }

    if (uiState.showDateFilterDialog) {
        DateRangeDialog(
            title = "Filter by Date Range",
            isDeleteMode = false,
            initialStartMs = uiState.dateRangeStartMs,
            initialEndMs = uiState.dateRangeEndMs,
            onClearFilter = { viewModel.clearDateRangeFilter() },
            onConfirm = { start, end, label, _ ->
                viewModel.applyDateRangeFilter(start, end, label)
            },
            onDismiss = { viewModel.showDateFilterDialog(false) }
        )
    }

    if (uiState.showDateDeleteDialog) {
        DateRangeDialog(
            title = "Delete Logs",
            isDeleteMode = true,
            apps = uiState.filterApps,
            onCountMatches = { start, end, pkg -> viewModel.countInDateRange(start, end, pkg) },
            onConfirm = { start, end, label, pkg ->
                BiometricAuthUtils.authenticateForDeletion(
                    context = context,
                    title = "Delete Logs ($label)",
                    subtitle = "Verify fingerprint to delete logs in range"
                ) {
                    viewModel.deleteInDateRange(start, end, label, pkg)
                }
            },
            onDismiss = { viewModel.showDateDeleteDialog(false) }
        )
    }
}
