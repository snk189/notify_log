package com.example.notifylog.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.model.TrackedApp
import com.example.notifylog.data.prefs.AppPreferences
import com.example.notifylog.data.repository.NotificationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class RecoveryEntry(
    val item: NotificationItem,
    val deletedAtMs: Long
)

data class BackupPayload(
    val version: Int = 2,
    val exportedAt: Long,
    val notifications: List<NotificationItem>,
    val trackedApps: List<TrackedApp>,
    val recoveryItems: List<RecoveryEntry> = emptyList()
)

object EncryptedBackupManager {

    private const val TAG = "EncryptedBackup"
    private const val BACKUP_FILENAME = "notifylog_backup.enc"
    private val MAGIC_HEADER = "NLOGENC1".toByteArray(Charsets.US_ASCII)
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 65_536
    private const val DEFAULT_APP_SECRET = "NotifyLog#LocalVault#AES256GCM#2026"
    const val RECOVERY_RETENTION_MS = 24L * 60L * 60L * 1000L // 24 hours recovery window

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val effectiveSecret = passphrase.ifBlank { DEFAULT_APP_SECRET }
        val spec = PBEKeySpec(effectiveSecret.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptBytes(plainBytes: ByteArray, passphrase: String = ""): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).apply { random.nextBytes(this) }
        val iv = ByteArray(IV_LEN).apply { random.nextBytes(this) }
        val key = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherText = cipher.doFinal(plainBytes)

        return ByteArrayOutputStream(MAGIC_HEADER.size + SALT_LEN + IV_LEN + cipherText.size).apply {
            write(MAGIC_HEADER)
            write(salt)
            write(iv)
            write(cipherText)
        }.toByteArray()
    }

    fun decryptBytes(encryptedBytes: ByteArray, passphrase: String = ""): ByteArray {
        val minLen = MAGIC_HEADER.size + SALT_LEN + IV_LEN + 16
        require(encryptedBytes.size >= minLen) { "Invalid or truncated backup file." }

        val header = encryptedBytes.copyOfRange(0, MAGIC_HEADER.size)
        require(header.contentEquals(MAGIC_HEADER)) { "Unrecognized backup format." }

        val saltStart = MAGIC_HEADER.size
        val ivStart = saltStart + SALT_LEN
        val dataStart = ivStart + IV_LEN

        val salt = encryptedBytes.copyOfRange(saltStart, ivStart)
        val iv = encryptedBytes.copyOfRange(ivStart, dataStart)
        val cipherText = encryptedBytes.copyOfRange(dataStart, encryptedBytes.size)

        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    private fun serializePayload(payload: BackupPayload): String {
        val root = JSONObject().apply {
            put("version", payload.version)
            put("exportedAt", payload.exportedAt)

            val appsArray = JSONArray()
            for (app in payload.trackedApps) {
                appsArray.put(JSONObject().apply {
                    put("packageName", app.packageName)
                    put("appName", app.appName)
                    put("isTracked", app.isTracked)
                    put("isSystemApp", app.isSystemApp)
                })
            }
            put("trackedApps", appsArray)

            val notifsArray = JSONArray()
            for (item in payload.notifications) {
                notifsArray.put(notificationToJson(item))
            }
            put("notifications", notifsArray)

            val recoveryArray = JSONArray()
            for (rec in payload.recoveryItems) {
                recoveryArray.put(JSONObject().apply {
                    put("deletedAtMs", rec.deletedAtMs)
                    put("item", notificationToJson(rec.item))
                })
            }
            put("recoveryItems", recoveryArray)
        }
        return root.toString()
    }

    private fun notificationToJson(item: NotificationItem): JSONObject = JSONObject().apply {
        put("packageName", item.packageName)
        put("appName", item.appName)
        put("title", item.title)
        put("text", item.text)
        put("subText", item.subText ?: JSONObject.NULL)
        put("timestamp", item.timestamp)
        put("postTime", item.postTime)
        put("isGroup", item.isGroup)
        put("groupTitle", item.groupTitle ?: JSONObject.NULL)
        put("notificationKey", item.notificationKey ?: JSONObject.NULL)
        put("mediaUri", item.mediaUri ?: JSONObject.NULL)
        put("mediaType", item.mediaType ?: JSONObject.NULL)
        put("mediaMimeType", item.mediaMimeType ?: JSONObject.NULL)
        put("mediaName", item.mediaName ?: JSONObject.NULL)
        put("mediaMeta", item.mediaMeta ?: JSONObject.NULL)
        put("isDeletedMessage", item.isDeletedMessage)
        put("isBookmarked", item.isBookmarked)
        put("isSavedToDevice", item.isSavedToDevice)
    }

    private fun jsonToNotification(obj: JSONObject): NotificationItem {
        fun JSONObject.optNullableString(key: String): String? {
            return if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
        }
        val ts = obj.optLong("timestamp", System.currentTimeMillis())
        return NotificationItem(
            id = 0L,
            packageName = obj.getString("packageName"),
            appName = obj.optString("appName", ""),
            title = obj.optString("title", ""),
            text = obj.optString("text", ""),
            subText = obj.optNullableString("subText"),
            timestamp = ts,
            postTime = obj.optLong("postTime", ts),
            isGroup = obj.optBoolean("isGroup", false),
            groupTitle = obj.optNullableString("groupTitle"),
            notificationKey = obj.optNullableString("notificationKey"),
            mediaUri = obj.optNullableString("mediaUri"),
            mediaType = obj.optNullableString("mediaType"),
            mediaMimeType = obj.optNullableString("mediaMimeType"),
            mediaName = obj.optNullableString("mediaName"),
            mediaMeta = obj.optNullableString("mediaMeta"),
            isDeletedMessage = obj.optBoolean("isDeletedMessage", false),
            isBookmarked = obj.optBoolean("isBookmarked", false),
            isSavedToDevice = obj.optBoolean("isSavedToDevice", false)
        )
    }

    private fun deserializePayload(jsonStr: String): BackupPayload {
        val root = JSONObject(jsonStr)

        val appsList = mutableListOf<TrackedApp>()
        val appsArray = root.optJSONArray("trackedApps")
        if (appsArray != null) {
            for (i in 0 until appsArray.length()) {
                val obj = appsArray.getJSONObject(i)
                appsList.add(
                    TrackedApp(
                        packageName = obj.getString("packageName"),
                        appName = obj.optString("appName", obj.getString("packageName")),
                        isTracked = obj.optBoolean("isTracked", true),
                        isSystemApp = obj.optBoolean("isSystemApp", false)
                    )
                )
            }
        }

        val notifsList = mutableListOf<NotificationItem>()
        val notifsArray = root.optJSONArray("notifications")
        if (notifsArray != null) {
            for (i in 0 until notifsArray.length()) {
                notifsList.add(jsonToNotification(notifsArray.getJSONObject(i)))
            }
        }

        val recoveryList = mutableListOf<RecoveryEntry>()
        val recoveryArray = root.optJSONArray("recoveryItems")
        if (recoveryArray != null) {
            for (i in 0 until recoveryArray.length()) {
                val obj = recoveryArray.getJSONObject(i)
                val deletedAtMs = obj.optLong("deletedAtMs", 0L)
                val itemObj = obj.optJSONObject("item") ?: continue
                recoveryList.add(RecoveryEntry(jsonToNotification(itemObj), deletedAtMs))
            }
        }

        return BackupPayload(
            version = root.optInt("version", 1),
            exportedAt = root.optLong("exportedAt", 0L),
            notifications = notifsList,
            trackedApps = appsList,
            recoveryItems = recoveryList
        )
    }

    private fun itemKey(item: NotificationItem): String =
        "${item.packageName}|${item.title}|${item.text}|${item.timestamp}"

    /**
     * Preserves notifications deleted from the active DB in a 24-hour recovery queue,
     * and automatically purges deleted items older than 24 hours.
     */
    fun buildRecoveryQueue(
        previousPayload: BackupPayload?,
        currentActive: List<NotificationItem>,
        nowMs: Long
    ): List<RecoveryEntry> {
        if (previousPayload == null) return emptyList()
        val activeKeys = currentActive.map { itemKey(it) }.toHashSet()
        val result = LinkedHashMap<String, RecoveryEntry>()

        // 1. Retain still-valid (< 24h) recovery entries not re-added to active DB
        for (entry in previousPayload.recoveryItems) {
            val k = itemKey(entry.item)
            if (!activeKeys.contains(k) && (nowMs - entry.deletedAtMs) < RECOVERY_RETENTION_MS) {
                result[k] = entry
            }
        }

        // 2. Any item from previous active backup missing from currentActive was deleted -> keep for 24h
        for (oldItem in previousPayload.notifications) {
            val k = itemKey(oldItem)
            if (!activeKeys.contains(k) && !result.containsKey(k)) {
                result[k] = RecoveryEntry(item = oldItem, deletedAtMs = nowMs)
            }
        }

        return result.values.toList()
    }

    fun getPrimaryBackupFile(): File {
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        return File(File(docsDir, "NotifyLog"), BACKUP_FILENAME)
    }

    fun getBackupDisplayPath(): String = "Documents/NotifyLog/$BACKUP_FILENAME"

    data class BackupResult(
        val success: Boolean,
        val count: Int,
        val pathDescription: String,
        val error: String? = null
    )

    suspend fun exportEncryptedBackup(
        context: Context,
        passphraseOverride: String? = null
    ): BackupResult = withContext(Dispatchers.IO) {
        try {
            val repo = NotificationRepository.getInstance(context)
            val prefs = AppPreferences.getInstance(context)
            val passphrase = passphraseOverride ?: prefs.backupPassphrase

            val notifications = repo.getAllNotificationsForBackup()
            val trackedApps = repo.getTrackedAppsWithNotificationCounts()
            val nowMs = System.currentTimeMillis()
            val primaryFile = getPrimaryBackupFile()
            val previousPayload = if (primaryFile.exists() && primaryFile.canRead()) {
                try {
                    val prevPlain = decryptBytes(primaryFile.readBytes(), passphrase)
                    deserializePayload(prevPlain.toString(Charsets.UTF_8))
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
            val recoveryQueue = buildRecoveryQueue(previousPayload, notifications, nowMs)

            val payload = BackupPayload(
                version = 2,
                exportedAt = nowMs,
                notifications = notifications,
                trackedApps = trackedApps,
                recoveryItems = recoveryQueue
            )
            val plainBytes = serializePayload(payload).toByteArray(Charsets.UTF_8)
            val encrypted = encryptBytes(plainBytes, passphrase)

            var savedPrimary = false
            try {
                primaryFile.parentFile?.mkdirs()
                primaryFile.writeBytes(encrypted)
                savedPrimary = primaryFile.exists() && primaryFile.length() == encrypted.size.toLong()
            } catch (e: Exception) {
                Log.w(TAG, "Direct Documents write failed (${e.message}), trying MediaStore")
            }

            if (savedPrimary) {
                prefs.lastBackupTimestamp = System.currentTimeMillis()
                return@withContext BackupResult(
                    success = true,
                    count = notifications.size,
                    pathDescription = primaryFile.absolutePath
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val relPath = Environment.DIRECTORY_DOWNLOADS + "/NotifyLog"
                try {
                    resolver.delete(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                        arrayOf(BACKUP_FILENAME, "%NotifyLog%")
                    )
                } catch (_: Exception) {
                }

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, BACKUP_FILENAME)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext BackupResult(false, 0, "", "Could not create MediaStore backup file.")
                resolver.openOutputStream(uri)?.use { it.write(encrypted) }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)

                prefs.lastBackupTimestamp = System.currentTimeMillis()
                return@withContext BackupResult(
                    success = true,
                    count = notifications.size,
                    pathDescription = "Downloads/NotifyLog/$BACKUP_FILENAME"
                )
            }

            BackupResult(false, 0, "", "Storage permission required to write backup.")
        } catch (e: Exception) {
            Log.e(TAG, "Backup export failed", e)
            BackupResult(false, 0, "", e.message ?: "Backup failed")
        }
    }

    suspend fun restoreFromPrimaryFile(
        context: Context,
        passphraseOverride: String? = null
    ): BackupResult = withContext(Dispatchers.IO) {
        val file = getPrimaryBackupFile()
        if (!file.exists() || !file.canRead()) {
            return@withContext BackupResult(
                success = false,
                count = 0,
                pathDescription = file.absolutePath,
                error = "No readable backup found at ${getBackupDisplayPath()}. Use File Picker if All Files Access is off."
            )
        }
        return@withContext restoreFromBytes(context, file.readBytes(), file.absolutePath, passphraseOverride)
    }

    suspend fun restoreFromUri(
        context: Context,
        uri: Uri,
        passphraseOverride: String? = null
    ): BackupResult = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext BackupResult(false, 0, uri.toString(), "Could not read selected file.")
            restoreFromBytes(context, bytes, uri.toString(), passphraseOverride)
        } catch (e: Exception) {
            BackupResult(false, 0, uri.toString(), e.message ?: "Failed reading backup file")
        }
    }

    private suspend fun restoreFromBytes(
        context: Context,
        encryptedBytes: ByteArray,
        sourceDesc: String,
        passphraseOverride: String?
    ): BackupResult {
        return try {
            val prefs = AppPreferences.getInstance(context)
            val passphrase = passphraseOverride ?: prefs.backupPassphrase
            val plainBytes = decryptBytes(encryptedBytes, passphrase)
            val payload = deserializePayload(plainBytes.toString(Charsets.UTF_8))

            val repo = NotificationRepository.getInstance(context)
            val combinedToRestore = payload.notifications + payload.recoveryItems.map { it.item }
            val inserted = repo.importBackup(combinedToRestore, payload.trackedApps)
            BackupResult(
                success = true,
                count = inserted,
                pathDescription = sourceDesc
            )
        } catch (e: Exception) {
            Log.e(TAG, "Backup restore failed", e)
            BackupResult(
                success = false,
                count = 0,
                pathDescription = sourceDesc,
                error = "Decryption/restore failed (check passphrase): ${e.message}"
            )
        }
    }
}
