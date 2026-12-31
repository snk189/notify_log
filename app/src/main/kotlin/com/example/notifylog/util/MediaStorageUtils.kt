package com.example.notifylog.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.notifylog.data.model.NotificationItem
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object MediaStorageUtils {

    fun saveFileToDevice(
        context: Context,
        filePath: String,
        mediaType: String? = null,
        mimeType: String? = null,
        customName: String? = null,
        showToast: Boolean = true
    ): Boolean {
        return try {
            val srcFile = File(filePath)
            if (!srcFile.exists()) {
                if (showToast) Toast.makeText(context, "Media file not found", Toast.LENGTH_SHORT).show()
                return false
            }

            val ext = srcFile.extension.ifBlank {
                when (mediaType) {
                    "sticker" -> "webp"
                    "gif" -> "gif"
                    "video" -> "mp4"
                    "audio" -> "ogg"
                    "document" -> "pdf"
                    else -> "png"
                }
            }

            val effectiveMime = mimeType ?: when (ext.lowercase(Locale.ROOT)) {
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "mp4" -> "video/mp4"
                "ogg", "opus" -> "audio/ogg"
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                "pdf" -> "application/pdf"
                else -> "application/octet-stream"
            }

            val baseName = customName?.replace(Regex("[^a-zA-Z0-9._-]"), "_")?.take(40)
            val filename = if (!baseName.isNullOrBlank() && baseName.contains('.')) {
                baseName
            } else {
                "NotifyLog_${mediaType ?: "media"}_${System.currentTimeMillis()}.$ext"
            }

            val resolver = context.contentResolver
            val collectionUri: Uri
            val relPath: String

            when {
                effectiveMime.startsWith("video/") -> {
                    collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    relPath = Environment.DIRECTORY_MOVIES + "/NotifyLog"
                }
                effectiveMime.startsWith("audio/") -> {
                    collectionUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    relPath = Environment.DIRECTORY_MUSIC + "/NotifyLog"
                }
                effectiveMime.startsWith("image/") -> {
                    collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    relPath = Environment.DIRECTORY_PICTURES + "/NotifyLog"
                }
                else -> {
                    collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Files.getContentUri("external")
                    }
                    relPath = Environment.DIRECTORY_DOWNLOADS + "/NotifyLog"
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, effectiveMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(collectionUri, values) ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(srcFile).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "NotifyLog")
                if (!publicDir.exists()) publicDir.mkdirs()
                val dest = File(publicDir, filename)
                FileInputStream(srcFile).use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
            }

            if (showToast) {
                Toast.makeText(context, "Saved to $relPath", Toast.LENGTH_SHORT).show()
            }
            true
        } catch (e: Exception) {
            if (showToast) {
                Toast.makeText(context, "Save failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
            false
        }
    }

    fun shareFile(context: Context, filePath: String, mimeType: String?, title: String) {
        try {
            val file = File(filePath)
            if (!file.exists()) {
                Toast.makeText(context, "File not found", Toast.LENGTH_SHORT).show()
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Media"))
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot share: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun openFileExternally(context: Context, filePath: String, mimeType: String?) {
        try {
            val file = File(filePath)
            if (!file.exists()) {
                Toast.makeText(context, "File not found", Toast.LENGTH_SHORT).show()
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "No viewer app found for this file", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportLogsToDownloads(context: Context, items: List<NotificationItem>): Boolean {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val sb = StringBuilder()
            sb.appendLine("NotifyLog Export - ${sdf.format(Date())}")
            sb.appendLine("Total Entries: ${items.size}")
            sb.appendLine("==================================================")
            for (item in items) {
                sb.appendLine("[${sdf.format(Date(item.timestamp))}] ${item.appName} (${item.packageName})")
                sb.appendLine("Sender/Title: ${item.title}")
                if (item.isDeletedMessage) sb.appendLine("Status: DELETED IN CHAT")
                if (!item.mediaType.isNullOrBlank()) {
                    sb.appendLine("Media: ${item.mediaType} ${item.mediaName ?: ""} ${item.mediaMeta ?: ""}")
                }
                sb.appendLine("Message: ${item.text}")
                sb.appendLine("--------------------------------------------------")
            }

            val filename = "NotifyLog_Export_${System.currentTimeMillis()}.txt"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, filename)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NotifyLog")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(sb.toString().toByteArray(Charsets.UTF_8))
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "NotifyLog")
                if (!dir.exists()) dir.mkdirs()
                File(dir, filename).writeText(sb.toString(), Charsets.UTF_8)
            }
            Toast.makeText(context, "Exported ${items.size} logs to Downloads/NotifyLog", Toast.LENGTH_LONG).show()
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    /**
     * Scans local WhatsApp Media folders (if user granted storage access & downloaded the file in WhatsApp)
     * so the user can inspect/play/view files right inside NotifyLog without opening WhatsApp chats.
     */
    fun findMatchingWhatsAppLocalFile(context: Context, item: NotificationItem): File? {
        if (!PermissionUtils.hasMediaReadPermission(context)) return null
        val root = Environment.getExternalStorageDirectory() ?: return null

        val waRoots = listOf(
            File(root, "Android/media/com.whatsapp/WhatsApp/Media"),
            File(root, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media"),
            File(root, "WhatsApp/Media")
        ).filter { it.exists() && it.isDirectory }

        if (waRoots.isEmpty()) return null

        val subDirs = when (item.mediaType) {
            "photo" -> listOf("WhatsApp Images")
            "sticker" -> listOf("WhatsApp Stickers")
            "gif" -> listOf("WhatsApp Animated Gifs")
            "video" -> listOf("WhatsApp Video")
            "audio" -> listOf("WhatsApp Voice Notes", "WhatsApp Audio")
            "document" -> listOf("WhatsApp Documents")
            else -> listOf(
                "WhatsApp Images",
                "WhatsApp Video",
                "WhatsApp Documents",
                "WhatsApp Stickers",
                "WhatsApp Animated Gifs",
                "WhatsApp Voice Notes",
                "WhatsApp Audio"
            )
        }

        val targetName = item.mediaName?.takeIf { it.contains('.') }
        var bestFile: File? = null
        var bestDelta = 600_000L // within 10 minutes of notification

        for (waRoot in waRoots) {
            for (sub in subDirs) {
                val dir = File(waRoot, sub)
                if (!dir.exists() || !dir.isDirectory) continue

                val filesToScan = mutableListOf<File>()
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && !f.name.startsWith(".")) {
                        filesToScan.add(f)
                    } else if (f.isDirectory && !f.name.equals("Sent", ignoreCase = true)) {
                        // Scan Private/ and Voice Notes date subfolders
                        f.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.let { filesToScan.addAll(it) }
                    }
                }

                for (f in filesToScan) {
                    if (targetName != null && f.name.equals(targetName, ignoreCase = true)) {
                        return f
                    }
                    val delta = abs(f.lastModified() - item.timestamp)
                    if (delta < bestDelta) {
                        bestDelta = delta
                        bestFile = f
                    }
                }
            }
        }
        if (bestFile != null) return bestFile

        // Scoped Storage fallback: query MediaStore for WhatsApp media matching filename or timestamp
        return findViaMediaStore(context, item, targetName, bestDelta)
    }

    private fun findViaMediaStore(
        context: Context,
        item: NotificationItem,
        targetName: String?,
        maxDeltaMs: Long
    ): File? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val uris = when (item.mediaType) {
            "video" -> listOf(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            "audio" -> listOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            "document" -> listOf(MediaStore.Downloads.EXTERNAL_CONTENT_URI, MediaStore.Files.getContentUri("external"))
            else -> listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        }
        val projection = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        var bestFile: File? = null
        var bestDelta = maxDeltaMs

        for (uri in uris) {
            try {
                context.contentResolver.query(
                    uri,
                    projection,
                    "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                    arrayOf("%WhatsApp%"),
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    var checked = 0
                    while (cursor.moveToNext() && checked < 60) {
                        checked++
                        val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                        val path = if (dataIdx != -1) cursor.getString(dataIdx) else null
                        val modSec = if (modIdx != -1) cursor.getLong(modIdx) else 0L
                        val file = path?.let { File(it) }?.takeIf { it.exists() && it.canRead() } ?: continue

                        if (targetName != null && name.equals(targetName, ignoreCase = true)) {
                            return file
                        }
                        val delta = abs(modSec * 1000L - item.timestamp)
                        if (delta < bestDelta) {
                            bestDelta = delta
                            bestFile = file
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return bestFile
    }
}
