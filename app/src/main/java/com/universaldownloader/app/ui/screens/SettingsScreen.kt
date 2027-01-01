package com.universaldownloader.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universaldownloader.app.model.ThemeMode
import com.universaldownloader.app.ui.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        // General
        item {
            SettingsCard("General") {
                Text("Theme", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
                HorizontalDivider()
                SettingSwitchRow(
                    title = "Notifications",
                    subtitle = "Show status updates for active downloads",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(notificationsEnabled = v) } }
                )
                SettingSwitchRow(
                    title = "Auto file naming",
                    subtitle = "Automatically avoid overwriting duplicate filenames",
                    checked = settings.autoFileNaming,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoFileNaming = v) } }
                )
                Text(
                    "Default download folder: App-scoped Downloads/UniversalDownloader/",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Download Settings
        item {
            SettingsCard("Download Settings") {
                Text(
                    "Simultaneous downloads limit: ${settings.maxConcurrentDownloads}",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.maxConcurrentDownloads.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(maxConcurrentDownloads = v.toInt().coerceIn(1, 5)) } },
                    valueRange = 1f..5f,
                    steps = 3
                )
                SettingSwitchRow(
                    title = "Wi-Fi only",
                    subtitle = "Pause new downloads when on mobile data",
                    checked = settings.wifiOnly,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(wifiOnly = v) } }
                )
                SettingSwitchRow(
                    title = "Download confirmation",
                    subtitle = "Review analyzed link details before starting",
                    checked = settings.confirmBeforeDownload,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(confirmBeforeDownload = v) } }
                )
                SettingSwitchRow(
                    title = "Automatic retry",
                    subtitle = "Retry transient network interruptions automatically",
                    checked = settings.autoRetry,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoRetry = v) } }
                )
            }
        }

        // Floating Button
        item {
            val hasOverlay = Settings.canDrawOverlays(context)
            SettingsCard("Floating Download Shortcut") {
                SettingSwitchRow(
                    title = "Enable movable floating icon",
                    subtitle = if (hasOverlay) "Draggable quick-analyze icon over supported screens" else "Requires Android Overlay permission",
                    checked = settings.floatingButtonEnabled && hasOverlay,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable && !Settings.canDrawOverlays(context)) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                            viewModel.showToast("Grant Overlay permission, then toggle again.")
                        } else {
                            viewModel.updateSettings { it.copy(floatingButtonEnabled = wantEnable) }
                        }
                    }
                )
                Text("Button size: ${settings.floatingButtonSizeDp} dp", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.floatingButtonSizeDp.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(floatingButtonSizeDp = v.toInt()) } },
                    valueRange = 42f..72f
                )
                Text("Transparency: ${(settings.floatingButtonAlpha * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.floatingButtonAlpha,
                    onValueChange = { v -> viewModel.updateSettings { it.copy(floatingButtonAlpha = v) } },
                    valueRange = 0.4f..1.0f
                )
                Text(
                    "Note: This shortcut never reads browser cookies, passwords, or private data and never uses Accessibility Services.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Privacy
        item {
            SettingsCard("Privacy & Data") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.clearBrowsingHistory() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Clear History", maxLines = 1) }
                    OutlinedButton(
                        onClick = { viewModel.clearDownloadHistory() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Clear Logs", maxLines = 1) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.clearTempData() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Clear Cache", maxLines = 1) }
                    Button(
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Privacy Policy", maxLines = 1) }
                }
            }
        }

        // About
        item {
            SettingsCard("About") {
                Text("Universal Downloader v1.0.0", fontWeight = FontWeight.Bold)
                Text(
                    "Designed for downloading legally accessible and authorized files with modern Material 3 UX, SSRF-safe link analysis, and scoped storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { showLicensesDialog = true }) {
                    Text("Open-source licenses")
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy Summary", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Universal Downloader stores your downloads, bookmarks, history, and settings strictly on your device. It does not collect personal data, passwords, or browsing cookies, does not run hidden monitoring, and does not bypass DRM or website permissions.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("OK") } }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-Source Licenses", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "• AndroidX Core / Lifecycle / Activity Compose (Apache 2.0)\n• Jetpack Compose & Material 3 (Apache 2.0)\n• Kotlin Coroutines & Kotlinx Serialization (Apache 2.0)",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
