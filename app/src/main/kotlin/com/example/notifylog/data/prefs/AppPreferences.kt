package com.example.notifylog.data.prefs

import android.content.Context
import android.content.SharedPreferences

class AppPreferences private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "notifylog_prefs"
        private const val KEY_AUTO_SAVE_MEDIA = "auto_save_media"
        private const val KEY_SYNC_WHATSAPP_LOCAL = "sync_whatsapp_local"
        private const val KEY_BATTERY_PROMPT_VISITED = "battery_prompt_visited"
        private const val KEY_TRUSTED_CONTACTS_ONLY_MEDIA = "trusted_contacts_only_media"

        @Volatile
        private var INSTANCE: AppPreferences? = null

        fun getInstance(context: Context): AppPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppPreferences(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    var isAutoSaveMediaEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SAVE_MEDIA, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SAVE_MEDIA, value).apply()

    var isSyncWhatsAppLocalEnabled: Boolean
        get() = prefs.getBoolean(KEY_SYNC_WHATSAPP_LOCAL, true)
        set(value) = prefs.edit().putBoolean(KEY_SYNC_WHATSAPP_LOCAL, value).apply()

    var hasVisitedBatterySettings: Boolean
        get() = prefs.getBoolean(KEY_BATTERY_PROMPT_VISITED, false)
        set(value) = prefs.edit().putBoolean(KEY_BATTERY_PROMPT_VISITED, value).apply()

    var onlyTrustedContactsForMedia: Boolean
        get() = prefs.getBoolean(KEY_TRUSTED_CONTACTS_ONLY_MEDIA, true)
        set(value) = prefs.edit().putBoolean(KEY_TRUSTED_CONTACTS_ONLY_MEDIA, value).apply()
}
