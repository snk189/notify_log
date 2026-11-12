package com.example.notifylog.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.util.DateUtils
import com.example.notifylog.util.MediaExtractor
import com.example.notifylog.util.MediaStorageUtils
import java.io.File

@Composable
fun NotificationDetailDialog(
    item: NotificationItem,
    onDismiss: () -> Unit,
    onOpenMediaViewer: (NotificationItem) -> Unit = {},
    onSaveMedia: (NotificationItem) -> Unit = {},
    onLinkWhatsAppMedia: (NotificationItem) -> Unit = {}
) {
    val context = LocalContext.current
    val hasMediaFile = remember(item.mediaUri) {
        !item.mediaUri.isNullOrBlank() && File(item.mediaUri).exists()
    }
    val isRisky = remember(item.mediaName, item.text) {
        MediaExtractor.isRiskyDocument(item.mediaName, item.text)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconBadge(
                    packageName = item.packageName,
                    appName = item.appName,
                    size = 36.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = item.appName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = item.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (item.isDeletedMessage) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Deleted in chat by sender — original captured content preserved below.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text(
                    text = "Time",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = DateUtils.formatFullDateTime(item.timestamp),
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Sender / Title",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge
                )

                if (item.text.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Message",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                if (!item.subText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Sub Text",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = item.subText,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (!item.mediaType.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    MediaTypeBadge(
                        mediaType = item.mediaType,
                        isSaved = item.isSavedToDevice,
                        isRisky = isRisky
                    )
                }

                if (hasMediaFile && item.mediaUri != null) {
                    val path = item.mediaUri
                    Spacer(modifier = Modifier.height(12.dp))

                    when {
                        isPlayableAudioFile(path) -> {
                            InlineAudioPlayerBar(
                                filePath = path,
                                title = item.mediaName ?: "Audio",
                                meta = item.mediaMeta
                            )
                        }
                        isPdfFile(path) || (item.mediaType == "document" && !isVisualImageFile(path)) -> {
                            DocumentOrPendingMediaCard(
                                item = item,
                                onFindLocalWhatsApp = { onLinkWhatsAppMedia(item) },
                                onOpenPreview = { onOpenMediaViewer(item) },
                                onSave = { onSaveMedia(item) }
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { onOpenMediaViewer(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedOrStaticImagePreview(
                                    filePath = path,
                                    isSticker = item.mediaType == "sticker",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(220.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                            ) {
                                OutlinedButton(
                                    onClick = { MediaStorageUtils.shareFile(context, path, item.mediaMimeType, item.title) }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Share")
                                }
                                FilledTonalButton(onClick = { onSaveMedia(item) }) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (item.isSavedToDevice) "Saved" else "Save")
                                }
                            }
                        }
                    }
                } else if (!item.mediaType.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    DocumentOrPendingMediaCard(
                        item = item,
                        onFindLocalWhatsApp = { onLinkWhatsAppMedia(item) },
                        onOpenPreview = { onOpenMediaViewer(item) },
                        onSave = { onSaveMedia(item) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
