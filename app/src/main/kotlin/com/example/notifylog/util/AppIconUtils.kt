package com.example.notifylog.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

object AppIconUtils {

    private val iconCache = object : LruCache<String, ImageBitmap>(250) {}
    private val missingIcons = ConcurrentHashMap.newKeySet<String>()

    fun getCachedAppIcon(packageName: String): ImageBitmap? = iconCache.get(packageName)

    fun isIconKnownMissing(packageName: String): Boolean = missingIcons.contains(packageName)

    fun loadAndCacheAppIcon(context: Context, packageName: String, targetPx: Int = 96): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        if (missingIcons.contains(packageName)) return null
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bitmap = drawable.toBitmap(width = targetPx, height = targetPx).asImageBitmap()
            iconCache.put(packageName, bitmap)
            bitmap
        } catch (_: Exception) {
            missingIcons.add(packageName)
            null
        }
    }

    fun getAppName(context: Context, packageName: String): String {
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (e: Exception) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    fun getAppIcon(context: Context, packageName: String): Drawable? {
        return try {
            context.packageManager.getApplicationIcon(packageName)
        } catch (e: Exception) {
            null
        }
    }

    fun saveMediaBitmap(context: Context, bitmap: Bitmap, prefix: String = "media"): String? {
        return try {
            val mediaDir = File(context.filesDir, "notification_media")
            if (!mediaDir.exists()) {
                mediaDir.mkdirs()
            }
            val fileName = "${prefix}_${System.currentTimeMillis()}.jpg"
            val file = File(mediaDir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            file.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}
