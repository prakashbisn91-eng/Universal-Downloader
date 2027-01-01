package com.universaldownloader.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universaldownloader.app.model.DownloadItem
import com.universaldownloader.app.model.DownloadStatus
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.model.FilterOption
import com.universaldownloader.app.model.SortOption
import com.universaldownloader.app.security.UrlSecurity
import com.universaldownloader.app.ui.components.FileTypeBadge
import com.universaldownloader.app.ui.theme.BrandError
import com.universaldownloader.app.ui.theme.BrandPrimary
import com.universaldownloader.app.ui.theme.BrandSuccess
import com.universaldownloader.app.ui.viewmodel.MainViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(viewModel: MainViewModel) {
    val allDownloads by viewModel.downloads.collectAsState()
    val selectedFilter by viewModel.selectedDownloadsFilter.collectAsState()
    val sortOption by viewModel.downloadsSort.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DownloadItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var infoTarget by remember { mutableStateOf<DownloadItem?>(null) }

    val filtered = remember(allDownloads, selectedFilter, sortOption, searchQuery) {
        val base = allDownloads.filter { item ->
            val matchesQuery = searchQuery.isBlank() ||
                item.fileName.contains(searchQuery, ignoreCase = true) ||
                item.url.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                FilterOption.ALL -> true
                FilterOption.DOWNLOADING -> item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.WAITING || item.status == DownloadStatus.PAUSED
                FilterOption.COMPLETED -> item.status == DownloadStatus.COMPLETED
                FilterOption.FAILED -> item.status == DownloadStatus.FAILED || item.status == DownloadStatus.CANCELLED
                FilterOption.VIDEOS -> item.category == FileCategory.VIDEO
                FilterOption.AUDIO -> item.category == FileCategory.AUDIO
                FilterOption.IMAGES -> item.category == FileCategory.IMAGE
                FilterOption.DOCUMENTS -> item.category == FileCategory.PDF || item.category == FileCategory.DOCUMENT
            }
            matchesQuery && matchesFilter
        }
        when (sortOption) {
            SortOption.NEWEST -> base.sortedByDescending { it.createdAt }
            SortOption.OLDEST -> base.sortedBy { it.createdAt }
            SortOption.NAME_ASC -> base.sortedBy { it.fileName.lowercase(Locale.US) }
            SortOption.SIZE_DESC -> base.sortedByDescending { it.totalBytes.coerceAtLeast(it.downloadedBytes) }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Downloads", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Rounded.Sort, contentDescription = "Sort")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label) },
                                onClick = {
                                    viewModel.setDownloadsSort(opt)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Search downloads...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterOption.entries.forEach { opt ->
                    FilterChip(
                        selected = selectedFilter == opt,
                        onClick = { viewModel.setDownloadsFilter(opt) },
                        label = { Text(opt.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No downloads match your filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    DownloadItemCard(
                        item = item,
                        onPause = { viewModel.pauseDownload(item) },
                        onResume = { viewModel.resumeDownload(item) },
                        onCancel = { viewModel.cancelDownload(item) },
                        onRetry = { viewModel.retryDownload(item) },
                        onOpen = {
                            val f = File(item.localPath)
                            if (f.exists()) viewModel.engine.openFile(f)
                            else viewModel.showToast("File not found on storage.")
                        },
                        onShare = {
                            val f = File(item.localPath)
                            if (f.exists()) viewModel.engine.shareFile(f)
                            else viewModel.shareText(item.url)
                        },
                        onRename = {
                            renameTarget = item
                            renameText = item.fileName
                        },
                        onDelete = { viewModel.deleteDownload(item, deleteFileOnDisk = true) },
                        onInfo = { infoTarget = item }
                    )
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename File", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameText.isNotBlank()) viewModel.renameDownload(target, renameText)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    infoTarget?.let { item ->
        val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
        AlertDialog(
            onDismissRequest = { infoTarget = null },
            title = { Text("File Information", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Name: ${item.fileName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("Category: ${item.category.label}", style = MaterialTheme.typography.bodySmall)
                    Text("MIME: ${item.mimeType}", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${UrlSecurity.formatBytes(if (item.totalBytes > 0) item.totalBytes else item.downloadedBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("Status: ${item.status.label}", style = MaterialTheme.typography.bodySmall)
                    Text("Added: ${fmt.format(Date(item.createdAt))}", style = MaterialTheme.typography.bodySmall)
                    Text("Resumable: ${if (item.supportsResume) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
                    if (item.errorMessage.isNotBlank()) {
                        Text("Error: ${item.errorMessage}", style = MaterialTheme.typography.bodySmall, color = BrandError)
                    }
                    Text("URL: ${item.url}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            },
            confirmButton = {
                TextButton(onClick = { infoTarget = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun DownloadItemCard(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }
    val statusColor = when (item.status) {
        DownloadStatus.COMPLETED -> BrandSuccess
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> BrandError
        else -> BrandPrimary
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FileTypeBadge(item.category, size = 44.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.fileName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${item.category.label} • ${UrlSecurity.formatBytes(item.downloadedBytes)} / ${UrlSecurity.formatBytes(item.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.14f)) {
                            Text(
                                item.status.label,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                        Text(
                            fmt.format(Date(item.createdAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        if (item.status == DownloadStatus.COMPLETED) {
                            DropdownMenuItem(
                                text = { Text("Open") },
                                leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) },
                                onClick = { menuExpanded = false; onOpen() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                            onClick = { menuExpanded = false; onShare() }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { menuExpanded = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text("File info") },
                            leadingIcon = { Icon(Icons.Rounded.Info, null) },
                            onClick = { menuExpanded = false; onInfo() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = BrandError) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = BrandError) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }

            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.WAITING) {
                LinearProgressIndicator(
                    progress = { if (item.totalBytes > 0) item.progress else 0.15f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(7.dp))
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (item.status == DownloadStatus.DOWNLOADING) "${(item.progress * 100).toInt()}% • ${UrlSecurity.formatSpeed(item.speedBytesPerSec)}"
                        else item.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (item.etaSeconds >= 0) "ETA ${UrlSecurity.formatEta(item.etaSeconds)}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (item.errorMessage.isNotBlank() && item.status == DownloadStatus.FAILED) {
                Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = BrandError)
            }

            // Inline Action Controls
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when (item.status) {
                    DownloadStatus.DOWNLOADING -> {
                        TextButton(onClick = onPause) {
                            Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pause")
                        }
                        TextButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Cancel, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cancel")
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        TextButton(onClick = onResume) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Resume")
                        }
                        TextButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Cancel, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cancel")
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        TextButton(onClick = onRetry) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry")
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        TextButton(onClick = onOpen) {
                            Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open")
                        }
                        TextButton(onClick = onShare) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                    DownloadStatus.WAITING -> Unit
                }
            }
        }
    }
}
