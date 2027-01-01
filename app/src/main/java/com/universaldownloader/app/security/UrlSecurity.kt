package com.universaldownloader.app.security

import com.universaldownloader.app.model.FileCategory
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

data class UrlValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String = "",
    val errorReason: String = ""
)

object UrlSecurity {

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    private val VIDEO_EXT = setOf("mp4", "webm", "mov", "mkv", "avi", "m4v", "3gp")
    private val AUDIO_EXT = setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus")
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    private val PDF_EXT = setOf("pdf")
    private val DOC_EXT = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "rtf", "epub")
    private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "bz2")

    /**
     * Unwraps Google Search redirect URLs (google.com/url?url=...), converts public
     * Google Drive share links (/file/d/<ID>/view -> uc?export=download&id=<ID>),
     * and converts Dropbox dl=0 links to direct download links.
     */
    fun normalizeSmartUrl(raw: String): String {
        var url = raw.trim()
        if (url.isEmpty()) return url

        // 1. Unwrap Google Search redirect links: https://www.google.com/url?...&url=...
        if (url.contains("google.", ignoreCase = true) && url.contains("/url?", ignoreCase = true)) {
            val extracted = extractQueryParam(url, "url") ?: extractQueryParam(url, "q")
            if (!extracted.isNullOrBlank() && (extracted.startsWith("http://", true) || extracted.startsWith("https://", true))) {
                url = extracted
            }
        }

        // 2. Convert public Google Drive file links to direct download links
        val driveFileMatch = Regex("""https?://drive\.google\.com/file/d/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE).find(url)
        if (driveFileMatch != null) {
            val fileId = driveFileMatch.groupValues[1]
            return "https://drive.google.com/uc?export=download&id=$fileId"
        }
        if (url.contains("drive.google.com/open", ignoreCase = true)) {
            val id = extractQueryParam(url, "id")
            if (!id.isNullOrBlank()) {
                return "https://drive.google.com/uc?export=download&id=$id"
            }
        }

        // 3. Convert Google Docs / Slides / Sheets public links to PDF export
        val docsMatch = Regex("""https?://docs\.google\.com/(document|spreadsheets|presentation)/d/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE).find(url)
        if (docsMatch != null) {
            val docType = docsMatch.groupValues[1].lowercase(Locale.US)
            val docId = docsMatch.groupValues[2]
            return "https://docs.google.com/$docType/d/$docId/export?format=pdf"
        }

        // 4. Convert Dropbox share links (dl=0 -> dl=1)
        if (url.contains("dropbox.com/", ignoreCase = true)) {
            url = if (url.contains("dl=0")) url.replace("dl=0", "dl=1")
            else if (!url.contains("dl=1")) {
                val sep = if (url.contains("?")) "&" else "?"
                "$url${sep}dl=1"
            } else url
        }

        return url
    }

    private fun extractQueryParam(url: String, key: String): String? {
        val query = url.substringAfter("?", "").substringBefore("#")
        if (query.isEmpty()) return null
        for (pair in query.split("&")) {
            val eqIdx = pair.indexOf("=")
            if (eqIdx > 0) {
                val k = pair.substring(0, eqIdx)
                if (k.equals(key, ignoreCase = true)) {
                    val v = pair.substring(eqIdx + 1)
                    return runCatching { URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)
                }
            }
        }
        return null
    }

    fun validateUrl(raw: String, resolveDns: Boolean = false): UrlValidationResult {
        val unwrapped = normalizeSmartUrl(raw)
        val trimmed = unwrapped.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult(false, errorReason = "Please paste a valid HTTP or HTTPS download link.")
        }
        val candidate = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else if (!trimmed.contains("://")) {
            "https://$trimmed"
        } else {
            return UrlValidationResult(
                false,
                errorReason = "Unsupported URL scheme. Only HTTP and HTTPS links are allowed."
            )
        }

        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            return UrlValidationResult(false, errorReason = "Invalid URL format. Check the link and try again.")
        }

        val scheme = uri.scheme?.lowercase(Locale.US) ?: ""
        if (scheme != "http" && scheme != "https") {
            return UrlValidationResult(false, errorReason = "Only HTTP and HTTPS links are supported.")
        }

        val host = uri.host?.lowercase(Locale.US)?.trim() ?: ""
        if (host.isEmpty()) {
            return UrlValidationResult(false, errorReason = "The link is missing a valid website domain.")
        }

        if (isBlockedHost(host)) {
            return UrlValidationResult(
                false,
                errorReason = "Access to local or private network addresses is blocked for security."
            )
        }

        if (resolveDns) {
            try {
                val addresses = InetAddress.getAllByName(host)
                for (addr in addresses) {
                    if (isBlockedAddress(addr)) {
                        return UrlValidationResult(
                            false,
                            errorReason = "This link resolves to a private or loopback IP address and was blocked."
                        )
                    }
                }
            } catch (_: Exception) {
                return UrlValidationResult(
                    false,
                    errorReason = "Could not resolve host \"$host\". Check your internet connection or URL."
                )
            }
        }

        return UrlValidationResult(true, normalizedUrl = candidate)
    }

    fun isBlockedHost(host: String): Boolean {
        val h = host.lowercase(Locale.US).removePrefix("[").removeSuffix("]")
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h == "0.0.0.0") {
            return true
        }
        if (h == "::1" || h == "0:0:0:0:0:0:0:1") return true
        if (isPrivateIpv4Literal(h)) return true
        if (h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) return true
        return false
    }

    private fun isPrivateIpv4Literal(host: String): Boolean {
        val parts = host.split(".")
        if (parts.size != 4) return false
        val nums = parts.mapNotNull { it.toIntOrNull() }
        if (nums.size != 4 || nums.any { it !in 0..255 }) return false
        val (a, b, _, _) = nums
        return a == 127 ||
            a == 10 ||
            a == 0 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 100 && b in 64..127)
    }

    private fun isBlockedAddress(addr: InetAddress): Boolean {
        return addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
    }

    fun sanitizeFileName(rawName: String, fallbackExt: String = ""): String {
        val base = rawName
            .substringAfterLast("/")
            .substringAfterLast("\\")
            .replace(Regex("""[<>:"/\\|?*\x00-\x1F]"""), "_")
            .replace(Regex("""\.{2,}"""), ".")
            .trim(' ', '.', '_')

        val safe = if (base.isBlank()) "download_${System.currentTimeMillis()}" else base
        val limited = if (safe.length > 120) {
            val ext = safe.substringAfterLast(".", "")
            val stem = safe.substringBeforeLast(".").take(100)
            if (ext.isNotEmpty() && ext.length <= 10) "$stem.$ext" else safe.take(120)
        } else safe

        return if (!limited.contains(".") && fallbackExt.isNotBlank()) {
            "$limited.${fallbackExt.lowercase(Locale.US).trimStart('.')}"
        } else {
            limited
        }
    }

    fun extensionFromName(name: String): String {
        val clean = name.substringBefore("?").substringBefore("#")
        val ext = clean.substringAfterLast(".", "")
        return if (ext.equals(clean, ignoreCase = true) || ext.length > 8) "" else ext.lowercase(Locale.US)
    }

    fun categoryFrom(fileName: String, mimeType: String): FileCategory {
        val ext = extensionFromName(fileName)
        val mime = mimeType.lowercase(Locale.US)
        return when {
            ext in PDF_EXT || mime.contains("application/pdf") -> FileCategory.PDF
            ext in VIDEO_EXT || mime.startsWith("video/") -> FileCategory.VIDEO
            ext in AUDIO_EXT || mime.startsWith("audio/") -> FileCategory.AUDIO
            ext in IMAGE_EXT || mime.startsWith("image/") -> FileCategory.IMAGE
            ext in ARCHIVE_EXT || mime.contains("zip") || mime.contains("rar") || mime.contains("7z") || mime.contains("tar") || mime.contains("gzip") -> FileCategory.ARCHIVE
            ext in DOC_EXT || mime.startsWith("text/plain") || mime.contains("word") || mime.contains("excel") || mime.contains("spreadsheet") || mime.contains("presentation") || mime.contains("powerpoint") -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    fun defaultExtForMime(mimeType: String): String {
        val mime = mimeType.lowercase(Locale.US).substringBefore(";").trim()
        return when (mime) {
            "application/pdf" -> "pdf"
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            "video/x-matroska" -> "mkv"
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/x-m4a" -> "m4a"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            "audio/flac" -> "flac"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "application/zip" -> "zip"
            "application/x-rar-compressed", "application/vnd.rar" -> "rar"
            "application/x-7z-compressed" -> "7z"
            "text/plain" -> "txt"
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> "pptx"
            else -> ""
        }
    }

    fun isDirectDownloadableUrl(url: String): Boolean {
        val ext = extensionFromName(url)
        return ext in VIDEO_EXT || ext in AUDIO_EXT || ext in IMAGE_EXT ||
            ext in PDF_EXT || ext in DOC_EXT || ext in ARCHIVE_EXT
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "Unknown size"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "—"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return "—"
        val mins = seconds / 60
        val secs = seconds % 60
        return when {
            mins >= 60 -> "${mins / 60}h ${mins % 60}m"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }
}
