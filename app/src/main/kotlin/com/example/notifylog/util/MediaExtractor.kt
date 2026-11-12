package com.example.notifylog.util

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.util.Log
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class ExtractedMedia(
    val mediaUri: String? = null,
    val mediaType: String? = null,      // photo, sticker, gif, video, audio, document, thumbnail
    val mediaMimeType: String? = null,
    val mediaName: String? = null,
    val mediaMeta: String? = null
)

object MediaExtractor {

    private const val TAG = "MediaExtractor"

    private val RISKY_EXTENSIONS = setOf(
        "apk", "exe", "bat", "cmd", "sh", "vbs", "js", "jar", "msi", "scr", "ps1", "hta", "html", "htm"
    )

    private val DOC_EXTENSION_REGEX = Regex(
        """([^\s/\\]+\.(pdf|docx?|xlsx?|pptx?|txt|csv|zip|rar|7z|apk|exe|html?|json|xml|rtf|odt|mp3|wav|m4a|ogg|opus|mp4|mkv|webp|gif))""",
        RegexOption.IGNORE_CASE
    )

    private val DURATION_REGEX = Regex("""\((\d+:\d{2})\)""")

    fun isRiskyDocument(name: String?, text: String?): Boolean {
        val combined = listOfNotNull(name, text).joinToString(" ").lowercase(Locale.ROOT)
        return RISKY_EXTENSIONS.any { ext ->
            combined.contains(".$ext")
        }
    }

    fun extractFromNotification(
        context: Context,
        notification: Notification,
        packageName: String,
        text: String
    ): ExtractedMedia {
        val extras = notification.extras ?: return ExtractedMedia()
        val hint = parseMediaHintFromText(text)

        // 1. Check MessagingStyle EXTRA_MESSAGES & EXTRA_HISTORIC_MESSAGES for content URIs
        val uriResult = extractFromMessagingBundles(context, extras, packageName, hint)
        if (uriResult != null) {
            return uriResult
        }

        // 2. Check EXTRA_PICTURE (BigPictureStyle)
        val pictureBitmap = extractBitmap(context, extras, NotificationCompat.EXTRA_PICTURE)
            ?: extractBitmap(context, extras, "android.pictureIcon")
        if (pictureBitmap != null) {
            val type = hint.mediaType ?: "photo"
            val savedPath = saveBitmapPng(context, pictureBitmap, packageName, type)
            if (savedPath != null) {
                return ExtractedMedia(
                    mediaUri = savedPath,
                    mediaType = type,
                    mediaMimeType = "image/png",
                    mediaName = hint.mediaName ?: defaultNameForType(type),
                    mediaMeta = hint.mediaMeta
                )
            }
        }

        // 3. Check WearableExtender background image
        try {
            val wearableBg: Bitmap? = NotificationCompat.WearableExtender(notification).background
            if (wearableBg != null) {
                val type = hint.mediaType ?: "photo"
                val savedPath = saveBitmapPng(context, wearableBg, packageName, type)
                if (savedPath != null) {
                    return ExtractedMedia(
                        mediaUri = savedPath,
                        mediaType = type,
                        mediaMimeType = "image/png",
                        mediaName = hint.mediaName ?: defaultNameForType(type),
                        mediaMeta = hint.mediaMeta
                    )
                }
            }
        } catch (_: Exception) {
        }

        // 4. Check EXTRA_LARGE_ICON_BIG or EXTRA_LARGE_ICON when the message indicates media
        if (hint.mediaType != null) {
            val largeBitmap = extractBitmap(context, extras, NotificationCompat.EXTRA_LARGE_ICON_BIG)
                ?: extractBitmap(context, extras, NotificationCompat.EXTRA_LARGE_ICON)
            if (largeBitmap != null) {
                val savedPath = saveBitmapPng(context, largeBitmap, packageName, hint.mediaType)
                if (savedPath != null) {
                    return ExtractedMedia(
                        mediaUri = savedPath,
                        mediaType = hint.mediaType,
                        mediaMimeType = "image/png",
                        mediaName = hint.mediaName ?: defaultNameForType(hint.mediaType),
                        mediaMeta = hint.mediaMeta
                    )
                }
            }

            // Even without a bitmap (e.g. Document or Voice note with auto-download OFF), preserve media metadata!
            return hint
        }

        return ExtractedMedia()
    }

    private fun extractFromMessagingBundles(
        context: Context,
        extras: Bundle,
        packageName: String,
        hint: ExtractedMedia
    ): ExtractedMedia? {
        val keys = listOf(NotificationCompat.EXTRA_MESSAGES, NotificationCompat.EXTRA_HISTORIC_MESSAGES)
        for (key in keys) {
            val rawArray = getParcelableArrayCompat(extras, key) ?: continue
            // Iterate backwards so the newest message with media wins
            for (i in rawArray.indices.reversed()) {
                val bundle = rawArray[i] as? Bundle ?: continue
                val uri = getParcelableCompat<Uri>(bundle, "uri") ?: continue
                val mimeType = bundle.getString("type")
                    ?: context.contentResolver.getType(uri)
                    ?: hint.mediaMimeType

                val detectedType = classifyType(mimeType, hint.mediaType, uri.toString())
                val ext = extensionForMime(mimeType, detectedType)
                val savedPath = copyContentUriToInternal(context, uri, packageName, detectedType, ext)
                if (savedPath != null) {
                    return ExtractedMedia(
                        mediaUri = savedPath,
                        mediaType = detectedType,
                        mediaMimeType = mimeType ?: defaultMimeForType(detectedType),
                        mediaName = hint.mediaName ?: defaultNameForType(detectedType),
                        mediaMeta = hint.mediaMeta
                    )
                }
            }
        }
        return null
    }

    private fun copyContentUriToInternal(
        context: Context,
        uri: Uri,
        packageName: String,
        type: String,
        ext: String
    ): String? {
        return try {
            val mediaDir = File(context.filesDir, "notification_media")
            if (!mediaDir.exists()) mediaDir.mkdirs()
            val safePkg = packageName.replace(".", "_")
            val file = File(mediaDir, "${safePkg}_${type}_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (file.exists() && file.length() > 0) file.absolutePath else {
                file.delete()
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read notification URI $uri: ${e.message}")
            null
        }
    }

    private fun saveBitmapPng(
        context: Context,
        bitmap: Bitmap,
        packageName: String,
        type: String
    ): String? {
        return try {
            val mediaDir = File(context.filesDir, "notification_media")
            if (!mediaDir.exists()) mediaDir.mkdirs()
            val safePkg = packageName.replace(".", "_")
            val file = File(mediaDir, "${safePkg}_${type}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            if (file.exists() && file.length() > 0) file.absolutePath else null
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving bitmap", e)
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun extractBitmap(context: Context, extras: Bundle, key: String): Bitmap? {
        if (!extras.containsKey(key)) return null
        val value = extras.get(key) ?: return null
        return when {
            value is Bitmap -> value
            value is Icon -> {
                val drawable = value.loadDrawable(context)
                if (drawable is BitmapDrawable) drawable.bitmap else null
            }
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    private fun getParcelableArrayCompat(bundle: Bundle, key: String): Array<Parcelable>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelableArray(key, Parcelable::class.java)
        } else {
            bundle.getParcelableArray(key)
        }
    }

    @Suppress("DEPRECATION")
    private inline fun <reified T : Parcelable> getParcelableCompat(bundle: Bundle, key: String): T? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelable(key, T::class.java)
        } else {
            bundle.getParcelable(key) as? T
        }
    }

    fun parseMediaHintFromText(text: String): ExtractedMedia {
        if (text.isBlank()) return ExtractedMedia()
        val lower = text.lowercase(Locale.ROOT)
        val durationMatch = DURATION_REGEX.find(text)?.groupValues?.getOrNull(1)
        val docMatch = DOC_EXTENSION_REGEX.find(text)?.groupValues?.getOrNull(1)

        return when {
            text.contains("💟") || lower.contains("sticker") ->
                ExtractedMedia(mediaType = "sticker", mediaName = "Sticker")
            text.contains("🎞") || lower.startsWith("gif") || lower.contains("🎞️ gif") || lower.contains(" gif") ->
                ExtractedMedia(mediaType = "gif", mediaName = "GIF")
            text.contains("🎥") || text.contains("📹") || lower.startsWith("video") || lower.contains("🎥 video") ->
                ExtractedMedia(mediaType = "video", mediaName = "Video", mediaMeta = durationMatch)
            text.contains("🎤") || lower.contains("voice message") ->
                ExtractedMedia(mediaType = "audio", mediaName = "Voice message", mediaMeta = durationMatch)
            text.contains("🎵") || text.contains("🎧") || lower.startsWith("audio") ->
                ExtractedMedia(mediaType = "audio", mediaName = docMatch ?: "Audio", mediaMeta = durationMatch)
            text.contains("📄") || docMatch != null || lower.contains("document") -> {
                val pagesMatch = Regex("""(\d+\s+pages?)""", RegexOption.IGNORE_CASE).find(text)?.value
                val sizeMatch = Regex("""(\d+(?:\.\d+)?\s*(?:KB|MB|GB|B))""", RegexOption.IGNORE_CASE).find(text)?.value
                val meta = listOfNotNull(pagesMatch, sizeMatch).joinToString(" • ").ifBlank { null }
                ExtractedMedia(
                    mediaType = "document",
                    mediaName = docMatch ?: text.removePrefix("📄").trim().take(64),
                    mediaMeta = meta
                )
            }
            text.contains("📷") || text.contains("🖼") || lower == "photo" || lower.startsWith("📷 photo") || lower.contains("sent a photo") || lower.contains("sent an image") ->
                ExtractedMedia(mediaType = "photo", mediaName = "Photo")
            else -> ExtractedMedia()
        }
    }

    private fun classifyType(mimeType: String?, hintType: String?, uriStr: String): String {
        val m = mimeType?.lowercase(Locale.ROOT) ?: ""
        return when {
            m == "image/webp" || uriStr.lowercase(Locale.ROOT).endsWith(".webp") -> {
                if (hintType == "sticker" || m == "image/webp") "sticker" else "photo"
            }
            m == "image/gif" || uriStr.lowercase(Locale.ROOT).endsWith(".gif") -> "gif"
            m.startsWith("video/") -> "video"
            m.startsWith("audio/") -> "audio"
            m.startsWith("application/") || m.startsWith("text/") -> "document"
            m.startsWith("image/") -> hintType ?: "photo"
            else -> hintType ?: "photo"
        }
    }

    private fun extensionForMime(mimeType: String?, type: String): String {
        return when (mimeType?.lowercase(Locale.ROOT)) {
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/png" -> "png"
            "image/jpeg", "image/jpg" -> "jpg"
            "video/mp4" -> "mp4"
            "video/3gpp" -> "3gp"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/aac" -> "m4a"
            "application/pdf" -> "pdf"
            else -> when (type) {
                "sticker" -> "webp"
                "gif" -> "gif"
                "video" -> "mp4"
                "audio" -> "ogg"
                "document" -> "pdf"
                else -> "png"
            }
        }
    }

    private fun defaultMimeForType(type: String): String = when (type) {
        "sticker" -> "image/webp"
        "gif" -> "image/gif"
        "video" -> "video/mp4"
        "audio" -> "audio/ogg"
        "document" -> "application/octet-stream"
        else -> "image/png"
    }

    private fun defaultNameForType(type: String): String = when (type) {
        "sticker" -> "Sticker"
        "gif" -> "GIF"
        "video" -> "Video"
        "audio" -> "Audio"
        "document" -> "Document"
        else -> "Photo"
    }
}
