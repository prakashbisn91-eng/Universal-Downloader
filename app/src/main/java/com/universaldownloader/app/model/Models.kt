package com.universaldownloader.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class FileCategory(val label: String, val folderName: String) {
    VIDEO("Video", "Videos"),
    AUDIO("Audio", "Music"),
    IMAGE("Images", "Images"),
    PDF("PDF", "PDFs"),
    DOCUMENT("Documents", "Documents"),
    ARCHIVE("Archives", "Archives"),
    OTHER("Other Files", "Other")
}

@Serializable
enum class DownloadStatus(val label: String) {
    WAITING("Waiting"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

@Serializable
enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System")
}

@Serializable
enum class SortOption(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    NAME_ASC("Name (A–Z)"),
    SIZE_DESC("Size (Largest)")
}

enum class FilterOption(val label: String) {
    ALL("All"),
    DOWNLOADING("Downloading"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    IMAGES("Images"),
    DOCUMENTS("Documents")
}

enum class MainTab(val label: String) {
    HOME("Home"),
    BROWSER("Browser"),
    DOWNLOADS("Downloads"),
    FILES("Files"),
    SETTINGS("Settings")
}

@Serializable
data class DownloadItem(
    val id: String,
    val url: String,
    val fileName: String,
    val category: FileCategory,
    val mimeType: String,
    val status: DownloadStatus,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val supportsResume: Boolean = false,
    val localPath: String = "",
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val etaSeconds: Long
        get() = if (totalBytes > 0L && speedBytesPerSec > 0L && totalBytes > downloadedBytes) {
            (totalBytes - downloadedBytes) / speedBytesPerSec
        } else -1L
}

data class DetectedResource(
    val url: String,
    val fileName: String,
    val category: FileCategory,
    val mimeType: String
)

data class AnalyzedLink(
    val originalUrl: String,
    val finalUrl: String,
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val category: FileCategory,
    val contentLength: Long,
    val httpCode: Int,
    val supportsResume: Boolean,
    val isAvailable: Boolean,
    val statusMessage: String,
    val isError: Boolean = false,
    val pageResources: List<DetectedResource> = emptyList()
)

data class BookmarkItem(
    val id: Long = 0L,
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class HistoryItem(
    val id: Long = 0L,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val language: String = "English",
    val notificationsEnabled: Boolean = true,
    val autoFileNaming: Boolean = true,
    val maxConcurrentDownloads: Int = 3,
    val wifiOnly: Boolean = false,
    val confirmBeforeDownload: Boolean = true,
    val autoRetry: Boolean = true,
    val backgroundDownloads: Boolean = true,
    val floatingButtonEnabled: Boolean = false,
    val floatingButtonSizeDp: Int = 54,
    val floatingButtonAlpha: Float = 0.90f,
    val floatingButtonX: Int = 24,
    val floatingButtonY: Int = 260
)
