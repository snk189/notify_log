package com.example.notifylog.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.notifylog.data.model.NotificationItem
import com.example.notifylog.data.model.TrackedApp

class AppDbHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_NAME = "notifylog.db"
        const val DATABASE_VERSION = 4

        const val TABLE_NOTIFICATIONS = "notifications"
        const val COL_ID = "id"
        const val COL_PACKAGE_NAME = "package_name"
        const val COL_APP_NAME = "app_name"
        const val COL_TITLE = "title"
        const val COL_TEXT = "text"
        const val COL_SUB_TEXT = "sub_text"
        const val COL_TIMESTAMP = "timestamp"
        const val COL_POST_TIME = "post_time"
        const val COL_IS_GROUP = "is_group"
        const val COL_GROUP_TITLE = "group_title"
        const val COL_NOTIFICATION_KEY = "notification_key"
        const val COL_MEDIA_URI = "media_uri"
        const val COL_MEDIA_TYPE = "media_type"
        const val COL_MEDIA_MIME = "media_mime_type"
        const val COL_MEDIA_NAME = "media_name"
        const val COL_MEDIA_META = "media_meta"
        const val COL_IS_DELETED = "is_deleted_message"
        const val COL_IS_BOOKMARKED = "is_bookmarked"
        const val COL_IS_SAVED = "is_saved_to_device"

        const val TABLE_TRACKED_APPS = "tracked_apps"
        const val COL_APP_PACKAGE = "package_name"
        const val COL_APP_NAME_TRACKED = "app_name"
        const val COL_IS_TRACKED = "is_tracked"
        const val COL_IS_SYSTEM_APP = "is_system_app"

        @Volatile
        private var INSTANCE: AppDbHelper? = null

        fun getInstance(context: Context): AppDbHelper {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppDbHelper(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_NOTIFICATIONS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PACKAGE_NAME TEXT NOT NULL,
                $COL_APP_NAME TEXT NOT NULL,
                $COL_TITLE TEXT NOT NULL,
                $COL_TEXT TEXT NOT NULL,
                $COL_SUB_TEXT TEXT,
                $COL_TIMESTAMP INTEGER NOT NULL,
                $COL_POST_TIME INTEGER NOT NULL,
                $COL_IS_GROUP INTEGER NOT NULL DEFAULT 0,
                $COL_GROUP_TITLE TEXT,
                $COL_NOTIFICATION_KEY TEXT,
                $COL_MEDIA_URI TEXT,
                $COL_MEDIA_TYPE TEXT,
                $COL_MEDIA_MIME TEXT,
                $COL_MEDIA_NAME TEXT,
                $COL_MEDIA_META TEXT,
                $COL_IS_DELETED INTEGER NOT NULL DEFAULT 0,
                $COL_IS_BOOKMARKED INTEGER NOT NULL DEFAULT 0,
                $COL_IS_SAVED INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_TRACKED_APPS (
                $COL_APP_PACKAGE TEXT PRIMARY KEY,
                $COL_APP_NAME_TRACKED TEXT NOT NULL,
                $COL_IS_TRACKED INTEGER NOT NULL DEFAULT 1,
                $COL_IS_SYSTEM_APP INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL("CREATE INDEX idx_notif_pkg ON $TABLE_NOTIFICATIONS ($COL_PACKAGE_NAME)")
        db.execSQL("CREATE INDEX idx_notif_time ON $TABLE_NOTIFICATIONS ($COL_TIMESTAMP DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        val addCol = { sql: String ->
            try {
                db.execSQL(sql)
            } catch (_: Exception) {
            }
        }
        if (oldVersion < 2) {
            addCol("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN $COL_MEDIA_URI TEXT")
            addCol("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN $COL_MEDIA_TYPE TEXT")
        }
        if (oldVersion < 3) {
            addCol("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN $COL_IS_DELETED INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 4) {
            addCol("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN $COL_MEDIA_MIME TEXT")
            addCol("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN $COL_MEDIA_NAME TEXT")
            addCol("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN $COL_MEDIA_META TEXT")
            addCol("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN $COL_IS_BOOKMARKED INTEGER NOT NULL DEFAULT 0")
            addCol("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN $COL_IS_SAVED INTEGER NOT NULL DEFAULT 0")
        }
    }

    fun insertNotification(item: NotificationItem): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_PACKAGE_NAME, item.packageName)
            put(COL_APP_NAME, item.appName)
            put(COL_TITLE, item.title)
            put(COL_TEXT, item.text)
            put(COL_SUB_TEXT, item.subText)
            put(COL_TIMESTAMP, item.timestamp)
            put(COL_POST_TIME, item.postTime)
            put(COL_IS_GROUP, if (item.isGroup) 1 else 0)
            put(COL_GROUP_TITLE, item.groupTitle)
            put(COL_NOTIFICATION_KEY, item.notificationKey)
            put(COL_MEDIA_URI, item.mediaUri)
            put(COL_MEDIA_TYPE, item.mediaType)
            put(COL_MEDIA_MIME, item.mediaMimeType)
            put(COL_MEDIA_NAME, item.mediaName)
            put(COL_MEDIA_META, item.mediaMeta)
            put(COL_IS_DELETED, if (item.isDeletedMessage) 1 else 0)
            put(COL_IS_BOOKMARKED, if (item.isBookmarked) 1 else 0)
            put(COL_IS_SAVED, if (item.isSavedToDevice) 1 else 0)
        }
        return db.insert(TABLE_NOTIFICATIONS, null, values)
    }

    data class DuplicateMatch(
        val id: Long,
        val hasMediaUri: Boolean
    )

    fun findRecentDuplicate(
        packageName: String,
        title: String,
        text: String,
        timestamp: Long,
        senderHint: String? = null,
        groupTitle: String? = null
    ): DuplicateMatch? {
        val db = readableDatabase
        // 1. Exact (package, title, text) within 60 seconds (handles MessagingStyle bundle re-posts & updates)
        db.query(
            TABLE_NOTIFICATIONS,
            arrayOf(COL_ID, COL_MEDIA_URI),
            "$COL_PACKAGE_NAME = ? AND $COL_TITLE = ? AND $COL_TEXT = ? AND ABS($COL_TIMESTAMP - ?) <= 60000",
            arrayOf(packageName, title, text, timestamp.toString()),
            null,
            null,
            "$COL_ID DESC",
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                val uri = cursor.getString(1)
                return DuplicateMatch(id, !uri.isNullOrBlank())
            }
        }

        // 2. Non-blank text posted within 12 seconds under normalized group/sender title variants
        if (text.isNotBlank()) {
            db.query(
                TABLE_NOTIFICATIONS,
                arrayOf(COL_ID, COL_TITLE, COL_GROUP_TITLE, COL_MEDIA_URI),
                "$COL_PACKAGE_NAME = ? AND $COL_TEXT = ? AND ABS($COL_TIMESTAMP - ?) <= 12000",
                arrayOf(packageName, text, timestamp.toString()),
                null,
                null,
                "$COL_ID DESC",
                "5"
            ).use { cursor ->
                val normTitle = title.lowercase().trim()
                val normSender = senderHint?.lowercase()?.trim()
                val normGroup = groupTitle?.lowercase()?.trim()
                while (cursor.moveToNext()) {
                    val existingId = cursor.getLong(0)
                    val existingTitle = cursor.getString(1)?.lowercase()?.trim().orEmpty()
                    val existingGroup = cursor.getString(2)?.lowercase()?.trim().orEmpty()
                    val existingUri = cursor.getString(3)

                    val titlesRelated = existingTitle == normTitle ||
                        existingTitle.contains(normTitle) ||
                        normTitle.contains(existingTitle) ||
                        (normSender != null && existingTitle.contains(normSender)) ||
                        (normGroup != null && (existingGroup == normGroup || existingTitle.contains(normGroup)))

                    if (titlesRelated) {
                        return DuplicateMatch(existingId, !existingUri.isNullOrBlank())
                    }
                }
            }
        }
        return null
    }

    /**
     * Deletes duplicate notification rows in the database (same package, text, and compatible title within 60s),
     * preferring to keep the row with media, deleted flag, bookmark, or earliest capture.
     * Returns the exact count of deleted rows.
     */
    fun deleteDuplicateNotifications(): Int {
        val db = writableDatabase
        val toDeleteIds = mutableListOf<Long>()
        val seenByPackageAndText = HashMap<String, MutableList<DedupRow>>()

        db.query(
            TABLE_NOTIFICATIONS,
            arrayOf(COL_ID, COL_PACKAGE_NAME, COL_TITLE, COL_TEXT, COL_TIMESTAMP, COL_MEDIA_URI, COL_IS_DELETED, COL_IS_BOOKMARKED),
            null,
            null,
            null,
            null,
            "$COL_TIMESTAMP ASC, $COL_ID ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val pkg = cursor.getString(1) ?: ""
                val title = cursor.getString(2)?.trim() ?: ""
                val text = cursor.getString(3)?.trim() ?: ""
                val ts = cursor.getLong(4)
                val hasMedia = !cursor.getString(5).isNullOrBlank()
                val isDeleted = cursor.getInt(6) == 1
                val isBookmarked = cursor.getInt(7) == 1

                val key = "$pkg|$text"
                val bucket = seenByPackageAndText.getOrPut(key) { mutableListOf() }
                val matchIndex = bucket.indexOfFirst { existing ->
                    val timeClose = kotlin.math.abs(existing.timestamp - ts) <= 60_000L
                    if (!timeClose) return@indexOfFirst false
                    val a = existing.title.lowercase()
                    val b = title.lowercase()
                    a == b || a.contains(b) || b.contains(a)
                }

                val current = DedupRow(id, title, ts, hasMedia, isDeleted, isBookmarked)
                if (matchIndex == -1) {
                    bucket.add(current)
                } else {
                    val kept = bucket[matchIndex]
                    // Keep the richer row (bookmarked > media > deleted > longer/more specific title > earlier)
                    val currentScore = (if (isBookmarked) 8 else 0) + (if (hasMedia) 4 else 0) + (if (isDeleted) 2 else 0) + (if (title.length > kept.title.length) 1 else 0)
                    val keptScore = (if (kept.isBookmarked) 8 else 0) + (if (kept.hasMedia) 4 else 0) + (if (kept.isDeleted) 2 else 0)
                    if (currentScore > keptScore) {
                        toDeleteIds.add(kept.id)
                        bucket[matchIndex] = current
                    } else {
                        toDeleteIds.add(current.id)
                    }
                }
            }
        }

        if (toDeleteIds.isEmpty()) return 0

        db.beginTransaction()
        try {
            // Delete in batches of 400 to stay well under SQLite variable limit
            for (chunk in toDeleteIds.chunked(400)) {
                val placeholders = chunk.joinToString(",") { "?" }
                val args = chunk.map { it.toString() }.toTypedArray()
                db.delete(TABLE_NOTIFICATIONS, "$COL_ID IN ($placeholders)", args)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return toDeleteIds.size
    }

    private data class DedupRow(
        val id: Long,
        val title: String,
        val timestamp: Long,
        val hasMedia: Boolean,
        val isDeleted: Boolean,
        val isBookmarked: Boolean
    )

    fun hasRecentDeletedRecord(
        packageName: String,
        title: String,
        timestamp: Long
    ): Boolean {
        val db = readableDatabase
        db.query(
            TABLE_NOTIFICATIONS,
            arrayOf(COL_ID),
            "$COL_PACKAGE_NAME = ? AND $COL_TITLE = ? AND $COL_IS_DELETED = 1 AND ABS($COL_TIMESTAMP - ?) < 4000",
            arrayOf(packageName, title, timestamp.toString()),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    fun markLatestMatchingAsDeleted(
        packageName: String,
        title: String,
        senderHint: String? = null,
        groupTitle: String? = null
    ): Boolean {
        val db = writableDatabase
        val cleanGroup = groupTitle?.trim()?.takeIf { it.isNotBlank() }
        val cleanSender = senderHint?.trim()?.takeIf { it.isNotBlank() }

        val queries = mutableListOf<Pair<String, Array<String>>>()
        // 1. Exact title match (e.g. "Alice" or "Friends Group • Alice")
        queries.add("$COL_PACKAGE_NAME = ? AND $COL_TITLE = ? AND $COL_IS_DELETED = 0" to arrayOf(packageName, title))
        // 2. Group + Sender match (in case earlier entry used group_title column or bullet format)
        if (cleanGroup != null && cleanSender != null) {
            queries.add(
                "$COL_PACKAGE_NAME = ? AND ($COL_GROUP_TITLE = ? OR $COL_TITLE LIKE ?) AND $COL_TITLE LIKE ? AND $COL_IS_DELETED = 0" to
                    arrayOf(packageName, cleanGroup, "$cleanGroup%", "%$cleanSender%")
            )
        }
        // 3. Sender name match inside group or DM
        if (cleanSender != null) {
            queries.add(
                "$COL_PACKAGE_NAME = ? AND ($COL_TITLE = ? OR $COL_TITLE LIKE ?) AND $COL_IS_DELETED = 0" to
                    arrayOf(packageName, cleanSender, "%• $cleanSender")
            )
        }
        // 4. Normalized chat/group prefix match
        if (cleanGroup != null) {
            queries.add(
                "$COL_PACKAGE_NAME = ? AND ($COL_GROUP_TITLE = ? OR $COL_TITLE LIKE ?) AND $COL_IS_DELETED = 0" to
                    arrayOf(packageName, cleanGroup, "$cleanGroup%")
            )
        } else {
            queries.add(
                "$COL_PACKAGE_NAME = ? AND $COL_TITLE LIKE ? AND $COL_IS_DELETED = 0" to
                    arrayOf(packageName, "$title%")
            )
        }

        for ((whereClause, whereArgs) in queries) {
            db.query(
                TABLE_NOTIFICATIONS,
                arrayOf(COL_ID),
                whereClause,
                whereArgs,
                null,
                null,
                "$COL_TIMESTAMP DESC",
                "1"
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    val cv = ContentValues().apply { put(COL_IS_DELETED, 1) }
                    if (db.update(TABLE_NOTIFICATIONS, cv, "$COL_ID = ?", arrayOf(id.toString())) > 0) {
                        return true
                    }
                }
            }
        }
        return false
    }

    fun setBookmarked(id: Long, bookmarked: Boolean): Boolean {
        val db = writableDatabase
        val cv = ContentValues().apply { put(COL_IS_BOOKMARKED, if (bookmarked) 1 else 0) }
        return db.update(TABLE_NOTIFICATIONS, cv, "$COL_ID = ?", arrayOf(id.toString())) > 0
    }

    fun markSavedToDevice(id: Long): Boolean {
        val db = writableDatabase
        val cv = ContentValues().apply { put(COL_IS_SAVED, 1) }
        return db.update(TABLE_NOTIFICATIONS, cv, "$COL_ID = ?", arrayOf(id.toString())) > 0
    }

    fun updateMediaAttachment(
        id: Long,
        mediaUri: String,
        mediaType: String?,
        mediaMimeType: String?,
        mediaName: String?
    ): Boolean {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_MEDIA_URI, mediaUri)
            if (mediaType != null) put(COL_MEDIA_TYPE, mediaType)
            if (mediaMimeType != null) put(COL_MEDIA_MIME, mediaMimeType)
            if (mediaName != null) put(COL_MEDIA_NAME, mediaName)
        }
        return db.update(TABLE_NOTIFICATIONS, cv, "$COL_ID = ?", arrayOf(id.toString())) > 0
    }

    fun getAllNotifications(
        query: String? = null,
        limit: Int = 250,
        mediaOnly: Boolean = false,
        mediaTypeFilter: String? = null,
        deletedOnly: Boolean = false,
        bookmarkedOnly: Boolean = false
    ): List<NotificationItem> {
        val db = readableDatabase
        val result = mutableListOf<NotificationItem>()
        val conditions = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (!query.isNullOrBlank()) {
            conditions.add("($COL_TITLE LIKE ? OR $COL_TEXT LIKE ? OR $COL_APP_NAME LIKE ? OR $COL_MEDIA_NAME LIKE ?)")
            val pattern = "%$query%"
            args.add(pattern)
            args.add(pattern)
            args.add(pattern)
            args.add(pattern)
        }

        if (mediaOnly) {
            conditions.add("(($COL_MEDIA_URI IS NOT NULL AND $COL_MEDIA_URI != '') OR ($COL_MEDIA_TYPE IS NOT NULL AND $COL_MEDIA_TYPE != ''))")
        }

        if (!mediaTypeFilter.isNullOrBlank()) {
            conditions.add("$COL_MEDIA_TYPE = ?")
            args.add(mediaTypeFilter)
        }

        if (deletedOnly) {
            conditions.add("$COL_IS_DELETED = 1")
        }

        if (bookmarkedOnly) {
            conditions.add("$COL_IS_BOOKMARKED = 1")
        }

        val selection = if (conditions.isNotEmpty()) conditions.joinToString(" AND ") else null
        val selectionArgs = if (args.isNotEmpty()) args.toTypedArray() else null

        db.query(
            TABLE_NOTIFICATIONS,
            null,
            selection,
            selectionArgs,
            null,
            null,
            "$COL_TIMESTAMP DESC",
            limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursorToNotification(cursor))
            }
        }
        return result
    }

    fun getNotificationsByPackage(
        packageName: String,
        query: String? = null,
        limit: Int = 250,
        mediaOnly: Boolean = false,
        mediaTypeFilter: String? = null,
        deletedOnly: Boolean = false,
        bookmarkedOnly: Boolean = false
    ): List<NotificationItem> {
        val db = readableDatabase
        val result = mutableListOf<NotificationItem>()
        val conditions = mutableListOf<String>()
        val args = mutableListOf<String>()

        conditions.add("$COL_PACKAGE_NAME = ?")
        args.add(packageName)

        if (!query.isNullOrBlank()) {
            conditions.add("($COL_TITLE LIKE ? OR $COL_TEXT LIKE ? OR $COL_MEDIA_NAME LIKE ?)")
            val pattern = "%$query%"
            args.add(pattern)
            args.add(pattern)
            args.add(pattern)
        }

        if (mediaOnly) {
            conditions.add("(($COL_MEDIA_URI IS NOT NULL AND $COL_MEDIA_URI != '') OR ($COL_MEDIA_TYPE IS NOT NULL AND $COL_MEDIA_TYPE != ''))")
        }

        if (!mediaTypeFilter.isNullOrBlank()) {
            conditions.add("$COL_MEDIA_TYPE = ?")
            args.add(mediaTypeFilter)
        }

        if (deletedOnly) {
            conditions.add("$COL_IS_DELETED = 1")
        }

        if (bookmarkedOnly) {
            conditions.add("$COL_IS_BOOKMARKED = 1")
        }

        val selection = conditions.joinToString(" AND ")
        val selectionArgs = args.toTypedArray()

        db.query(
            TABLE_NOTIFICATIONS,
            null,
            selection,
            selectionArgs,
            null,
            null,
            "$COL_TIMESTAMP DESC",
            limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursorToNotification(cursor))
            }
        }
        return result
    }

    fun getNotificationsBySender(packageName: String, title: String, limit: Int = 200): List<NotificationItem> {
        val db = readableDatabase
        val result = mutableListOf<NotificationItem>()
        db.query(
            TABLE_NOTIFICATIONS,
            null,
            "$COL_PACKAGE_NAME = ? AND $COL_TITLE = ?",
            arrayOf(packageName, title),
            null,
            null,
            "$COL_TIMESTAMP DESC",
            limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursorToNotification(cursor))
            }
        }
        return result
    }

    fun deleteOlderThan(cutoffTimestamp: Long): Int {
        val db = writableDatabase
        return db.delete(
            TABLE_NOTIFICATIONS,
            "$COL_TIMESTAMP < ? AND $COL_IS_BOOKMARKED = 0",
            arrayOf(cutoffTimestamp.toString())
        )
    }

    fun countNotificationsInRange(
        startTimestamp: Long,
        endTimestamp: Long,
        packageName: String? = null
    ): Int {
        val db = readableDatabase
        val where = if (!packageName.isNullOrBlank()) {
            "$COL_TIMESTAMP >= ? AND $COL_TIMESTAMP <= ? AND $COL_PACKAGE_NAME = ?"
        } else {
            "$COL_TIMESTAMP >= ? AND $COL_TIMESTAMP <= ?"
        }
        val args = if (!packageName.isNullOrBlank()) {
            arrayOf(startTimestamp.toString(), endTimestamp.toString(), packageName)
        } else {
            arrayOf(startTimestamp.toString(), endTimestamp.toString())
        }
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_NOTIFICATIONS WHERE $where", args).use { cursor ->
            if (cursor.moveToFirst()) return cursor.getInt(0)
        }
        return 0
    }

    fun deleteNotificationsInRange(
        startTimestamp: Long,
        endTimestamp: Long,
        packageName: String? = null
    ): Int {
        val db = writableDatabase
        val where = if (!packageName.isNullOrBlank()) {
            "$COL_TIMESTAMP >= ? AND $COL_TIMESTAMP <= ? AND $COL_PACKAGE_NAME = ?"
        } else {
            "$COL_TIMESTAMP >= ? AND $COL_TIMESTAMP <= ?"
        }
        val args = if (!packageName.isNullOrBlank()) {
            arrayOf(startTimestamp.toString(), endTimestamp.toString(), packageName)
        } else {
            arrayOf(startTimestamp.toString(), endTimestamp.toString())
        }
        return db.delete(TABLE_NOTIFICATIONS, where, args)
    }

    fun deleteNotification(id: Long): Boolean {
        val db = writableDatabase
        return db.delete(TABLE_NOTIFICATIONS, "$COL_ID = ?", arrayOf(id.toString())) > 0
    }

    fun deleteAllNotifications(): Int {
        val db = writableDatabase
        return db.delete(TABLE_NOTIFICATIONS, null, null)
    }

    fun deleteNotificationsForPackage(packageName: String): Int {
        val db = writableDatabase
        return db.delete(TABLE_NOTIFICATIONS, "$COL_PACKAGE_NAME = ?", arrayOf(packageName))
    }

    fun getTotalNotificationCount(): Int {
        val db = readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_NOTIFICATIONS", null).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getInt(0)
            }
        }
        return 0
    }

    fun getMediaNotificationCount(): Int {
        val db = readableDatabase
        db.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_NOTIFICATIONS WHERE ($COL_MEDIA_URI IS NOT NULL AND $COL_MEDIA_URI != '') OR ($COL_MEDIA_TYPE IS NOT NULL AND $COL_MEDIA_TYPE != '')",
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) return cursor.getInt(0)
        }
        return 0
    }

    fun getDeletedNotificationCount(): Int {
        val db = readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_NOTIFICATIONS WHERE $COL_IS_DELETED = 1", null).use { cursor ->
            if (cursor.moveToFirst()) return cursor.getInt(0)
        }
        return 0
    }

    fun isAppTracked(packageName: String): Boolean? {
        val db = readableDatabase
        db.query(
            TABLE_TRACKED_APPS,
            arrayOf(COL_IS_TRACKED),
            "$COL_APP_PACKAGE = ?",
            arrayOf(packageName),
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getInt(0) == 1
            }
        }
        return null
    }

    fun setAppTracked(packageName: String, appName: String, isTracked: Boolean, isSystemApp: Boolean = false) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_APP_PACKAGE, packageName)
            put(COL_APP_NAME_TRACKED, appName)
            put(COL_IS_TRACKED, if (isTracked) 1 else 0)
            put(COL_IS_SYSTEM_APP, if (isSystemApp) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_TRACKED_APPS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun setAllAppsTracked(isTracked: Boolean) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_IS_TRACKED, if (isTracked) 1 else 0)
        }
        db.update(TABLE_TRACKED_APPS, values, null, null)
    }

    /**
     * Removes apps that are no longer installed from tracked_apps so they don't appear in Tracked Apps,
     * while preserving all of their historical notifications in the notifications table.
     */
    fun removeUninstalledTrackedApps(installedPackages: Set<String>): Int {
        if (installedPackages.isEmpty()) return 0
        val db = writableDatabase
        val trackedPkgs = mutableListOf<String>()
        db.query(TABLE_TRACKED_APPS, arrayOf(COL_APP_PACKAGE), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                trackedPkgs.add(c.getString(0))
            }
        }
        val toRemove = trackedPkgs.filter { !installedPackages.contains(it) }
        if (toRemove.isEmpty()) return 0
        var removed = 0
        db.beginTransaction()
        try {
            for (chunk in toRemove.chunked(400)) {
                val placeholders = chunk.joinToString(",") { "?" }
                removed += db.delete(TABLE_TRACKED_APPS, "$COL_APP_PACKAGE IN ($placeholders)", chunk.toTypedArray())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return removed
    }

    fun getAllNotificationsForBackup(): List<NotificationItem> {
        val db = readableDatabase
        val result = mutableListOf<NotificationItem>()
        db.query(TABLE_NOTIFICATIONS, null, null, null, null, null, "$COL_TIMESTAMP ASC").use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursorToNotification(cursor))
            }
        }
        return result
    }

    fun importBackup(
        notifications: List<NotificationItem>,
        trackedApps: List<TrackedApp>
    ): Int {
        val db = writableDatabase
        var insertedCount = 0
        db.beginTransaction()
        try {
            for (app in trackedApps) {
                val cv = ContentValues().apply {
                    put(COL_APP_PACKAGE, app.packageName)
                    put(COL_APP_NAME_TRACKED, app.appName)
                    put(COL_IS_TRACKED, if (app.isTracked) 1 else 0)
                    put(COL_IS_SYSTEM_APP, if (app.isSystemApp) 1 else 0)
                }
                db.insertWithOnConflict(TABLE_TRACKED_APPS, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }

            for (item in notifications) {
                val exists = db.query(
                    TABLE_NOTIFICATIONS,
                    arrayOf(COL_ID),
                    "$COL_PACKAGE_NAME = ? AND $COL_TITLE = ? AND $COL_TEXT = ? AND ABS($COL_TIMESTAMP - ?) <= 2000",
                    arrayOf(item.packageName, item.title, item.text, item.timestamp.toString()),
                    null, null, null, "1"
                ).use { it.moveToFirst() }
                if (!exists) {
                    val values = ContentValues().apply {
                        put(COL_PACKAGE_NAME, item.packageName)
                        put(COL_APP_NAME, item.appName)
                        put(COL_TITLE, item.title)
                        put(COL_TEXT, item.text)
                        put(COL_SUB_TEXT, item.subText)
                        put(COL_TIMESTAMP, item.timestamp)
                        put(COL_POST_TIME, item.postTime)
                        put(COL_IS_GROUP, if (item.isGroup) 1 else 0)
                        put(COL_GROUP_TITLE, item.groupTitle)
                        put(COL_NOTIFICATION_KEY, item.notificationKey)
                        put(COL_MEDIA_URI, item.mediaUri)
                        put(COL_MEDIA_TYPE, item.mediaType)
                        put(COL_MEDIA_MIME, item.mediaMimeType)
                        put(COL_MEDIA_NAME, item.mediaName)
                        put(COL_MEDIA_META, item.mediaMeta)
                        put(COL_IS_DELETED, if (item.isDeletedMessage) 1 else 0)
                        put(COL_IS_BOOKMARKED, if (item.isBookmarked) 1 else 0)
                        put(COL_IS_SAVED, if (item.isSavedToDevice) 1 else 0)
                    }
                    if (db.insert(TABLE_NOTIFICATIONS, null, values) > 0) {
                        insertedCount++
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return insertedCount
    }

    fun getTrackedAppsWithCounts(): List<TrackedApp> {
        val db = readableDatabase
        val list = mutableListOf<TrackedApp>()
        val query = """
            SELECT t.$COL_APP_PACKAGE, t.$COL_APP_NAME_TRACKED, t.$COL_IS_TRACKED, t.$COL_IS_SYSTEM_APP,
                   COUNT(n.$COL_ID) as notif_count, MAX(n.$COL_TIMESTAMP) as max_time
            FROM $TABLE_TRACKED_APPS t
            LEFT JOIN $TABLE_NOTIFICATIONS n ON t.$COL_APP_PACKAGE = n.$COL_PACKAGE_NAME
            GROUP BY t.$COL_APP_PACKAGE
            ORDER BY t.$COL_IS_TRACKED DESC, max_time DESC, t.$COL_APP_NAME_TRACKED ASC
        """.trimIndent()

        db.rawQuery(query, null).use { cursor ->
            while (cursor.moveToNext()) {
                val pkg = cursor.getString(0)
                val name = cursor.getString(1)
                val tracked = cursor.getInt(2) == 1
                val sys = cursor.getInt(3) == 1
                val count = cursor.getInt(4)
                val time = if (cursor.isNull(5)) 0L else cursor.getLong(5)
                list.add(
                    TrackedApp(
                        packageName = pkg,
                        appName = name,
                        isTracked = tracked,
                        isSystemApp = sys,
                        notificationCount = count,
                        lastMessageTime = time
                    )
                )
            }
        }
        return list
    }

    private fun cursorToNotification(cursor: Cursor): NotificationItem {
        fun optStr(col: String): String? {
            val idx = cursor.getColumnIndex(col)
            return if (idx != -1 && !cursor.isNull(idx)) cursor.getString(idx) else null
        }

        fun optBool(col: String): Boolean {
            val idx = cursor.getColumnIndex(col)
            return idx != -1 && cursor.getInt(idx) == 1
        }

        return NotificationItem(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)),
            packageName = cursor.getString(cursor.getColumnIndexOrThrow(COL_PACKAGE_NAME)),
            appName = cursor.getString(cursor.getColumnIndexOrThrow(COL_APP_NAME)),
            title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)),
            text = cursor.getString(cursor.getColumnIndexOrThrow(COL_TEXT)),
            subText = optStr(COL_SUB_TEXT),
            timestamp = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TIMESTAMP)),
            postTime = cursor.getLong(cursor.getColumnIndexOrThrow(COL_POST_TIME)),
            isGroup = optBool(COL_IS_GROUP),
            groupTitle = optStr(COL_GROUP_TITLE),
            notificationKey = optStr(COL_NOTIFICATION_KEY),
            mediaUri = optStr(COL_MEDIA_URI),
            mediaType = optStr(COL_MEDIA_TYPE),
            mediaMimeType = optStr(COL_MEDIA_MIME),
            mediaName = optStr(COL_MEDIA_NAME),
            mediaMeta = optStr(COL_MEDIA_META),
            isDeletedMessage = optBool(COL_IS_DELETED),
            isBookmarked = optBool(COL_IS_BOOKMARKED),
            isSavedToDevice = optBool(COL_IS_SAVED)
        )
    }
}
