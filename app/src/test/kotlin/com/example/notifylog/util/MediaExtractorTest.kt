package com.example.notifylog.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaExtractorTest {

    @Test
    fun `parseMediaHintFromText detects WhatsApp photo`() {
        val result = MediaExtractor.parseMediaHintFromText("📷 Photo")
        assertEquals("photo", result.mediaType)
        assertEquals("Photo", result.mediaName)
    }

    @Test
    fun `parseMediaHintFromText detects WhatsApp sticker`() {
        val result = MediaExtractor.parseMediaHintFromText("💟 Sticker")
        assertEquals("sticker", result.mediaType)
        assertEquals("Sticker", result.mediaName)
    }

    @Test
    fun `parseMediaHintFromText detects WhatsApp video with duration`() {
        val result = MediaExtractor.parseMediaHintFromText("🎥 Video (0:34)")
        assertEquals("video", result.mediaType)
        assertEquals("Video", result.mediaName)
        assertEquals("0:34", result.mediaMeta)
    }

    @Test
    fun `parseMediaHintFromText detects WhatsApp voice note with duration`() {
        val result = MediaExtractor.parseMediaHintFromText("🎤 Voice message (1:12)")
        assertEquals("audio", result.mediaType)
        assertEquals("Voice message", result.mediaName)
        assertEquals("1:12", result.mediaMeta)
    }

    @Test
    fun `parseMediaHintFromText detects WhatsApp PDF document with page count and size`() {
        val result = MediaExtractor.parseMediaHintFromText("📄 invoice_2026.pdf (4 pages • 1.2 MB)")
        assertEquals("document", result.mediaType)
        assertEquals("invoice_2026.pdf", result.mediaName)
        assertEquals("4 pages • 1.2 MB", result.mediaMeta)
    }

    @Test
    fun `parseMediaHintFromText detects GIF`() {
        val result = MediaExtractor.parseMediaHintFromText("🎞️ GIF")
        assertEquals("gif", result.mediaType)
    }

    @Test
    fun `parseMediaHintFromText returns empty for plain text`() {
        val result = MediaExtractor.parseMediaHintFromText("Hey, are we meeting at 5?")
        assertNull(result.mediaType)
        assertNull(result.mediaName)
    }

    @Test
    fun `isRiskyDocument flags executables and scripts and ignores PDFs`() {
        assertTrue(MediaExtractor.isRiskyDocument("update.apk", null))
        assertTrue(MediaExtractor.isRiskyDocument(null, "📄 payroll.exe"))
        assertTrue(MediaExtractor.isRiskyDocument("verify.html", null))
        assertFalse(MediaExtractor.isRiskyDocument("report.pdf", "📄 report.pdf"))
    }
}
