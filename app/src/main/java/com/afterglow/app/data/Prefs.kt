package com.afterglow.app.data

import android.content.Context

/** Non-sensitive switches only. Export content lives in the encrypted database. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var appLock: Boolean
        get() = sp.getBoolean("app_lock", false)
        set(v) = sp.edit().putBoolean("app_lock", v).apply()

    var secureScreen: Boolean
        get() = sp.getBoolean("secure_screen", false)
        set(v) = sp.edit().putBoolean("secure_screen", v).apply()

    /** Load Instagram's embed for each post in the Home feed (uses data). Off = tap to load. */
    var feedMedia: Boolean
        get() = sp.getBoolean("feed_media", true)
        set(v) = sp.edit().putBoolean("feed_media", v).apply()

    /** Move-to-new-account: open posts in the Instagram app ("app") or inside Afterglow ("web"). */
    var transferMode: String
        get() = sp.getString("transfer_mode", "app") ?: "app"
        set(v) = sp.edit().putString("transfer_mode", v).apply()

    var transferAutoNext: Boolean
        get() = sp.getBoolean("transfer_auto_next", true)
        set(v) = sp.edit().putBoolean("transfer_auto_next", v).apply()

    var transferOldestFirst: Boolean
        get() = sp.getBoolean("transfer_oldest_first", true)
        set(v) = sp.edit().putBoolean("transfer_oldest_first", v).apply()

    var transferTipSeen: Boolean
        get() = sp.getBoolean("transfer_tip_seen", false)
        set(v) = sp.edit().putBoolean("transfer_tip_seen", v).apply()

    /** App that opens posts for re-saving: "" = follow the phone's link settings, else a package name. */
    var transferApp: String
        get() = sp.getString("transfer_app", "") ?: ""
        set(v) = sp.edit().putString("transfer_app", v).apply()

    var transferAwaiting: String
        get() = sp.getString("transfer_awaiting", "") ?: ""
        set(v) = sp.edit().putString("transfer_awaiting", v).apply()
}
