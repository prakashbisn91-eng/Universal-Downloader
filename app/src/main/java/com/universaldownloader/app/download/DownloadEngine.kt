package com.universaldownloader.app.download

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.universaldownloader.app.model.DownloadItem
import com.universaldownloader.app.model.DownloadStatus
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.security.UrlSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class DownloadEngine(private val context: Context) {

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()
    private val cancelFlags = ConcurrentHashMap<String, Boolean>()

    fun getCategoryDir(category: FileCategory): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "Downloads")
        val dir = File(base, "UniversalDownloader/${category.folderName}")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getAllLocalFiles(): List<File> {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "Downloads")
        val root = File(base, "UniversalDownloader")
        if (!root.exists()) return emptyList()
        return root.walkTopDown().filter { it.isFile && !it.name.endsWith(".part") }.toList()
    }

    fun getUniqueTargetFile(category: FileCategory, desiredName: String, autoRename: Boolean): File {
        val safeName = UrlSecurity.sanitizeFileName(desiredName)
        val dir = getCategoryDir(category)
        val candidate = File(dir, safeName)
        if (!candidate.exists() || !autoRename) return candidate

        val stem = safeName.substringBeforeLast(".", safeName)
        val ext = if (safeName.contains(".")) ".${safeName.substringAfterLast(".")}" else ""
        var counter = 1
        while (File(dir, "$stem ($counter)$ext").exists() && counter < 500) {
            counter++
        }
        return File(dir, "$stem ($counter)$ext")
    }

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun registerJob(id: String, job: Job) {
        activeJobs[id] = job
    }

    fun pauseDownload(id: String) {
        pauseFlags[id] = true
    }

    fun cancelDownload(id: String) {
        cancelFlags[id] = true
        activeJobs[id]?.cancel()
    }

    fun clearFlags(id: String) {
        pauseFlags.remove(id)
        cancelFlags.remove(id)
    }

    suspend fun executeDownload(
        item: DownloadItem,
        autoRename: Boolean,
        onUpdate: (DownloadItem) -> Unit
    ): DownloadItem = withContext(Dispatchers.IO) {
        clearFlags(item.id)
        val check = UrlSecurity.validateUrl(item.url, resolveDns = true)
        if (!check.isValid) {
            return@withContext item.copy(
                status = DownloadStatus.FAILED,
                speedBytesPerSec = 0L,
                errorMessage = check.errorReason
            )
        }

        var current = item.copy(
            url = check.normalizedUrl,
            status = DownloadStatus.DOWNLOADING,
            errorMessage = ""
        )
        onUpdate(current)

        var conn: HttpURLConnection? = null
        var tempFile: File? = null
        try {
            var requestUrl = check.normalizedUrl
            var redirects = 0
            val existingPart = if (item.localPath.isNotBlank()) File("${item.localPath}.part") else null
            val existingBytes = if (existingPart != null && existingPart.exists() && item.supportsResume) existingPart.length() else 0L

            while (redirects < 8) {
                conn = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 25_000
                    setRequestProperty("User-Agent", UrlSecurity.BROWSER_USER_AGENT)
                    setRequestProperty("Accept", "*/*")
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing target URL.")
                    val nextUrl = URL(URL(requestUrl), loc).toString()
                    val v = UrlSecurity.validateUrl(nextUrl, resolveDns = true)
                    if (!v.isValid) throw SecurityException("Blocked unsafe redirect: ${v.errorReason}")
                    requestUrl = v.normalizedUrl
                    redirects++
                    continue
                }
                break
            }

            val activeConn = conn ?: throw IllegalStateException("Connection failed.")
            val code = activeConn.responseCode
            if (code !in 200..299 && code != 206) {
                val msg = when (code) {
                    401, 403 -> "Access denied (HTTP $code). File may require login or be protected."
                    404 -> "File not found (HTTP 404)."
                    else -> "Server error (HTTP $code)."
                }
                return@withContext current.copy(
                    status = DownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    errorMessage = msg
                )
            }

            val responseMime = activeConn.contentType?.substringBefore(";")?.trim()?.lowercase(Locale.US)
                ?: current.mimeType
            val disposition = activeConn.getHeaderField("Content-Disposition")

            // If server returned an HTML webpage instead of a real file, notify clearly!
            if (responseMime.contains("text/html") && disposition.isNullOrBlank() && !UrlSecurity.isDirectDownloadableUrl(requestUrl)) {
                return@withContext current.copy(
                    status = DownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    errorMessage = "Link points to a webpage (HTML), not a direct file. Tap 'Analyze' on Home to scan for PDF/Video links on that page."
                )
            }

            // Refine filename and category using server headers (crucial for Google Drive / redirect links!)
            val refinedName = resolveHeaderFileName(disposition, requestUrl, responseMime, current.fileName)
            val refinedCategory = UrlSecurity.categoryFrom(refinedName, responseMime)
            val targetFile = if (current.localPath.isNotBlank() && File(current.localPath).name == refinedName) {
                File(current.localPath)
            } else {
                getUniqueTargetFile(refinedCategory, refinedName, autoRename)
            }
            tempFile = File("${targetFile.absolutePath}.part")

            val append = (code == 206 && existingBytes > 0L && tempFile.exists())
            val totalLength = when {
                append -> existingBytes + activeConn.contentLengthLong.coerceAtLeast(0L)
                activeConn.contentLengthLong > 0L -> activeConn.contentLengthLong
                else -> current.totalBytes
            }
            val acceptsResume = (activeConn.getHeaderField("Accept-Ranges")?.contains("bytes", true) == true) || code == 206

            current = current.copy(
                fileName = targetFile.name,
                category = refinedCategory,
                mimeType = responseMime.ifBlank { current.mimeType },
                localPath = targetFile.absolutePath,
                totalBytes = totalLength,
                supportsResume = acceptsResume,
                downloadedBytes = if (append) existingBytes else 0L
            )
            onUpdate(current)

            val buffer = ByteArray(16 * 1024)
            var downloaded = if (append) existingBytes else 0L
            var lastTickTime = System.currentTimeMillis()
            var lastTickBytes = downloaded

            activeConn.inputStream.use { input ->
                FileOutputStream(tempFile, append).use { output ->
                    while (isActive) {
                        if (cancelFlags[item.id] == true) {
                            tempFile.delete()
                            return@withContext current.copy(
                                status = DownloadStatus.CANCELLED,
                                speedBytesPerSec = 0L,
                                errorMessage = "Cancelled by user."
                            )
                        }
                        if (pauseFlags[item.id] == true) {
                            return@withContext current.copy(
                                status = DownloadStatus.PAUSED,
                                downloadedBytes = downloaded,
                                speedBytesPerSec = 0L
                            )
                        }

                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastTickTime >= 350L) {
                            val dt = (now - lastTickTime).coerceAtLeast(1L)
                            val speed = ((downloaded - lastTickBytes) * 1000L) / dt
                            lastTickTime = now
                            lastTickBytes = downloaded
                            current = current.copy(
                                downloadedBytes = downloaded,
                                speedBytesPerSec = speed
                            )
                            onUpdate(current)
                        }
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            val moved = tempFile.renameTo(targetFile)
            if (!moved) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            current.copy(
                status = DownloadStatus.COMPLETED,
                totalBytes = targetFile.length(),
                downloadedBytes = targetFile.length(),
                speedBytesPerSec = 0L,
                localPath = targetFile.absolutePath,
                completedAt = System.currentTimeMillis(),
                errorMessage = ""
            )
        } catch (_: CancellationException) {
            tempFile?.delete()
            current.copy(
                status = DownloadStatus.CANCELLED,
                speedBytesPerSec = 0L
            )
        } catch (e: Exception) {
            current.copy(
                status = DownloadStatus.FAILED,
                speedBytesPerSec = 0L,
                errorMessage = e.localizedMessage ?: "Download interrupted. Check connection and retry."
            )
        } finally {
            conn?.disconnect()
            activeJobs.remove(item.id)
            clearFlags(item.id)
        }
    }

    private fun resolveHeaderFileName(disposition: String?, url: String, mime: String, fallback: String): String {
        val ext = UrlSecurity.defaultExtForMime(mime)
        if (!disposition.isNullOrBlank()) {
            val utf8Match = Regex("""filename\*\s*=\s*UTF-8''([^;]+)""", RegexOption.IGNORE_CASE)
                .find(disposition)?.groupValues?.get(1)
            if (!utf8Match.isNullOrBlank()) {
                val decoded = runCatching { URLDecoder.decode(utf8Match, "UTF-8") }.getOrDefault(utf8Match)
                return UrlSecurity.sanitizeFileName(decoded, ext)
            }
            val plainMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
                .find(disposition)?.groupValues?.get(1)
            if (!plainMatch.isNullOrBlank()) {
                return UrlSecurity.sanitizeFileName(plainMatch, ext)
            }
        }
        val currentExt = UrlSecurity.extensionFromName(fallback)
        if (currentExt.isNotBlank()) return UrlSecurity.sanitizeFileName(fallback, ext)
        val fromPath = runCatching { URL(url).path.substringAfterLast("/") }.getOrDefault(fallback)
        return UrlSecurity.sanitizeFileName(fromPath.ifBlank { fallback }, ext)
    }

    fun openFile(file: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val ext = file.extension.lowercase()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open with"))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareFile(file: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val ext = file.extension.lowercase()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Share file").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}
