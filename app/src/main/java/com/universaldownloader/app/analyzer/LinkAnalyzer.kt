package com.universaldownloader.app.analyzer

import com.universaldownloader.app.model.AnalyzedLink
import com.universaldownloader.app.model.DetectedResource
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.security.UrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Locale

class LinkAnalyzer {

    companion object {
        private const val MAX_REDIRECTS = 8
        private const val TIMEOUT_MS = 14_000
        private const val MAX_HTML_SCAN_BYTES = 256 * 1024
    }

    suspend fun analyze(rawUrl: String): AnalyzedLink = withContext(Dispatchers.IO) {
        val initial = UrlSecurity.validateUrl(rawUrl, resolveDns = true)
        if (!initial.isValid) {
            return@withContext errorResult(rawUrl, initial.errorReason, 0)
        }

        var currentUrl = initial.normalizedUrl
        var redirects = 0

        try {
            while (redirects <= MAX_REDIRECTS) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "HEAD"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("User-Agent", UrlSecurity.BROWSER_USER_AGENT)
                    setRequestProperty("Accept", "*/*")
                }

                val code = try {
                    conn.responseCode
                } catch (_: Exception) {
                    conn.disconnect()
                    return@withContext fallbackGetProbe(rawUrl, currentUrl)
                }

                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location.isNullOrBlank()) {
                        return@withContext errorResult(rawUrl, "Server redirected without a target URL.", code)
                    }
                    val resolved = URL(URL(currentUrl), location).toString()
                    val check = UrlSecurity.validateUrl(resolved, resolveDns = true)
                    if (!check.isValid) {
                        return@withContext errorResult(rawUrl, "Redirect blocked: ${check.errorReason}", code)
                    }
                    currentUrl = check.normalizedUrl
                    redirects++
                    continue
                }

                // Many servers reject HEAD (403/405/501) even when GET works fine
                if (code == 403 || code == 405 || code == 501) {
                    conn.disconnect()
                    return@withContext fallbackGetProbe(rawUrl, currentUrl)
                }

                if (code == 401) {
                    conn.disconnect()
                    return@withContext errorResult(
                        rawUrl,
                        "Access restricted (HTTP 401). This file requires login or permission.",
                        code
                    )
                }

                if (code == 404) {
                    conn.disconnect()
                    return@withContext errorResult(rawUrl, "File not found on server (HTTP 404).", code)
                }

                if (code !in 200..299) {
                    conn.disconnect()
                    return@withContext errorResult(rawUrl, "Server returned error HTTP $code.", code)
                }

                val rawMime = conn.contentType?.substringBefore(";")?.trim()?.lowercase(Locale.US)
                    ?: "application/octet-stream"
                val result = buildResultFromConnection(rawUrl, currentUrl, code, conn)
                conn.disconnect()

                // If server returned HTML webpage, scan it for direct PDF/Video/Audio/Archive links!
                if (rawMime.contains("text/html") && !result.isAvailable) {
                    val found = scanHtmlForDownloadableResources(currentUrl)
                    val msg = if (found.isNotEmpty()) {
                        "Found ${found.size} downloadable file(s) on this webpage. Tap any file below to download."
                    } else {
                        "Webpage detected (HTML) with no direct public PDF/video links. Note: DRM streaming sites (e.g. YouTube/OTT) cannot be downloaded directly."
                    }
                    return@withContext result.copy(
                        statusMessage = msg,
                        pageResources = found
                    )
                }

                return@withContext result
            }

            errorResult(rawUrl, "Too many redirects from server.", 310)
        } catch (e: Exception) {
            errorResult(
                rawUrl,
                e.localizedMessage ?: "Network unavailable or server did not respond.",
                0
            )
        }
    }

    private fun fallbackGetProbe(originalUrl: String, targetUrl: String): AnalyzedLink {
        return try {
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", UrlSecurity.BROWSER_USER_AGENT)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Range", "bytes=0-0")
            }
            val code = conn.responseCode
            val finalUrl = conn.url.toString()
            val rawMime = conn.contentType?.substringBefore(";")?.trim()?.lowercase(Locale.US)
                ?: "application/octet-stream"

            val result = if (code in 200..299 || code == 206) {
                buildResultFromConnection(originalUrl, finalUrl, code, conn)
            } else {
                errorResult(originalUrl, "Access restricted or server refused (HTTP $code).", code)
            }
            conn.disconnect()

            if (!result.isError && rawMime.contains("text/html") && !result.isAvailable) {
                val found = scanHtmlForDownloadableResources(finalUrl)
                val msg = if (found.isNotEmpty()) {
                    "Found ${found.size} downloadable file(s) on this webpage. Tap any file below to download."
                } else {
                    "Webpage detected (HTML) with no direct public PDF/video links. Open it in the Browser tab or check if the site is DRM-protected."
                }
                return result.copy(statusMessage = msg, pageResources = found)
            }
            result
        } catch (e: Exception) {
            errorResult(originalUrl, e.localizedMessage ?: "Unable to connect to server.", 0)
        }
    }

    private fun scanHtmlForDownloadableResources(pageUrl: String): List<DetectedResource> {
        val found = linkedMapOf<String, DetectedResource>()
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", UrlSecurity.BROWSER_USER_AGENT)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*")
            }
            if (conn.responseCode !in 200..299) return emptyList()

            val baos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            conn.inputStream.use { input ->
                while (total < MAX_HTML_SCAN_BYTES) {
                    val r = input.read(buf)
                    if (r == -1) break
                    baos.write(buf, 0, r)
                    total += r
                }
            }
            val html = baos.toString("UTF-8")
            val baseUrl = conn.url

            // Scan href="..." and src="..." for direct PDFs, Videos, Audio, Archives, Docs
            val attrRegex = Regex("""(?:href|src)\s*=\s*["']([^"'#\s]+)["']""", RegexOption.IGNORE_CASE)
            for (m in attrRegex.findAll(html)) {
                val rawLink = m.groupValues[1].replace("&amp;", "&").trim()
                if (rawLink.startsWith("javascript:", true) || rawLink.startsWith("mailto:", true) || rawLink.startsWith("data:", true)) {
                    continue
                }
                val absUrl = runCatching { URL(baseUrl, rawLink).toString() }.getOrNull() ?: continue
                if (!UrlSecurity.isDirectDownloadableUrl(absUrl)) continue
                val ext = UrlSecurity.extensionFromName(absUrl)
                // Prioritize PDFs, Videos, Audio, Archives, Docs (skip tiny UI icons/svgs)
                if (ext in setOf("svg", "ico")) continue
                val cleanName = UrlSecurity.sanitizeFileName(absUrl.substringBefore("?").substringAfterLast("/"), ext)
                val cat = UrlSecurity.categoryFrom(cleanName, "")
                if (cat == FileCategory.IMAGE && (cleanName.contains("logo", true) || cleanName.contains("icon", true))) {
                    continue
                }
                if (!found.containsKey(absUrl)) {
                    found[absUrl] = DetectedResource(absUrl, cleanName, cat, "")
                }
                if (found.size >= 15) break
            }
        } catch (_: Exception) {
            // Best-effort public HTML scan
        } finally {
            conn?.disconnect()
        }
        // Sort so PDFs & Videos appear first!
        return found.values.sortedBy {
            when (it.category) {
                FileCategory.PDF -> 0
                FileCategory.VIDEO -> 1
                FileCategory.AUDIO -> 2
                FileCategory.DOCUMENT -> 3
                FileCategory.ARCHIVE -> 4
                FileCategory.IMAGE -> 5
                FileCategory.OTHER -> 6
            }
        }
    }

    private fun buildResultFromConnection(
        originalUrl: String,
        finalUrl: String,
        code: Int,
        conn: HttpURLConnection
    ): AnalyzedLink {
        val rawMime = conn.contentType?.substringBefore(";")?.trim()?.lowercase(Locale.US)
            ?: "application/octet-stream"
        val disposition = conn.getHeaderField("Content-Disposition")
        val contentLength = extractTotalLength(conn)
        val acceptRanges = conn.getHeaderField("Accept-Ranges")?.lowercase(Locale.US) ?: ""
        val supportsResume = acceptRanges.contains("bytes") || code == 206

        val fileName = extractFileName(disposition, finalUrl, rawMime)
        val ext = UrlSecurity.extensionFromName(fileName)
        val category = UrlSecurity.categoryFrom(fileName, rawMime)

        val isHtmlPage = rawMime.contains("text/html") && !UrlSecurity.isDirectDownloadableUrl(finalUrl) && disposition.isNullOrBlank()
        val statusMsg = if (isHtmlPage) {
            "Webpage detected (HTML). Scanning for downloadable files..."
        } else {
            "Available"
        }

        return AnalyzedLink(
            originalUrl = originalUrl,
            finalUrl = finalUrl,
            fileName = fileName,
            extension = ext.uppercase(Locale.US).ifBlank { "FILE" },
            mimeType = rawMime,
            category = category,
            contentLength = contentLength,
            httpCode = code,
            supportsResume = supportsResume,
            isAvailable = !isHtmlPage,
            statusMessage = statusMsg,
            isError = false
        )
    }

    private fun extractTotalLength(conn: HttpURLConnection): Long {
        val range = conn.getHeaderField("Content-Range")
        if (!range.isNullOrBlank() && range.contains("/")) {
            val total = range.substringAfterLast("/").trim().toLongOrNull()
            if (total != null && total > 0L) return total
        }
        return conn.contentLengthLong
    }

    private fun extractFileName(disposition: String?, url: String, mime: String): String {
        if (!disposition.isNullOrBlank()) {
            val utf8Match = Regex("""filename\*\s*=\s*UTF-8''([^;]+)""", RegexOption.IGNORE_CASE)
                .find(disposition)?.groupValues?.get(1)
            if (!utf8Match.isNullOrBlank()) {
                val decoded = runCatching { URLDecoder.decode(utf8Match, "UTF-8") }.getOrDefault(utf8Match)
                return UrlSecurity.sanitizeFileName(decoded, UrlSecurity.defaultExtForMime(mime))
            }
            val plainMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
                .find(disposition)?.groupValues?.get(1)
            if (!plainMatch.isNullOrBlank()) {
                return UrlSecurity.sanitizeFileName(plainMatch, UrlSecurity.defaultExtForMime(mime))
            }
        }
        val pathPart = runCatching {
            URL(url).path.substringAfterLast("/").takeIf { it.isNotBlank() }
        }.getOrNull() ?: "download"
        val decodedPath = runCatching { URLDecoder.decode(pathPart, "UTF-8") }.getOrDefault(pathPart)
        return UrlSecurity.sanitizeFileName(decodedPath, UrlSecurity.defaultExtForMime(mime))
    }

    private fun errorResult(originalUrl: String, message: String, code: Int) = AnalyzedLink(
        originalUrl = originalUrl,
        finalUrl = originalUrl,
        fileName = "",
        extension = "",
        mimeType = "",
        category = FileCategory.OTHER,
        contentLength = -1L,
        httpCode = code,
        supportsResume = false,
        isAvailable = false,
        statusMessage = message,
        isError = true
    )
}
