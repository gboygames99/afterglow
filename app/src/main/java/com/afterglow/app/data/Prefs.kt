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
}
