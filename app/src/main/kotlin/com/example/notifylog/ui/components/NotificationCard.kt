package com.example.notifylog.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.util.DateUtils
import com.example.notifylog.util.MediaExtractor
import com.example.notifylog.util.MediaStorageUtils
import com.example.notifylog.util.MessageClassifier
import com.example.notifylog.util.MessageKind
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationCard(
    item: NotificationItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onToggleBookmark: () -> Unit = {},
    onMediaClick: ((NotificationItem) -> Unit)? = null,
    onSaveMedia: ((NotificationItem) -> Unit)? = null,
    onLinkWhatsAppMedia: ((NotificationItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasMediaFile = remember(item.mediaUri) {
        !item.mediaUri.isNullOrBlank() && File(item.mediaUri).exists()
    }
    val isRisky = remember(item.mediaName, item.text) {
        MediaExtractor.isRiskyDocument(item.mediaName, item.text)
    }
    val messageKind = remember(item.text, item.subText, item.isDeletedMessage) {
        MessageClassifier.classify(item)
    }
    val replyDetails = remember(item.text, item.subText) {
        MessageClassifier.extractReplyDetails(item.text, item.subText)
    }
    val links = remember(item.text) {
        MessageClassifier.extractLinks(item.text)
    }
    val hasLinks = links.isNotEmpty()

    val reactionAccent = Color(0xFFB366FF)
    val replyAccent = Color(0xFF00BFA5)
    val replyToMeAccent = Color(0xFF00E5FF)

    val cardBorder = when {
        messageKind == MessageKind.DELETED -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.error)
        messageKind == MessageKind.REACTION -> BorderStroke(1.dp, reactionAccent.copy(alpha = 0.65f))
        replyDetails.isReplyToMe -> BorderStroke(1.5.dp, replyToMeAccent.copy(alpha = 0.85f))
        messageKind == MessageKind.REPLY -> BorderStroke(1.dp, replyAccent.copy(alpha = 0.65f))
        else -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }

    val cardContainerColor = when {
        messageKind == MessageKind.DELETED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
        messageKind == MessageKind.REACTION -> reactionAccent.copy(alpha = 0.12f)
        replyDetails.isReplyToMe -> replyToMeAccent.copy(alpha = 0.16f)
        messageKind == MessageKind.REPLY -> replyAccent.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = cardBorder,
        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (item.isDeletedMessage) 3.dp else 1.dp)
    ) {
        if (item.isDeletedMessage) {
            Surface(
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "DELETED BY SENDER IN CHAT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onError,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconBadge(
                    packageName = item.packageName,
                    appName = item.appName,
                    size = 34.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.appName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.isGroup) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Group",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (item.isDeletedMessage) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Deleted",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        } else if (messageKind == MessageKind.REACTION) {
                            Surface(
                                color = reactionAccent.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Reaction",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = reactionAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        } else if (replyDetails.isReplyToMe) {
                            Surface(
                                color = replyToMeAccent.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Replied to You",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = replyToMeAccent,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        } else if (messageKind == MessageKind.REPLY) {
                            Surface(
                                color = replyAccent.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Reply",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = replyAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (hasLinks) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Link",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = DateUtils.formatRelativeTime(item.timestamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (links.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val rawUrl = links.first()
                            val openUrl = if (rawUrl.startsWith("http", ignoreCase = true)) rawUrl else "https://$rawUrl"
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(openUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            } catch (_: Exception) {
                                Toast.makeText(context, "Cannot open link", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open Link",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (item.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Star",
                        tint = if (item.isBookmarked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Notification", "${item.title}: ${item.text}")
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (item.text.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!item.mediaType.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                MediaTypeBadge(
                    mediaType = item.mediaType,
                    isSaved = item.isSavedToDevice,
                    isRisky = isRisky
                )
            }

            if (hasMediaFile && item.mediaUri != null) {
                val path = item.mediaUri
                Spacer(modifier = Modifier.height(10.dp))

                when {
                    isPlayableAudioFile(path) -> {
                        InlineAudioPlayerBar(
                            filePath = path,
                            title = item.mediaName ?: "Voice / Audio",
                            meta = item.mediaMeta
                        )
                    }
                    isPdfFile(path) || (item.mediaType == "document" && !isVisualImageFile(path)) -> {
                        DocumentOrPendingMediaCard(
                            item = item,
                            onFindLocalWhatsApp = { onLinkWhatsAppMedia?.invoke(item) },
                            onOpenPreview = { onMediaClick?.invoke(item) },
                            onSave = { onSaveMedia?.invoke(item) }
                        )
                    }
                    else -> {
                        val isSticker = item.mediaType == "sticker"
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isSticker) 150.dp else 190.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSticker) MaterialTheme.colorScheme.surfaceContainerHigh
                                    else Color(0xFF0E1225)
                                )
                                .clickable { onMediaClick?.invoke(item) },
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedOrStaticImagePreview(
                                filePath = path,
                                isSticker = isSticker,
                                contentScale = if (isSticker) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isSticker) 150.dp else 190.dp)
                                    .padding(if (isSticker) 12.dp else 0.dp)
                            )

                            if (item.mediaType == "video" && !isPlayableVideoFile(path)) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PlayCircleFilled,
                                        contentDescription = "Video preview",
                                        tint = Color.White,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                item.mediaMeta?.let { dur ->
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.68f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = "Preview • $dur",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    MediaStorageUtils.shareFile(context, path, item.mediaMimeType, item.title)
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share")
                            }
                            FilledTonalButton(
                                onClick = { onSaveMedia?.invoke(item) }
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (item.isSavedToDevice) "Saved" else "Save")
                            }
                        }
                    }
                }
            } else if (item.mediaType in listOf("document", "audio", "video", "sticker", "photo", "gif")) {
                // Notification had a media indicator (e.g. document/voice note/video) with no inline bitmap because auto-download is OFF
                Spacer(modifier = Modifier.height(10.dp))
                DocumentOrPendingMediaCard(
                    item = item,
                    onFindLocalWhatsApp = { onLinkWhatsAppMedia?.invoke(item) },
                    onOpenPreview = { onMediaClick?.invoke(item) },
                    onSave = { onSaveMedia?.invoke(item) }
                )
            }
        }
    }
}
