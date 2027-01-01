package com.universaldownloader.app.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.universaldownloader.app.model.AppSettings
import com.universaldownloader.app.model.BookmarkItem
import com.universaldownloader.app.model.DownloadItem
import com.universaldownloader.app.model.DownloadStatus
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.model.HistoryItem
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LocalDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val prefs = context.getSharedPreferences("ud_settings_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private const val DB_NAME = "universal_downloader.db"
        private const val DB_VERSION = 1

        private const val TABLE_DOWNLOADS = "downloads"
        private const val TABLE_BOOKMARKS = "bookmarks"
        private const val TABLE_HISTORY = "history"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_DOWNLOADS (
                id TEXT PRIMARY KEY,
                url TEXT NOT NULL,
                file_name TEXT NOT NULL,
                category TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                status TEXT NOT NULL,
                total_bytes INTEGER NOT NULL,
                downloaded_bytes INTEGER NOT NULL,
                supports_resume INTEGER NOT NULL,
                local_path TEXT NOT NULL,
                error_message TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                completed_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_BOOKMARKS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                url TEXT NOT NULL UNIQUE,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_HISTORY (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                url TEXT NOT NULL,
                visited_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Non-destructive migration strategy placeholder for future versions
    }

    // ---- Downloads ----
    fun upsertDownload(item: DownloadItem) {
        val values = ContentValues().apply {
            put("id", item.id)
            put("url", item.url)
            put("file_name", item.fileName)
            put("category", item.category.name)
            put("mime_type", item.mimeType)
            put("status", item.status.name)
            put("total_bytes", item.totalBytes)
            put("downloaded_bytes", item.downloadedBytes)
            put("supports_resume", if (item.supportsResume) 1 else 0)
            put("local_path", item.localPath)
            put("error_message", item.errorMessage)
            put("created_at", item.createdAt)
            put("completed_at", item.completedAt)
        }
        writableDatabase.insertWithOnConflict(TABLE_DOWNLOADS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getAllDownloads(): List<DownloadItem> {
        val list = mutableListOf<DownloadItem>()
        readableDatabase.rawQuery("SELECT * FROM $TABLE_DOWNLOADS ORDER BY created_at DESC", null).use { c ->
            while (c.moveToNext()) {
                val catName = c.getString(c.getColumnIndexOrThrow("category"))
                val statusName = c.getString(c.getColumnIndexOrThrow("status"))
                list.add(
                    DownloadItem(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        url = c.getString(c.getColumnIndexOrThrow("url")),
                        fileName = c.getString(c.getColumnIndexOrThrow("file_name")),
                        category = runCatching { FileCategory.valueOf(catName) }.getOrDefault(FileCategory.OTHER),
                        mimeType = c.getString(c.getColumnIndexOrThrow("mime_type")),
                        status = runCatching { DownloadStatus.valueOf(statusName) }.getOrDefault(DownloadStatus.FAILED),
                        totalBytes = c.getLong(c.getColumnIndexOrThrow("total_bytes")),
                        downloadedBytes = c.getLong(c.getColumnIndexOrThrow("downloaded_bytes")),
                        supportsResume = c.getInt(c.getColumnIndexOrThrow("supports_resume")) == 1,
                        localPath = c.getString(c.getColumnIndexOrThrow("local_path")),
                        errorMessage = c.getString(c.getColumnIndexOrThrow("error_message")),
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                        completedAt = c.getLong(c.getColumnIndexOrThrow("completed_at"))
                    )
                )
            }
        }
        return list
    }

    fun deleteDownload(id: String) {
        writableDatabase.delete(TABLE_DOWNLOADS, "id = ?", arrayOf(id))
    }

    fun clearDownloadHistory() {
        writableDatabase.delete(TABLE_DOWNLOADS, null, null)
    }

    // ---- Bookmarks ----
    fun addBookmark(title: String, url: String) {
        val values = ContentValues().apply {
            put("title", title.ifBlank { url })
            put("url", url)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TABLE_BOOKMARKS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeBookmark(url: String) {
        writableDatabase.delete(TABLE_BOOKMARKS, "url = ?", arrayOf(url))
    }

    fun getAllBookmarks(): List<BookmarkItem> {
        val list = mutableListOf<BookmarkItem>()
        readableDatabase.rawQuery("SELECT * FROM $TABLE_BOOKMARKS ORDER BY created_at DESC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    BookmarkItem(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        url = c.getString(c.getColumnIndexOrThrow("url")),
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        return list
    }

    // ---- History ----
    fun addHistory(title: String, url: String) {
        val values = ContentValues().apply {
            put("title", title.ifBlank { url })
            put("url", url)
            put("visited_at", System.currentTimeMillis())
        }
        writableDatabase.insert(TABLE_HISTORY, null, values)
        // Keep last 150 entries to stay lightweight on low-RAM phones
        writableDatabase.execSQL(
            "DELETE FROM $TABLE_HISTORY WHERE id NOT IN (SELECT id FROM $TABLE_HISTORY ORDER BY visited_at DESC LIMIT 150)"
        )
    }

    fun getHistory(): List<HistoryItem> {
        val list = mutableListOf<HistoryItem>()
        readableDatabase.rawQuery("SELECT * FROM $TABLE_HISTORY ORDER BY visited_at DESC LIMIT 100", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    HistoryItem(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        url = c.getString(c.getColumnIndexOrThrow("url")),
                        visitedAt = c.getLong(c.getColumnIndexOrThrow("visited_at"))
                    )
                )
            }
        }
        return list
    }

    fun clearBrowsingHistory() {
        writableDatabase.delete(TABLE_HISTORY, null, null)
    }

    // ---- Settings ----
    fun loadSettings(): AppSettings {
        val raw = prefs.getString("settings_json", null) ?: return AppSettings()
        return runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString("settings_json", json.encodeToString(settings)).apply()
    }
}
