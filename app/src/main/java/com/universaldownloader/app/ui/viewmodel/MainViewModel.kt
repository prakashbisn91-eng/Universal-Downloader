package com.universaldownloader.app.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.universaldownloader.app.analyzer.LinkAnalyzer
import com.universaldownloader.app.database.LocalDatabase
import com.universaldownloader.app.download.DownloadEngine
import com.universaldownloader.app.model.AnalyzedLink
import com.universaldownloader.app.model.AppSettings
import com.universaldownloader.app.model.BookmarkItem
import com.universaldownloader.app.model.DownloadItem
import com.universaldownloader.app.model.DownloadStatus
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.model.FilterOption
import com.universaldownloader.app.model.HistoryItem
import com.universaldownloader.app.model.MainTab
import com.universaldownloader.app.model.SortOption
import com.universaldownloader.app.security.UrlSecurity
import com.universaldownloader.app.service.FloatingButtonService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = LocalDatabase(application)
    private val analyzer = LinkAnalyzer()
    val engine = DownloadEngine(application)

    private val _currentTab = MutableStateFlow(MainTab.HOME)
    val currentTab: StateFlow<MainTab> = _currentTab.asStateFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _analyzedLink = MutableStateFlow<AnalyzedLink?>(null)
    val analyzedLink: StateFlow<AnalyzedLink?> = _analyzedLink.asStateFlow()

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<BookmarkItem>>(emptyList())
    val bookmarks: StateFlow<List<BookmarkItem>> = _bookmarks.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryItem>>(emptyList())
    val history: StateFlow<List<HistoryItem>> = _history.asStateFlow()

    private val _localFiles = MutableStateFlow<List<File>>(emptyList())
    val localFiles: StateFlow<List<File>> = _localFiles.asStateFlow()

    private val _settings = MutableStateFlow(db.loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _selectedDownloadsFilter = MutableStateFlow(FilterOption.ALL)
    val selectedDownloadsFilter: StateFlow<FilterOption> = _selectedDownloadsFilter.asStateFlow()

    private val _downloadsSort = MutableStateFlow(SortOption.NEWEST)
    val downloadsSort: StateFlow<SortOption> = _downloadsSort.asStateFlow()

    private val _browserInitialUrl = MutableStateFlow("https://www.google.com")
    val browserInitialUrl: StateFlow<String> = _browserInitialUrl.asStateFlow()

    init {
        refreshAllData()
    }

    private fun refreshAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            _downloads.value = db.getAllDownloads()
            _bookmarks.value = db.getAllBookmarks()
            _history.value = db.getHistory()
            _localFiles.value = engine.getAllLocalFiles()
        }
    }

    fun selectTab(tab: MainTab) {
        _currentTab.value = tab
        if (tab == MainTab.FILES) {
            refreshLocalFiles()
        }
    }

    fun refreshLocalFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            _localFiles.value = engine.getAllLocalFiles()
        }
    }

    fun setUrlInput(value: String) {
        _urlInput.value = value
    }

    fun setDownloadsFilter(filter: FilterOption) {
        _selectedDownloadsFilter.value = filter
    }

    fun setDownloadsSort(sort: SortOption) {
        _downloadsSort.value = sort
    }

    fun openCategoryInDownloads(category: FileCategory) {
        _selectedDownloadsFilter.value = when (category) {
            FileCategory.VIDEO -> FilterOption.VIDEOS
            FileCategory.AUDIO -> FilterOption.AUDIO
            FileCategory.IMAGE -> FilterOption.IMAGES
            FileCategory.PDF, FileCategory.DOCUMENT -> FilterOption.DOCUMENTS
            else -> FilterOption.ALL
        }
        _currentTab.value = MainTab.DOWNLOADS
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearAnalyzedLink() {
        _analyzedLink.value = null
    }

    fun openUrlInBrowser(url: String) {
        val check = UrlSecurity.validateUrl(url, resolveDns = false)
        _browserInitialUrl.value = if (check.isValid) check.normalizedUrl else "https://www.google.com"
        _currentTab.value = MainTab.BROWSER
    }

    fun handleIncomingSharedUrl(rawText: String) {
        val extracted = Regex("""https?://[^\s]+""").find(rawText)?.value ?: rawText.trim()
        if (extracted.isNotBlank()) {
            _urlInput.value = extracted
            _currentTab.value = MainTab.HOME
            analyzeCurrentUrl()
        }
    }

    fun analyzeCurrentUrl() {
        val raw = _urlInput.value.trim()
        if (raw.isBlank()) {
            showToast("Please paste a download link first.")
            return
        }
        viewModelScope.launch {
            _isAnalyzing.value = true
            _analyzedLink.value = analyzer.analyze(raw)
            _isAnalyzing.value = false
        }
    }

    fun startDownloadFromAnalyzed(link: AnalyzedLink) {
        if (!link.isAvailable) {
            showToast(link.statusMessage)
            return
        }
        enqueueDownload(
            url = link.finalUrl,
            fileName = link.fileName,
            category = link.category,
            mimeType = link.mimeType,
            totalBytes = link.contentLength,
            supportsResume = link.supportsResume
        )
        _analyzedLink.value = null
        _urlInput.value = ""
    }

    fun quickDownloadUrl(rawUrl: String, suggestedName: String = "", suggestedMime: String = "") {
        val check = UrlSecurity.validateUrl(rawUrl, resolveDns = false)
        if (!check.isValid) {
            showToast(check.errorReason)
            return
        }
        val cleanName = if (suggestedName.isNotBlank()) {
            UrlSecurity.sanitizeFileName(suggestedName, UrlSecurity.defaultExtForMime(suggestedMime))
        } else {
            val fromPath = rawUrl.substringAfterLast("/").substringBefore("?").ifBlank { "download_${System.currentTimeMillis()}" }
            UrlSecurity.sanitizeFileName(fromPath, UrlSecurity.defaultExtForMime(suggestedMime))
        }
        val cat = UrlSecurity.categoryFrom(cleanName, suggestedMime)
        enqueueDownload(
            url = check.normalizedUrl,
            fileName = cleanName,
            category = cat,
            mimeType = suggestedMime.ifBlank { "application/octet-stream" },
            totalBytes = -1L,
            supportsResume = true
        )
    }

    private fun enqueueDownload(
        url: String,
        fileName: String,
        category: FileCategory,
        mimeType: String,
        totalBytes: Long,
        supportsResume: Boolean
    ) {
        if (!engine.isNetworkAvailable()) {
            showToast("Network unavailable. Check your internet connection.")
            return
        }
        if (_settings.value.wifiOnly && !engine.isWifiConnected()) {
            showToast("Wi-Fi only mode is enabled in Settings.")
            return
        }
        val activeCount = _downloads.value.count { it.status == DownloadStatus.DOWNLOADING }
        val limit = _settings.value.maxConcurrentDownloads.coerceIn(1, 5)
        if (activeCount >= limit) {
            showToast("Download limit ($limit simultaneous) reached. Wait or increase limit in Settings.")
            return
        }
        val duplicate = _downloads.value.firstOrNull {
            it.url == url && (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.WAITING)
        }
        if (duplicate != null) {
            showToast("This link is already downloading.")
            return
        }

        val item = DownloadItem(
            id = UUID.randomUUID().toString(),
            url = url,
            fileName = fileName,
            category = category,
            mimeType = mimeType,
            status = DownloadStatus.WAITING,
            totalBytes = totalBytes,
            supportsResume = supportsResume
        )
        updateItemState(item)
        showToast("Download started: $fileName")
        launchDownloadJob(item)
    }

    private fun launchDownloadJob(item: DownloadItem) {
        val job = viewModelScope.launch {
            val result = engine.executeDownload(item, _settings.value.autoFileNaming) { progressItem ->
                updateItemState(progressItem)
            }
            updateItemState(result)
            if (result.status == DownloadStatus.COMPLETED) {
                refreshLocalFiles()
                showToast("Completed: ${result.fileName}")
            } else if (result.status == DownloadStatus.FAILED) {
                showToast("Failed: ${result.errorMessage}")
            }
        }
        engine.registerJob(item.id, job)
    }

    private fun updateItemState(updated: DownloadItem) {
        val list = _downloads.value.toMutableList()
        val idx = list.indexOfFirst { it.id == updated.id }
        if (idx >= 0) list[idx] = updated else list.add(0, updated)
        _downloads.value = list
        viewModelScope.launch(Dispatchers.IO) {
            db.upsertDownload(updated)
        }
    }

    fun pauseDownload(item: DownloadItem) {
        engine.pauseDownload(item.id)
    }

    fun resumeDownload(item: DownloadItem) {
        if (!engine.isNetworkAvailable()) {
            showToast("Network unavailable.")
            return
        }
        launchDownloadJob(item.copy(status = DownloadStatus.WAITING, errorMessage = ""))
    }

    fun cancelDownload(item: DownloadItem) {
        engine.cancelDownload(item.id)
        updateItemState(item.copy(status = DownloadStatus.CANCELLED, speedBytesPerSec = 0L))
    }

    fun retryDownload(item: DownloadItem) {
        if (!engine.isNetworkAvailable()) {
            showToast("Network unavailable.")
            return
        }
        launchDownloadJob(item.copy(status = DownloadStatus.WAITING, downloadedBytes = 0L, errorMessage = ""))
    }

    fun deleteDownload(item: DownloadItem, deleteFileOnDisk: Boolean) {
        engine.cancelDownload(item.id)
        if (deleteFileOnDisk && item.localPath.isNotBlank()) {
            runCatching { File(item.localPath).delete() }
            runCatching { File("${item.localPath}.part").delete() }
        }
        _downloads.value = _downloads.value.filterNot { it.id == item.id }
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteDownload(item.id)
            refreshLocalFiles()
        }
    }

    fun renameDownload(item: DownloadItem, newName: String) {
        val safe = UrlSecurity.sanitizeFileName(newName, UrlSecurity.extensionFromName(item.fileName))
        if (item.localPath.isNotBlank()) {
            val oldFile = File(item.localPath)
            if (oldFile.exists()) {
                val target = File(oldFile.parentFile, safe)
                if (oldFile.renameTo(target)) {
                    updateItemState(item.copy(fileName = safe, localPath = target.absolutePath))
                    refreshLocalFiles()
                    showToast("Renamed to $safe")
                    return
                }
            }
        }
        updateItemState(item.copy(fileName = safe))
        showToast("Updated name to $safe")
    }

    fun renameLocalFile(file: File, newName: String): Boolean {
        val safe = UrlSecurity.sanitizeFileName(newName, file.extension)
        val target = File(file.parentFile, safe)
        val ok = runCatching { file.renameTo(target) }.getOrDefault(false)
        if (ok) {
            refreshLocalFiles()
            showToast("Renamed to $safe")
        }
        return ok
    }

    fun deleteLocalFiles(files: List<File>) {
        files.forEach { runCatching { it.delete() } }
        refreshLocalFiles()
        showToast("Deleted ${files.size} file(s)")
    }

    // ---- Browser Bookmarks & History ----
    fun toggleBookmark(title: String, url: String) {
        val exists = _bookmarks.value.any { it.url == url }
        viewModelScope.launch(Dispatchers.IO) {
            if (exists) db.removeBookmark(url) else db.addBookmark(title, url)
            _bookmarks.value = db.getAllBookmarks()
        }
        showToast(if (exists) "Bookmark removed" else "Bookmarked")
    }

    fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url == "about:blank") return
        viewModelScope.launch(Dispatchers.IO) {
            db.addHistory(title, url)
            _history.value = db.getHistory()
        }
    }

    fun clearBrowsingHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearBrowsingHistory()
            _history.value = emptyList()
        }
        showToast("Browsing history cleared")
    }

    fun clearDownloadHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearDownloadHistory()
            _downloads.value = emptyList()
        }
        showToast("Download history cleared")
    }

    fun clearTempData() {
        viewModelScope.launch(Dispatchers.IO) {
            getApplication<Application>().cacheDir.deleteRecursively()
            engine.getAllLocalFiles() // keeps completed files safe
        }
        showToast("Temporary cache cleared")
    }

    // ---- Settings & Floating Button ----
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        db.saveSettings(next)

        val ctx = getApplication<Application>()
        if (next.floatingButtonEnabled) {
            if (Settings.canDrawOverlays(ctx)) {
                FloatingButtonService.start(
                    ctx,
                    next.floatingButtonSizeDp,
                    next.floatingButtonAlpha,
                    next.floatingButtonX,
                    next.floatingButtonY
                )
            }
        } else {
            FloatingButtonService.stop(ctx)
        }
    }

    fun shareText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        getApplication<Application>().startActivity(
            Intent.createChooser(intent, "Share link").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
