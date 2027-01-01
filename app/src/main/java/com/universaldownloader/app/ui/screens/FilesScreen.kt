package com.universaldownloader.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.model.SortOption
import com.universaldownloader.app.security.UrlSecurity
import com.universaldownloader.app.ui.components.FileTypeBadge
import com.universaldownloader.app.ui.theme.BrandError
import com.universaldownloader.app.ui.theme.BrandPrimary
import com.universaldownloader.app.ui.viewmodel.MainViewModel
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(viewModel: MainViewModel) {
    val files by viewModel.localFiles.collectAsState()

    var selectedCategory by remember { mutableStateOf<FileCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }
    var sortOption by remember { mutableStateOf(SortOption.NEWEST) }
    var showSortMenu by remember { mutableStateOf(false) }
    val selectedPaths = remember { mutableStateListOf<String>() }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var renameText by remember { mutableStateOf("") }

    val filtered = remember(files, selectedCategory, searchQuery, sortOption) {
        val base = files.filter { f ->
            val cat = UrlSecurity.categoryFrom(f.name, "")
            val matchCat = selectedCategory == null || cat == selectedCategory
            val matchQuery = searchQuery.isBlank() || f.name.contains(searchQuery, ignoreCase = true)
            matchCat && matchQuery
        }
        when (sortOption) {
            SortOption.NEWEST -> base.sortedByDescending { it.lastModified() }
            SortOption.OLDEST -> base.sortedBy { it.lastModified() }
            SortOption.NAME_ASC -> base.sortedBy { it.name.lowercase(Locale.US) }
            SortOption.SIZE_DESC -> base.sortedByDescending { it.length() }
        }
    }

    val multiSelectMode = selectedPaths.isNotEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (multiSelectMode) "${selectedPaths.size} selected" else "Files",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (multiSelectMode) {
                        if (selectedPaths.size == 1) {
                            IconButton(onClick = {
                                val f = File(selectedPaths.first())
                                renameTarget = f
                                renameText = f.name
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename")
                            }
                            IconButton(onClick = {
                                viewModel.engine.shareFile(File(selectedPaths.first()))
                            }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share")
                            }
                        }
                        IconButton(onClick = {
                            viewModel.deleteLocalFiles(selectedPaths.map { File(it) })
                            selectedPaths.clear()
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = BrandError)
                        }
                        IconButton(onClick = { selectedPaths.clear() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    } else {
                        IconButton(onClick = { isGridView = !isGridView }) {
                            Icon(if (isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView, contentDescription = "Toggle view")
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.Rounded.Sort, contentDescription = "Sort")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                SortOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        onClick = {
                                            sortOption = opt
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Search downloaded files...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All (${files.size})") }
                )
                FileCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.folderName) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No files in this folder yet. Long-press any file to multi-select.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.absolutePath }) { f ->
                    val cat = UrlSecurity.categoryFrom(f.name, "")
                    val isSel = f.absolutePath in selectedPaths
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (multiSelectMode) {
                                        if (isSel) selectedPaths.remove(f.absolutePath) else selectedPaths.add(f.absolutePath)
                                    } else {
                                        viewModel.engine.openFile(f)
                                    }
                                },
                                onLongClick = {
                                    if (isSel) selectedPaths.remove(f.absolutePath) else selectedPaths.add(f.absolutePath)
                                }
                            ),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSel) BrandPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.dp, if (isSel) BrandPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FileTypeBadge(cat, size = 48.dp)
                            Text(f.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            Text(UrlSecurity.formatBytes(f.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.absolutePath }) { f ->
                    val cat = UrlSecurity.categoryFrom(f.name, "")
                    val isSel = f.absolutePath in selectedPaths
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (multiSelectMode) {
                                        if (isSel) selectedPaths.remove(f.absolutePath) else selectedPaths.add(f.absolutePath)
                                    } else {
                                        viewModel.engine.openFile(f)
                                    }
                                },
                                onLongClick = {
                                    if (isSel) selectedPaths.remove(f.absolutePath) else selectedPaths.add(f.absolutePath)
                                }
                            ),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSel) BrandPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.dp, if (isSel) BrandPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FileTypeBadge(cat, size = 42.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(f.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${cat.folderName} • ${UrlSecurity.formatBytes(f.length())}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSel) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = BrandPrimary, modifier = Modifier.size(22.dp))
                            } else {
                                IconButton(onClick = { viewModel.engine.shareFile(f) }) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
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
                    if (renameText.isNotBlank()) {
                        viewModel.renameLocalFile(target, renameText)
                        selectedPaths.clear()
                    }
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}
