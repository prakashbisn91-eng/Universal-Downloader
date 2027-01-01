package com.universaldownloader.app

import com.universaldownloader.app.model.FileCategory
import com.universaldownloader.app.security.UrlSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlSecurityTest {

    @Test
    fun blocksUnsafeSchemesAndPrivateHosts() {
        assertFalse(UrlSecurity.validateUrl("file:///etc/passwd").isValid)
        assertFalse(UrlSecurity.validateUrl("javascript:alert(1)").isValid)
        assertFalse(UrlSecurity.validateUrl("http://localhost:8080/secret").isValid)
        assertFalse(UrlSecurity.validateUrl("http://127.0.0.1/admin").isValid)
        assertFalse(UrlSecurity.validateUrl("http://192.168.1.1/router").isValid)
        assertFalse(UrlSecurity.validateUrl("http://10.0.0.1/internal").isValid)
        assertFalse(UrlSecurity.validateUrl("http://169.254.169.254/latest/meta-data").isValid)
    }

    @Test
    fun unwrapsGoogleSearchAndGoogleDriveLinks() {
        val gSearch = "https://www.google.com/url?sa=t&url=https%3A%2F%2Fncert.nic.in%2Fbook.pdf&ved=123"
        assertEquals("https://ncert.nic.in/book.pdf", UrlSecurity.normalizeSmartUrl(gSearch))

        val gDrive = "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view?usp=sharing"
        assertEquals(
            "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrStUvWxYz",
            UrlSecurity.normalizeSmartUrl(gDrive)
        )
    }

    @Test
    fun acceptsValidPublicUrls() {
        val ok = UrlSecurity.validateUrl("https://example.com/files/report.pdf")
        assertTrue(ok.isValid)
        assertEquals("https://example.com/files/report.pdf", ok.normalizedUrl)
    }

    @Test
    fun sanitizesDangerousFileNames() {
        val clean = UrlSecurity.sanitizeFileName("../my<bad>:file?.pdf")
        assertFalse(clean.contains("/"))
        assertFalse(clean.contains("<"))
        assertFalse(clean.contains(":"))
        assertTrue(clean.endsWith(".pdf"))
    }

    @Test
    fun detectsCategoriesAndFormatsBytes() {
        assertEquals(FileCategory.PDF, UrlSecurity.categoryFrom("notes.pdf", ""))
        assertEquals(FileCategory.VIDEO, UrlSecurity.categoryFrom("clip.mp4", ""))
        assertEquals(FileCategory.AUDIO, UrlSecurity.categoryFrom("track.mp3", ""))
        assertEquals(FileCategory.IMAGE, UrlSecurity.categoryFrom("photo.webp", ""))
        assertEquals(FileCategory.ARCHIVE, UrlSecurity.categoryFrom("backup.zip", ""))
        assertEquals(FileCategory.DOCUMENT, UrlSecurity.categoryFrom("sheet.xlsx", ""))
        assertEquals("1.50 MB", UrlSecurity.formatBytes(1024L * 1024L + 512L * 1024L))
        assertEquals("Unknown size", UrlSecurity.formatBytes(-1L))
    }
}
