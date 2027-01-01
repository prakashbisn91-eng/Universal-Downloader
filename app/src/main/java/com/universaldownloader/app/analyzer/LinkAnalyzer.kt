package com.universaldownloader.app.analyzer

import com.universaldownloader.app.model.AnalyzedLink
import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.security.UrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Locale

class LinkAnalyzer {

    companion object {
        private const val MAX_REDIRECTS = 6
        private const val TIMEOUT_MS = 12_000
        private const val USER_AGENT = "UniversalDownloader/1.0 (Android)"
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
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "*/*")
                }

                val code = try {
                    conn.responseCode
                } catch (_: Exception) {
                    conn.disconnect()
                    return@withContext fallbackGetProbe(rawUrl, currentUrl)
                }

                // Safe manual redirect following with SSRF re-validation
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

                if (code == HttpURLConnection.HTTP_BAD_METHOD || code == HttpURLConnection.HTTP_NOT_IMPLEMENTED) {
                    conn.disconnect()
                    return@withContext fallbackGetProbe(rawUrl, currentUrl)
                }

                if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                    conn.disconnect()
                    return@withContext errorResult(
                        rawUrl,
                        "Access restricted (HTTP $code). This file may require login, permission, or be protected.",
                        code
                    )
                }

                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    conn.disconnect()
                    return@withContext errorResult(rawUrl, "File not found on server (HTTP 404).", code)
                }

                if (code !in 200..299) {
                    conn.disconnect()
                    return@withContext errorResult(rawUrl, "Server returned error HTTP $code.", code)
                }

                val result = buildResultFromConnection(rawUrl, currentUrl, code, conn)
                conn.disconnect()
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
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Range", "bytes=0-0")
            }
            val code = conn.responseCode
            val result = if (code in 200..299 || code == 206) {
                buildResultFromConnection(originalUrl, conn.url.toString(), code, conn)
            } else {
                errorResult(originalUrl, "Server refused access (HTTP $code).", code)
            }
            conn.disconnect()
            result
        } catch (e: Exception) {
            errorResult(originalUrl, e.localizedMessage ?: "Unable to connect to server.", 0)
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

        val isHtmlPage = rawMime.contains("text/html") && !UrlSecurity.isDirectDownloadableUrl(finalUrl)
        val statusMsg = if (isHtmlPage) {
            "Webpage detected (HTML). Open it in Browser tab to find direct downloadable files."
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
