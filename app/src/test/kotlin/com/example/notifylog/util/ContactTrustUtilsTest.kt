package com.example.notifylog.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactTrustUtilsTest {

    @Test
    fun `extractCandidateSender pulls individual sender from group title`() {
        assertEquals(
            "Alice",
            ContactTrustUtils.extractCandidateSender("Family Group • Alice", senderHint = null, isGroup = true)
        )
        assertNull(
            ContactTrustUtils.extractCandidateSender("Family Group", senderHint = null, isGroup = true)
        )
        assertEquals(
            "+91 98765 43210",
            ContactTrustUtils.extractCandidateSender("+91 98765 43210", senderHint = null, isGroup = false)
        )
    }

    @Test
    fun `looksLikePhoneNumber distinguishes phone numbers from business display names`() {
        assertTrue(ContactTrustUtils.looksLikePhoneNumber("+91 98765 43210"))
        assertTrue(ContactTrustUtils.looksLikePhoneNumber("9876543210"))
        assertFalse(ContactTrustUtils.looksLikePhoneNumber("Acme Official Business"))
        assertFalse(ContactTrustUtils.looksLikePhoneNumber("~John"))
    }

    @Test
    fun `isExplicitUnsavedPushName catches WhatsApp tilde prefix`() {
        assertTrue(ContactTrustUtils.isExplicitUnsavedPushName("~Unknown Business"))
        assertFalse(ContactTrustUtils.isExplicitUnsavedPushName("Saved Contact"))
    }
}
