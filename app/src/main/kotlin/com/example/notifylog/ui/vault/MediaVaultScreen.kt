package com.example.notifylog.ui.vault

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.prefs.AppPreferences
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.ui.components.AnimatedOrStaticImagePreview
import com.example.notifylog.ui.components.DocumentOrPendingMediaCard
import com.example.notifylog.ui.components.FullscreenMediaViewerDialog
import com.example.notifylog.ui.components.InlineAudioPlayerBar
import com.example.notifylog.ui.components.MediaTypeBadge
import com.example.notifylog.ui.components.NotificationDetailDialog
import com.example.notifylog.util.ContactTrustUtils
import com.example.notifylog.util.DateUtils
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

data class MediaVaultUiState(
    val isLoading: Boolean = true,
    val isScanningWhatsApp: Boolean = false,
    val items: List<NotificationItem> = emptyList(),
    val selectedType: String? = null, // null = all
    val isAutoSaveEnabled: Boolean = false,
    val previewItem: NotificationItem? = null,
    val detailItem: NotificationItem? = null
)

class MediaVaultViewModel(private val context: Context) : ViewModel() {

    private val repository = NotificationRepository.getInstance(context)
    private val prefs = AppPreferences.getInstance(context)

    private val _uiState = MutableStateFlow(MediaVaultUiState())
    val uiState: StateFlow<MediaVaultUiState> = _uiState.asStateFlow()

    init {
        loadPrefs()
        loadMedia()
        viewModelScope.launch {
            repository.changes.collectLatest {
                loadMedia(silent = true)
            }
        }
    }

    fun loadPrefs() {
        _uiState.update { it.copy(isAutoSaveEnabled = prefs.isAutoSaveMediaEnabled) }
    }

    fun toggleAutoSave() {
        val next = !prefs.isAutoSaveMediaEnabled
        prefs.isAutoSaveMediaEnabled = next
        _uiState.update { it.copy(isAutoSaveEnabled = next) }
        Toast.makeText(
            context,
            if (next) "Auto-Save Media enabled" else "Auto-Save Media disabled",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun selectType(type: String?) {
        _uiState.update {
            val toggled = if (it.selectedType == type) null else type
            it.copy(selectedType = toggled)
        }
        loadMedia()
    }

    fun loadMedia(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent && _uiState.value.items.isEmpty()) {
                _uiState.update { it.copy(isLoading = true) }
            }
            val type = _uiState.value.selectedType
            val fetched = repository.getNotifications(
                limit = 400,
                mediaOnly = true,
                mediaTypeFilter = type
            )
            val currentPreview = _uiState.value.previewItem?.let { p -> fetched.firstOrNull { it.id == p.id } ?: p }
            val currentDetail = _uiState.value.detailItem?.let { d -> fetched.firstOrNull { it.id == d.id } ?: d }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    items = fetched,
                    previewItem = currentPreview,
                    detailItem = currentDetail
                )
            }
        }
    }

    fun setPreviewItem(item: NotificationItem?) {
        _uiState.update { it.copy(previewItem = item) }
    }

    fun setDetailItem(item: NotificationItem?) {
        _uiState.update { it.copy(detailItem = item) }
    }

    fun saveMedia(item: NotificationItem) {
        val path = item.mediaUri ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                MediaStorageUtils.saveFileToDevice(
                    context = context,
                    filePath = path,
                    mediaType = item.mediaType,
                    mimeType = item.mediaMimeType,
                    customName = item.mediaName,
                    showToast = true
                )
            }
            if (ok) {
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
                "Grant All Files / Media access in Settings to link local WhatsApp files.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        viewModelScope.launch {
            val matched = withContext(Dispatchers.IO) {
                MediaStorageUtils.findMatchingWhatsAppLocalFile(context, item)
            }
            if (matched != null) {
                val cached = withContext(Dispatchers.IO) {
                    val dir = File(context.filesDir, "media").apply { mkdirs() }
                    val ext = matched.extension.lowercase().ifBlank { "bin" }
                    val dest = File(dir, "wa_linked_${item.id}.$ext")
                    matched.copyTo(dest, overwrite = true)
                    dest
                }
                val mime = when (cached.extension.lowercase()) {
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
                    mediaUri = cached.absolutePath,
                    mediaType = item.mediaType,
                    mediaMimeType = mime,
                    mediaName = matched.name
                )
                Toast.makeText(context, "Linked ${matched.name}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    context,
                    "File not downloaded in WhatsApp storage yet.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun scanPendingWhatsAppMedia() {
        if (!PermissionUtils.hasMediaReadPermission(context)) {
            Toast.makeText(
                context,
                "Grant Media or All Files permission in Settings first.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningWhatsApp = true) }
            val items = _uiState.value.items.filter {
                it.packageName.contains("whatsapp", ignoreCase = true) &&
                    ContactTrustUtils.isSenderTrustedForMedia(context, it.title, isGroup = it.isGroup) &&
                    (it.mediaUri == null || it.mediaUri.endsWith(".jpg") && it.mediaType in listOf("video", "document", "sticker"))
            }
            var linkedCount = 0
            withContext(Dispatchers.IO) {
                for (item in items) {
                    val matched = MediaStorageUtils.findMatchingWhatsAppLocalFile(context, item) ?: continue
                    val dir = File(context.filesDir, "media").apply { mkdirs() }
                    val ext = matched.extension.lowercase().ifBlank { "bin" }
                    val dest = File(dir, "wa_linked_${item.id}.$ext")
                    matched.copyTo(dest, overwrite = true)
                    repository.updateMediaAttachment(
                        id = item.id,
                        mediaUri = dest.absolutePath,
                        mediaType = item.mediaType,
                        mediaMimeType = item.mediaMimeType,
                        mediaName = matched.name
                    )
                    linkedCount++
                }
            }
            _uiState.update { it.copy(isScanningWhatsApp = false) }
            Toast.makeText(
                context,
                if (linkedCount > 0) "Linked $linkedCount WhatsApp media file(s)" else "No new downloaded WhatsApp files matched",
                Toast.LENGTH_SHORT
            ).show()
            loadMedia(silent = true)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaVaultScreen(
    viewModel: MediaVaultViewModel,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadPrefs()
                viewModel.loadMedia(silent = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                            text = "Media Vault",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${uiState.items.size} captured files",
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
                                text = if (uiState.isAutoSaveEnabled) "Auto-Save" else "Manual",
                                style = MaterialTheme.typography.labelSmall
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
                            }
                        ),
                        border = null
                    )
                    IconButton(
                        onClick = {
                            if (PermissionUtils.hasMediaReadPermission(context)) {
                                viewModel.scanPendingWhatsAppMedia()
                            } else {
                                onOpenSettings()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Scan WhatsApp Local Media"
                        )
                    }
                    IconButton(onClick = { viewModel.loadMedia() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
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
            // Type Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.selectedType == null,
                    onClick = { viewModel.selectType(null) },
                    leadingIcon = { Icon(Icons.Default.PhotoLibrary, null, Modifier.size(16.dp)) },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = uiState.selectedType == "photo",
                    onClick = { viewModel.selectType("photo") },
                    leadingIcon = { Icon(Icons.Default.Image, null, Modifier.size(16.dp)) },
                    label = { Text("Photos") }
                )
                FilterChip(
                    selected = uiState.selectedType == "sticker",
                    onClick = { viewModel.selectType("sticker") },
                    leadingIcon = { Icon(Icons.Default.EmojiEmotions, null, Modifier.size(16.dp)) },
                    label = { Text("Stickers") }
                )
                FilterChip(
                    selected = uiState.selectedType == "gif",
                    onClick = { viewModel.selectType("gif") },
                    leadingIcon = { Icon(Icons.Default.GifBox, null, Modifier.size(16.dp)) },
                    label = { Text("GIFs") }
                )
                FilterChip(
                    selected = uiState.selectedType == "video",
                    onClick = { viewModel.selectType("video") },
                    leadingIcon = { Icon(Icons.Default.Videocam, null, Modifier.size(16.dp)) },
                    label = { Text("Videos") }
                )
                FilterChip(
                    selected = uiState.selectedType == "audio",
                    onClick = { viewModel.selectType("audio") },
                    leadingIcon = { Icon(Icons.Default.Audiotrack, null, Modifier.size(16.dp)) },
                    label = { Text("Audio") }
                )
                FilterChip(
                    selected = uiState.selectedType == "document",
                    onClick = { viewModel.selectType("document") },
                    leadingIcon = { Icon(Icons.Default.Description, null, Modifier.size(16.dp)) },
                    label = { Text("Docs") }
                )
            }

            if (uiState.isScanningWhatsApp) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Scanning WhatsApp Media folders for downloaded files...",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No captured media yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Photos, stickers, GIFs, video thumbnails, voice notes, and document alerts captured in notifications appear here for safe offline preview.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val visualItems = uiState.items.filter {
                    val fileExists = it.mediaUri != null && File(it.mediaUri).exists()
                    val isAudioFile = it.mediaType == "audio" && it.mediaUri?.lowercase()?.let { p ->
                        p.endsWith(".ogg") || p.endsWith(".opus") || p.endsWith(".mp3") || p.endsWith(".m4a") || p.endsWith(".aac")
                    } == true
                    val isPdfOrDocFile = it.mediaType == "document" && it.mediaUri?.lowercase()?.endsWith(".jpg") != true
                    fileExists && !isAudioFile && !isPdfOrDocFile
                }
                val nonVisualOrPendingItems = uiState.items.filter { item ->
                    visualItems.none { it.id == item.id }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visualItems, key = { "v_${it.id}" }) { item ->
                        MediaGridTile(
                            item = item,
                            onClick = { viewModel.setPreviewItem(item) },
                            onSave = { viewModel.saveMedia(item) },
                            onInfo = { viewModel.setDetailItem(item) }
                        )
                    }

                    items(
                        items = nonVisualOrPendingItems,
                        key = { "n_${it.id}" },
                        span = { GridItemSpan(2) }
                    ) { item ->
                        MediaRowCard(
                            item = item,
                            onPreview = { viewModel.setPreviewItem(item) },
                            onSave = { viewModel.saveMedia(item) },
                            onLinkWhatsApp = { viewModel.linkWhatsAppMedia(item) },
                            onInfo = { viewModel.setDetailItem(item) }
                        )
                    }
                }
            }
        }
    }

    uiState.detailItem?.let { item ->
        NotificationDetailDialog(
            item = item,
            onDismiss = { viewModel.setDetailItem(null) },
            onOpenMediaViewer = { media ->
                viewModel.setDetailItem(null)
                viewModel.setPreviewItem(media)
            },
            onSaveMedia = { viewModel.saveMedia(it) },
            onLinkWhatsAppMedia = { viewModel.linkWhatsAppMedia(it) }
        )
    }

    uiState.previewItem?.let { item ->
        FullscreenMediaViewerDialog(
            item = item,
            onDismiss = { viewModel.setPreviewItem(null) },
            onSave = { viewModel.saveMedia(item) },
            onShare = {
                item.mediaUri?.let { path ->
                    MediaStorageUtils.shareFile(
                        context = context,
                        filePath = path,
                        mimeType = item.mediaMimeType,
                        title = item.mediaName ?: "Share Media"
                    )
                }
            }
        )
    }
}

@Composable
private fun MediaGridTile(
    item: NotificationItem,
    onClick: () -> Unit,
    onSave: () -> Unit,
    onInfo: () -> Unit
) {
    val filePath = item.mediaUri ?: return
    val isStickerOrGif = item.mediaType == "sticker" || item.mediaType == "gif" ||
        filePath.endsWith(".webp", true) || filePath.endsWith(".gif", true)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable { onClick() }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedOrStaticImagePreview(
                filePath = filePath,
                isSticker = isStickerOrGif,
                contentScale = if (item.mediaType == "sticker") ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (item.mediaType == "sticker") Color(0xFF141828) else Color.Black
                    )
            )

            // Gradient footer for readability
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.clickable { onInfo() }) {
                    Text(
                        text = item.title.ifBlank { item.appName },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = DateUtils.formatRelativeTime(item.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }

            // Type Badge top-left
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                MediaTypeBadge(mediaType = item.mediaType)
            }

            // Save icon top-right
            Surface(
                shape = CircleShape,
                color = if (item.isSavedToDevice) Color(0xFF0E7C6B).copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable { onSave() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (item.isSavedToDevice) Icons.Default.CheckCircle else Icons.Default.Download,
                        contentDescription = "Save",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (item.mediaType == "video") {
                Icon(
                    imageVector = Icons.Default.PlayCircleFilled,
                    contentDescription = "Play video",
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier
                        .size(44.dp)
                        .align(Alignment.Center)
                )
            }
        }
    }
}

@Composable
private fun MediaRowCard(
    item: NotificationItem,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onLinkWhatsApp: () -> Unit,
    onInfo: () -> Unit
) {
    val filePath = item.mediaUri
    val isAudio = item.mediaType == "audio" && filePath != null &&
        filePath.lowercase().let {
            it.endsWith(".ogg") || it.endsWith(".opus") || it.endsWith(".mp3") || it.endsWith(".m4a") || it.endsWith(".aac")
        }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onInfo() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title.ifBlank { item.appName },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.appName} • ${DateUtils.formatRelativeTime(item.timestamp)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                MediaTypeBadge(mediaType = item.mediaType)
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (isAudio && filePath != null) {
                InlineAudioPlayerBar(
                    filePath = filePath,
                    title = item.mediaName ?: "Voice / Audio Message",
                    meta = item.mediaMeta
                )
            } else {
                DocumentOrPendingMediaCard(
                    item = item,
                    onFindLocalWhatsApp = onLinkWhatsApp,
                    onOpenPreview = onPreview,
                    onSave = onSave
                )
            }
        }
    }
}
