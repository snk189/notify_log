package com.example.notifylog.util

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import com.example.notifylog.data.prefs.AppPreferences
import java.util.Locale

object ContactTrustUtils {

    private val DIRECTIONAL_MARKS_REGEX = Regex("""[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF]""")

    /**
     * Extracts the individual sender name or phone number from a notification title / senderHint / group flag.
     */
    fun extractCandidateSender(
        title: String,
        senderHint: String? = null,
        isGroup: Boolean = false
    ): String? {
        val cleanHint = senderHint?.replace(DIRECTIONAL_MARKS_REGEX, "")?.trim()
        if (!cleanHint.isNullOrBlank()) {
            return cleanHint
        }
        val cleanTitle = title.replace(DIRECTIONAL_MARKS_REGEX, "").trim()
        if (cleanTitle.contains(" • ")) {
            return cleanTitle.substringAfterLast(" • ").trim().takeIf { it.isNotBlank() }
        }
        // In a group notification without an individual sender name, do NOT treat the group name as a saved contact
        if (isGroup) return null
        return cleanTitle.takeIf { it.isNotBlank() }
    }

    fun looksLikePhoneNumber(candidate: String): Boolean {
        val cleaned = candidate.replace(DIRECTIONAL_MARKS_REGEX, "").trim()
        val digits = cleaned.count { it.isDigit() }
        if (digits < 7) return false
        // Only allow standard phone number characters
        return cleaned.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')', '.') }
    }

    fun isExplicitUnsavedPushName(candidate: String): Boolean {
        val cleaned = candidate.replace(DIRECTIONAL_MARKS_REGEX, "").trim()
        // WhatsApp prefixes unsaved push/business names in notifications/groups with '~'
        return cleaned.startsWith("~")
    }

    /**
     * Returns true ONLY if:
     * 1) `onlyTrustedContactsForMedia` is turned OFF by user, OR
     * 2) `READ_CONTACTS` is granted AND the sender is verified in Android Contacts:
     *    - Either `personUri` is a ContactsContract lookup URI, OR
     *    - Phone number matches `PhoneLookup`, OR
     *    - Exact (case-insensitive) display name or organization/company name exists in ContactsContract.
     *
     * Unsaved numbers, `~PushName` users, and unsaved WhatsApp Business display names return false.
     */
    fun isSenderTrustedForMedia(
        context: Context,
        title: String,
        senderHint: String? = null,
        isGroup: Boolean = false,
        personUri: String? = null
    ): Boolean {
        if (!AppPreferences.getInstance(context).onlyTrustedContactsForMedia) {
            return true
        }
        if (!PermissionUtils.hasContactsPermission(context)) {
            return false
        }

        // 1. If MessagingStyle Person already carries an Android Contacts lookup URI, it's verified
        if (!personUri.isNullOrBlank() && personUri.startsWith("content://com.android.contacts/", ignoreCase = true)) {
            return true
        }

        val candidate = extractCandidateSender(title, senderHint, isGroup) ?: return false
        if (isExplicitUnsavedPushName(candidate)) {
            return false
        }

        // 2. If it's a phone number (e.g. "+91 98765 43210"), verify via PhoneLookup
        if (looksLikePhoneNumber(candidate)) {
            return isPhoneInContacts(context, candidate)
        }

        // 3. Otherwise it's a display name (e.g. saved contact OR unsaved WhatsApp Business name).
        // Verify exact match in Contacts DISPLAY_NAME or Organization COMPANY so unsaved business names are blocked!
        return isNameOrCompanyInContacts(context, candidate)
    }

    private fun isPhoneInContacts(context: Context, rawPhone: String): Boolean {
        return try {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(rawPhone)
            )
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup._ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun isNameOrCompanyInContacts(context: Context, rawName: String): Boolean {
        val targetLower = rawName.trim().lowercase(Locale.ROOT)
        if (targetLower.isBlank()) return false

        // Check exact display name match
        val matchedDisplayName = try {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                "LOWER(${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY}) = ?",
                arrayOf(targetLower),
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: Exception) {
            false
        }
        if (matchedDisplayName) return true

        // Also check Organization / Company name (in case user saved the business in Contacts under Company field)
        return try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data._ID),
                "${ContactsContract.Data.MIMETYPE} = ? AND LOWER(${ContactsContract.CommonDataKinds.Organization.COMPANY}) = ?",
                arrayOf(ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE, targetLower),
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: Exception) {
            false
        }
    }
}
