package com.afterglow.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Update check, only when the user taps "Check for updates": reads the version number of the latest
 * public release of this repository and, if it's newer, opens that release page in the browser.
 *
 * Afterglow deliberately does NOT download or install APKs itself and does not hold the
 * REQUEST_INSTALL_PACKAGES permission: an app that fetches and installs other APKs looks like a
 * "dropper" to Google Play Protect, so installing stays with the browser and Android's own installer.
 */
object Updater {
    private const val REPO = "gboygames99/afterglow"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    data class Available(val versionName: String, val versionCode: Long, val pageUrl: String)

    fun currentVersion(ctx: Context): Pair<String, Long> {
        val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return (p.versionName ?: "?") to p.longVersionCode
    }

    /** Returns the newer release, or null when this is already the newest. */
    suspend fun check(ctx: Context): Available? = withContext(Dispatchers.IO) {
        val c = URL(API).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "Afterglow")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        val body = try {
            if (c.responseCode == 404) throw IllegalStateException("No releases have been published yet.")
            if (c.responseCode != 200) throw IllegalStateException("Couldn't reach GitHub (${c.responseCode}).")
            c.inputStream.use { it.readBytes().decodeToString() }
        } finally { c.disconnect() }
        val r = org.json.JSONObject(body)
        val tag = r.getString("tag_name").trim()
        val code = Regex("""v?\d+\.\d+\.(\d+)""").matchEntire(tag)?.groupValues?.get(1)?.toLongOrNull()
            ?: throw IllegalStateException("Unexpected release name: $tag")
        if (code <= currentVersion(ctx).second) return@withContext null
        // Only ever open this repository's own release page.
        Available(tag.removePrefix("v"), code, "https://github.com/$REPO/releases/tag/" + Uri.encode(tag))
    }

    fun openReleasePage(ctx: Context, a: Available) {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.pageUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
