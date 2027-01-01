package com.universaldownloader.app.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.universaldownloader.app.model.DetectedResource
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.security.UrlSecurity
import com.universaldownloader.app.ui.components.FileTypeBadge
import com.universaldownloader.app.ui.viewmodel.MainViewModel
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(viewModel: MainViewModel) {
    val initialUrl by viewModel.browserInitialUrl.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val history by viewModel.history.collectAsState()

    var addressText by remember { mutableStateOf(initialUrl) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var currentTitle by remember { mutableStateOf("Browser") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showDetectedSheet by remember { mutableStateOf(false) }
    val detectedResources = remember { mutableStateListOf<DetectedResource>() }

    val isBookmarked = bookmarks.any { it.url == currentUrl }

    fun navigateTo(input: String) {
        val raw = input.trim()
        if (raw.isEmpty()) return
        val target = when {
            raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
            raw.contains(".") && !raw.contains(" ") -> "https://$raw"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(raw, "UTF-8")}"
        }
        addressText = target
        webViewRef?.loadUrl(target)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Address Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedTextField(
                        value = addressText,
                        onValueChange = { addressText = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        placeholder = { Text("Search Google or enter URL") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigateTo(addressText) })
                    )
                    IconButton(onClick = { showDetectedSheet = true }) {
                        BadgedBox(
                            badge = {
                                if (detectedResources.isNotEmpty()) {
                                    Badge { Text("${detectedResources.size}") }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Detected downloads")
                        }
                    }
                    IconButton(onClick = { viewModel.toggleBookmark(currentTitle, currentUrl) }) {
                        Icon(
                            if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Bookmark",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back")
                    }
                    IconButton(onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() }) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Forward")
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = { navigateTo("https://www.google.com") }) {
                        Icon(Icons.Rounded.Home, contentDescription = "Home")
                    }
                    IconButton(onClick = { showBookmarksDialog = true }) {
                        Icon(Icons.Rounded.History, contentDescription = "Bookmarks & History")
                    }
                    IconButton(onClick = { viewModel.shareText(currentUrl) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share page")
                    }
                }
            }
        }

        // Embedded WebView
        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) currentTitle = title
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    addressText = url
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    addressText = url
                                    viewModel.recordHistory(currentTitle, url)
                                    val smart = UrlSecurity.normalizeSmartUrl(url)
                                    if (UrlSecurity.isDirectDownloadableUrl(smart)) {
                                        val fname = UrlSecurity.sanitizeFileName(smart.substringBefore("?").substringAfterLast("/"))
                                        val cat = UrlSecurity.categoryFrom(fname, "")
                                        if (detectedResources.none { it.url == smart }) {
                                            detectedResources.add(0, DetectedResource(smart, fname, cat, ""))
                                        }
                                    }
                                }
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString()
                                if (!reqUrl.isNullOrBlank() && UrlSecurity.isDirectDownloadableUrl(reqUrl)) {
                                    val ext = UrlSecurity.extensionFromName(reqUrl)
                                    val fname = UrlSecurity.sanitizeFileName(reqUrl.substringBefore("?").substringAfterLast("/"), ext)
                                    val cat = UrlSecurity.categoryFrom(fname, "")
                                    if (cat == FileCategory.PDF || cat == FileCategory.VIDEO || cat == FileCategory.AUDIO || cat == FileCategory.ARCHIVE) {
                                        view?.post {
                                            if (detectedResources.none { it.url == reqUrl }) {
                                                detectedResources.add(0, DetectedResource(reqUrl, fname, cat, ""))
                                            }
                                        }
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val nextUrl = request?.url?.toString() ?: return false
                                val smart = UrlSecurity.normalizeSmartUrl(nextUrl)
                                if (UrlSecurity.isDirectDownloadableUrl(smart)) {
                                    val fname = UrlSecurity.sanitizeFileName(smart.substringBefore("?").substringAfterLast("/"))
                                    val cat = UrlSecurity.categoryFrom(fname, "")
                                    if (detectedResources.none { it.url == smart }) {
                                        detectedResources.add(0, DetectedResource(smart, fname, cat, ""))
                                    }
                                    viewModel.showToast("Downloadable file detected! Tap download icon above.")
                                }
                                return false
                            }
                        }

                        setDownloadListener(DownloadListener { dlUrl, _, contentDisposition, mimeType, _ ->
                            val smart = UrlSecurity.normalizeSmartUrl(dlUrl)
                            val guessed = URLUtil.guessFileName(smart, contentDisposition, mimeType)
                            val cat = UrlSecurity.categoryFrom(guessed, mimeType ?: "")
                            val res = DetectedResource(smart, guessed, cat, mimeType ?: "application/octet-stream")
                            if (detectedResources.none { it.url == smart }) {
                                detectedResources.add(0, res)
                            }
                            viewModel.quickDownloadUrl(smart, guessed, mimeType ?: "")
                        })

                        loadUrl(initialUrl)
                        webViewRef = this
                    }
                }
            )
        }
    }

    if (showDetectedSheet) {
        AlertDialog(
            onDismissRequest = { showDetectedSheet = false },
            title = { Text("Detected Downloadable Files", fontWeight = FontWeight.Bold) },
            text = {
                if (detectedResources.isEmpty()) {
                    Text(
                        "No direct downloadable files detected on this page yet. Tap \"Scan Page for PDF/Video\" below to analyze the current URL.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(detectedResources, key = { it.url }) { res ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.quickDownloadUrl(res.url, res.fileName, res.mimeType)
                                        showDetectedSheet = false
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FileTypeBadge(res.category, size = 38.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(res.fileName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(res.category.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.Download, contentDescription = "Download", tint = MaterialTheme.colorScheme.primary)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDetectedSheet = false
                    viewModel.handleIncomingSharedUrl(currentUrl)
                }) {
                    Text("Scan Page for PDF/Video")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDetectedSheet = false }) { Text("Close") }
            }
        )
    }

    if (showBookmarksDialog) {
        var modalTab by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text("Bookmarks & History", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TabRow(selectedTabIndex = modalTab) {
                        Tab(selected = modalTab == 0, onClick = { modalTab = 0 }, text = { Text("Bookmarks (${bookmarks.size})") })
                        Tab(selected = modalTab == 1, onClick = { modalTab = 1 }, text = { Text("History (${history.size})") })
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        if (modalTab == 0) {
                            if (bookmarks.isEmpty()) {
                                item { Text("No bookmarks saved yet.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp)) }
                            } else {
                                items(bookmarks, key = { it.url }) { bm ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                navigateTo(bm.url)
                                                showBookmarksDialog = false
                                            }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Text(bm.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(bm.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    HorizontalDivider()
                                }
                            }
                        } else {
                            if (history.isEmpty()) {
                                item { Text("No browsing history.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp)) }
                            } else {
                                items(history, key = { it.id }) { h ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                navigateTo(h.url)
                                                showBookmarksDialog = false
                                            }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Text(h.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(h.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksDialog = false }) { Text("Close") }
            }
        )
    }
}
