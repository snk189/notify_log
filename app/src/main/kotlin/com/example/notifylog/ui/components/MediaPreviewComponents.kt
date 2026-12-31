package com.example.notifylog.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.widget.ImageView
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.util.DateUtils
import com.example.notifylog.util.MediaExtractor
import com.example.notifylog.util.MediaStorageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun MediaTypeBadge(
    mediaType: String?,
    isSaved: Boolean = false,
    isRisky: Boolean = false
) {
    if (mediaType.isNullOrBlank()) return
    val (label, icon, tint) = when (mediaType) {
        "sticker" -> Triple("Sticker", Icons.Default.EmojiEmotions, MaterialTheme.colorScheme.secondary)
        "gif" -> Triple("GIF", Icons.Default.GifBox, MaterialTheme.colorScheme.secondary)
        "video" -> Triple("Video", Icons.Default.Videocam, MaterialTheme.colorScheme.primary)
        "audio" -> Triple("Audio", Icons.Default.Audiotrack, MaterialTheme.colorScheme.primary)
        "document" -> Triple("Document", Icons.AutoMirrored.Filled.InsertDriveFile, MaterialTheme.colorScheme.tertiary)
        else -> Triple("Photo", Icons.Default.Image, MaterialTheme.colorScheme.primary)
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = tint.copy(alpha = 0.14f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp), tint = tint)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isSaved) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Saved",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        if (isRisky) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Caution",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

fun isPlayableVideoFile(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    val lower = path.lowercase(Locale.ROOT)
    return lower.endsWith(".mp4") || lower.endsWith(".3gp") || lower.endsWith(".mkv") || lower.endsWith(".webm")
}

fun isPlayableAudioFile(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    val lower = path.lowercase(Locale.ROOT)
    return lower.endsWith(".ogg") || lower.endsWith(".opus") || lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav") || lower.endsWith(".aac")
}

fun isPdfFile(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    return path.lowercase(Locale.ROOT).endsWith(".pdf")
}

fun isVisualImageFile(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    val lower = path.lowercase(Locale.ROOT)
    return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") || lower.endsWith(".gif")
}

private val mediaThumbCache = object : LruCache<String, ImageBitmap>(80) {}

private fun decodeSampledBitmap(path: String, maxDim: Int = 720): ImageBitmap? {
    mediaThumbCache.get(path)?.let { return it }
    val file = File(path)
    if (!file.exists()) return null
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sampleSize = 1
        val maxSide = maxOf(opts.outWidth, opts.outHeight)
        while (maxSide / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)?.asImageBitmap()
        if (bmp != null) mediaThumbCache.put(path, bmp)
        bmp
    } catch (_: Exception) {
        null
    }
}

@Composable
fun AnimatedOrStaticImagePreview(
    filePath: String,
    isSticker: Boolean,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val isVideo = remember(filePath) { isPlayableVideoFile(filePath) }
    val lower = remember(filePath) { filePath.lowercase(Locale.ROOT) }
    val mayAnimate = remember(lower) { lower.endsWith(".webp") || lower.endsWith(".gif") }

    if (isVideo) {
        val cached = remember(filePath) { mediaThumbCache.get("vid:$filePath") }
        val thumbBitmap by produceState<ImageBitmap?>(initialValue = cached, key1 = filePath) {
            if (value == null) {
                value = withContext(Dispatchers.IO) {
                    try {
                        val retriever = MediaMetadataRetriever()
                        retriever.setDataSource(filePath)
                        val frame = retriever.getFrameAtTime(0)?.asImageBitmap()
                        retriever.release()
                        if (frame != null) mediaThumbCache.put("vid:$filePath", frame)
                        frame
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        }
        Box(modifier = modifier.background(Color(0xFF0E1225)), contentAlignment = Alignment.Center) {
            thumbBitmap?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = "Video thumbnail",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = contentScale
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayCircleFilled,
                    contentDescription = "Play Video",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        return
    }

    if (mayAnimate && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val animatedDrawable by produceState<Drawable?>(initialValue = null, key1 = filePath) {
            value = withContext(Dispatchers.IO) {
                val file = File(filePath)
                if (file.exists()) {
                    try {
                        val source = ImageDecoder.createSource(file)
                        ImageDecoder.decodeDrawable(source)
                    } catch (_: Exception) {
                        null
                    }
                } else null
            }
        }

        val drawable = animatedDrawable
        if (drawable != null) {
            DisposableEffect(drawable) {
                if (drawable is AnimatedImageDrawable) {
                    drawable.start()
                }
                onDispose {
                    if (drawable is AnimatedImageDrawable) {
                        drawable.stop()
                    }
                }
            }
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = if (isSticker || contentScale == ContentScale.Fit) {
                            ImageView.ScaleType.FIT_CENTER
                        } else {
                            ImageView.ScaleType.CENTER_CROP
                        }
                        setImageDrawable(drawable)
                    }
                },
                update = { view ->
                    view.setImageDrawable(drawable)
                },
                modifier = modifier
            )
            return
        }
    }

    val cachedStatic = remember(filePath) { mediaThumbCache.get(filePath) }
    val bitmap by produceState<ImageBitmap?>(initialValue = cachedStatic, key1 = filePath) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                decodeSampledBitmap(filePath)
            }
        }
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = "Media preview",
            modifier = modifier,
            contentScale = if (isSticker) ContentScale.Fit else contentScale
        )
    }
}

@Composable
fun InlineAudioPlayerBar(
    filePath: String,
    title: String,
    meta: String?,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableIntStateOf(0) }
    var currentMs by remember { mutableIntStateOf(0) }

    val player = remember(filePath) {
        MediaPlayer().apply {
            try {
                setDataSource(filePath)
                prepare()
                durationMs = duration.coerceAtLeast(1)
            } catch (_: Exception) {
            }
        }
    }

    DisposableEffect(player) {
        player.setOnCompletionListener {
            isPlaying = false
            progress = 0f
            currentMs = 0
        }
        onDispose {
            try {
                if (player.isPlaying) player.stop()
                player.release()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            try {
                currentMs = player.currentPosition
                progress = (currentMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } catch (_: Exception) {
            }
            delay(150)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    try {
                        if (isPlaying) {
                            player.pause()
                            isPlaying = false
                        } else {
                            player.start()
                            isPlaying = true
                        }
                    } catch (_: Exception) {
                    }
                },
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = meta ?: formatMs(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "$min:${sec.toString().padStart(2, '0')}"
}

@Composable
fun DocumentOrPendingMediaCard(
    item: NotificationItem,
    onFindLocalWhatsApp: () -> Unit,
    onOpenPreview: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fileAvailable = !item.mediaUri.isNullOrBlank() && File(item.mediaUri).exists()
    val isRisky = remember(item.mediaName, item.text) {
        MediaExtractor.isRiskyDocument(item.mediaName, item.text)
    }

    val icon = when {
        item.mediaType == "document" && (item.mediaName?.endsWith(".pdf", true) == true || item.text.contains(".pdf", true)) ->
            Icons.Default.PictureAsPdf
        item.mediaType == "document" -> Icons.AutoMirrored.Filled.InsertDriveFile
        item.mediaType == "audio" -> Icons.Default.Audiotrack
        item.mediaType == "video" -> Icons.Default.Videocam
        else -> Icons.Default.Image
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isRisky) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isRisky) MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isRisky) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.mediaName ?: "Attachment",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = buildString {
                        item.mediaMeta?.let { append("$it • ") }
                        if (fileAvailable) {
                            append("Ready to preview safely")
                        } else {
                            append("Kept undownloaded in WhatsApp")
                        }
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isRisky) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Security notice: Potentially dangerous file extension. Auto-download blocked this file from entering your device.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                if (!fileAvailable) {
                    OutlinedButton(onClick = onFindLocalWhatsApp) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Link WhatsApp File")
                    }
                } else {
                    FilledTonalButton(onClick = onOpenPreview) {
                        Text("Preview")
                    }
                    Button(onClick = onSave) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (item.isSavedToDevice) "Saved" else "Save")
                    }
                }
            }
        }
    }
}

@Composable
fun FullscreenMediaViewerDialog(
    item: NotificationItem,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    val filePath = item.mediaUri ?: return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070914))
        ) {
            when {
                isPdfFile(filePath) -> {
                    PdfViewerContent(filePath = filePath, modifier = Modifier.fillMaxSize().padding(top = 72.dp, bottom = 84.dp))
                }
                isPlayableVideoFile(filePath) -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 72.dp, bottom = 84.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoPath(filePath)
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = false
                                        start()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                isPlayableAudioFile(filePath) -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        InlineAudioPlayerBar(
                            filePath = filePath,
                            title = item.mediaName ?: item.title,
                            meta = item.mediaMeta
                        )
                    }
                }
                else -> {
                    var scale by remember { mutableFloatStateOf(1f) }
                    var offset by remember { mutableStateOf(Offset.Zero) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.2f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else {
                                            scale = 2.5f
                                        }
                                    }
                                )
                            }
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                                    scale = newScale
                                    if (newScale > 1f) {
                                        offset += pan
                                    } else {
                                        offset = Offset.Zero
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedOrStaticImagePreview(
                                filePath = filePath,
                                isSticker = item.mediaType == "sticker",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                            )
                        }
                    }
                }
            }

            // Top overlay bar
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.appName} • ${DateUtils.formatFullDateTime(item.timestamp)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        if (item.mediaType == "video" && !isPlayableVideoFile(filePath)) {
                            Text(
                                text = "Video preview thumbnail (full video kept undownloaded in WhatsApp)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF14E8B6)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }

            // Bottom overlay action bar
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    OutlinedButton(
                        onClick = onShare,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }

                    if (isPdfFile(filePath) || isPlayableVideoFile(filePath) || item.mediaType == "document") {
                        OutlinedButton(
                            onClick = {
                                MediaStorageUtils.openFileExternally(context, filePath, item.mediaMimeType)
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open")
                        }
                    }

                    Button(onClick = onSave) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (item.isSavedToDevice) "Saved" else "Save File")
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfViewerContent(
    filePath: String,
    modifier: Modifier = Modifier
) {
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(filePath, pageIndex) {
        withContext(Dispatchers.IO) {
            try {
                val file = File(filePath)
                if (!file.exists()) return@withContext
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageCount = renderer.pageCount
                        if (pageCount > 0) {
                            val safeIndex = pageIndex.coerceIn(0, pageCount - 1)
                            renderer.openPage(safeIndex).use { page ->
                                val bmp = Bitmap.createBitmap(
                                    (page.width * 2).coerceAtMost(2000),
                                    (page.height * 2).coerceAtMost(2800),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                renderedBitmap = bmp
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (pageCount > 1) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                IconButton(
                    onClick = { if (pageIndex > 0) pageIndex-- },
                    enabled = pageIndex > 0
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous", tint = Color.White)
                }
                Text(
                    text = "Page ${pageIndex + 1} of $pageCount",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
                IconButton(
                    onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                    enabled = pageIndex < pageCount - 1
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next", tint = Color.White)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = renderedBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF Page",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text("Rendering PDF safely...", color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}
