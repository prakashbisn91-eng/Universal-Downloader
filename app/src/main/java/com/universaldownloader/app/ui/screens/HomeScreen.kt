package com.universaldownloader.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universaldownloader.app.model.DownloadStatus
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.model.MainTab
import com.universaldownloader.app.security.UrlSecurity
import com.universaldownloader.app.ui.components.FileTypeBadge
import com.universaldownloader.app.ui.components.categoryColor
import com.universaldownloader.app.ui.components.categoryIcon
import com.universaldownloader.app.ui.theme.BrandError
import com.universaldownloader.app.ui.theme.BrandPrimary
import com.universaldownloader.app.ui.theme.BrandSuccess
import com.universaldownloader.app.ui.viewmodel.MainViewModel
import java.io.File

@Composable
fun HomeScreen(viewModel: MainViewModel) {
    val urlInput by viewModel.urlInput.collectAsState()
    val isAnalyzing by viewModel.isAnalyzing.collectAsState()
    val analyzed by viewModel.analyzedLink.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val localFiles by viewModel.localFiles.collectAsState()
    val clipboard = LocalClipboardManager.current

    val activeCount = downloads.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.WAITING }
    val completedCount = downloads.count { it.status == DownloadStatus.COMPLETED }
    val totalDownloadedBytes = downloads.filter { it.status == DownloadStatus.COMPLETED }.sumOf { it.totalBytes.coerceAtLeast(0L) }
    val storageUsedBytes = localFiles.sumOf { it.length() }
    val recent = downloads.take(5)

    val quickCategories = listOf(
        FileCategory.VIDEO,
        FileCategory.AUDIO,
        FileCategory.IMAGE,
        FileCategory.PDF,
        FileCategory.DOCUMENT,
        FileCategory.OTHER
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(BrandPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    Column {
                        Text(
                            text = "Universal Downloader",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Welcome to Universal Downloader",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    IconButton(onClick = { viewModel.showToast("$activeCount active download(s) running.") }) {
                        Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                    }
                    IconButton(onClick = { viewModel.selectTab(MainTab.SETTINGS) }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }
            }
        }

        // Main URL Input Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Download from Link",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { viewModel.setUrlInput(it) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text("Paste your download link here...") },
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                        trailingIcon = {
                            if (urlInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setUrlInput("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val text = clipboard.getText()?.text.orEmpty()
                                if (text.isNotBlank()) {
                                    viewModel.setUrlInput(text.trim())
                                } else {
                                    viewModel.showToast("Clipboard is empty.")
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", maxLines = 1, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = { viewModel.analyzeCurrentUrl() },
                            enabled = !isAnalyzing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            if (isAnalyzing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("Analyze", maxLines = 1, fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                val current = analyzed
                                if (current != null && current.isAvailable) {
                                    viewModel.startDownloadFromAnalyzed(current)
                                } else {
                                    val smart = UrlSecurity.normalizeSmartUrl(urlInput)
                                    if (UrlSecurity.isDirectDownloadableUrl(smart) || smart.contains("drive.google.com/uc", true) || smart.contains("export?format=pdf", true)) {
                                        viewModel.quickDownloadUrl(smart)
                                    } else {
                                        viewModel.analyzeCurrentUrl()
                                    }
                                }
                            },
                            enabled = !isAnalyzing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Download", maxLines = 1, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Link Analyzer Result Card (including discovered PDFs/Videos on HTML pages!)
        analyzed?.let { result ->
            val hasFoundItems = result.isAvailable || result.pageResources.isNotEmpty()
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (hasFoundItems) BrandSuccess.copy(alpha = 0.08f)
                        else BrandError.copy(alpha = 0.08f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (hasFoundItems) BrandSuccess.copy(alpha = 0.45f)
                        else BrandError.copy(alpha = 0.45f)
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = if (hasFoundItems) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (hasFoundItems) BrandSuccess else BrandError
                                )
                                Text(
                                    text = when {
                                        result.isAvailable -> "Link Analysis: Available"
                                        result.pageResources.isNotEmpty() -> "Found ${result.pageResources.size} File(s) on Page"
                                        else -> "Link Notice"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasFoundItems) BrandSuccess else BrandError
                                )
                            }
                            IconButton(onClick = { viewModel.clearAnalyzedLink() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (result.isAvailable) {
                            Text("File name: ${result.fileName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("File type: ${result.extension} (${result.category.label})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("File size: ${UrlSecurity.formatBytes(result.contentLength)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "Resumable: ${if (result.supportsResume) "Yes" else "Not reported"} • HTTP ${result.httpCode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(result.statusMessage, style = MaterialTheme.typography.bodySmall)

                        if (result.pageResources.isNotEmpty()) {
                            HorizontalDivider()
                            result.pageResources.take(6).forEach { res ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.quickDownloadUrl(res.url, res.fileName, res.mimeType)
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FileTypeBadge(res.category, size = 36.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(res.fileName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                        Text(res.category.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Rounded.Download, contentDescription = "Download", tint = BrandPrimary)
                                }
                            }
                        }

                        if (result.isAvailable) {
                            Button(
                                onClick = { viewModel.startDownloadFromAnalyzed(result) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download Now", fontWeight = FontWeight.Bold)
                            }
                        } else if (!result.isError) {
                            OutlinedButton(
                                onClick = { viewModel.openUrlInBrowser(result.finalUrl) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open in In-App Browser")
                            }
                        }
                    }
                }
            }
        }

        // Quick-access Categories
        item {
            Text(
                text = "Categories",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                quickCategories.chunked(3).forEach { rowCats ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowCats.forEach { cat ->
                            val cColor = categoryColor(cat)
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { viewModel.openCategoryInDownloads(cat) },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(cColor.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(categoryIcon(cat), contentDescription = cat.label, tint = cColor, modifier = Modifier.size(20.dp))
                                    }
                                    Text(cat.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dashboard Stat Cards
        item {
            Text(
                text = "Overview",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Active Downloads", "$activeCount", BrandPrimary, Modifier.weight(1f))
                    StatCard("Completed Downloads", "$completedCount", BrandSuccess, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Total Downloaded", UrlSecurity.formatBytes(totalDownloadedBytes), Color(0xFF7C3AED), Modifier.weight(1f))
                    StatCard("Storage Used", UrlSecurity.formatBytes(storageUsedBytes), Color(0xFFD97706), Modifier.weight(1f))
                }
            }
        }

        // Recent Downloads Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Downloads", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (downloads.isNotEmpty()) {
                    TextButton(onClick = { viewModel.selectTab(MainTab.DOWNLOADS) }) {
                        Text("View All")
                    }
                }
            }
        }

        if (recent.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
                        Text("No downloads yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Paste a Google, Drive, PDF, or video URL above, or browse in the Browser tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(recent, key = { it.id }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (item.status == DownloadStatus.COMPLETED && item.localPath.isNotBlank()) {
                                val f = File(item.localPath)
                                if (f.exists()) viewModel.engine.openFile(f)
                                else viewModel.showToast("File was moved or deleted.")
                            } else {
                                viewModel.selectTab(MainTab.DOWNLOADS)
                            }
                        },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FileTypeBadge(item.category, size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.fileName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.category.label} • ${UrlSecurity.formatBytes(if (item.totalBytes > 0) item.totalBytes else item.downloadedBytes)} • ${item.status.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when (item.status) {
                                    DownloadStatus.COMPLETED -> BrandSuccess.copy(alpha = 0.14f)
                                    DownloadStatus.FAILED -> BrandError.copy(alpha = 0.14f)
                                    else -> BrandPrimary.copy(alpha = 0.14f)
                                }
                            ) {
                                Text(
                                    item.status.label,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when (item.status) {
                                        DownloadStatus.COMPLETED -> BrandSuccess
                                        DownloadStatus.FAILED -> BrandError
                                        else -> BrandPrimary
                                    }
                                )
                            }
                        }
                        if (item.status == DownloadStatus.DOWNLOADING && item.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { item.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
