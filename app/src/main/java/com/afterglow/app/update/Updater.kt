package com.afterglow.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * In-app updates, only when the user taps "Check for updates".
 *
 * Releases come from the public Afterglow repository. The app sends nothing about the
 * export: it reads the latest release's version, downloads the APK over HTTPS, and installs it only if
 *  - its SHA-256 matches the release's SHA256.txt,
 *  - it is the same app, newer than this one, and
 * - it is signed with the Afterglow signing certificate (pinned below; Android also refuses an
 *    update signed with a different key).
 */
object Updater {
    private const val REPO = "gboygames99/afterglow"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val MAX_APK = 150L * 1024 * 1024

    /** SHA-256 of the Afterglow release signing certificate (printed by apksigner in every release build). */
    private const val CERT_SHA256 = "88:66:18:AB:58:2F:62:1A:F7:6B:74:DC:83:D0:F1:43:E1:2B:BA:CE:D0:86:F4:26:60:61:25:33:D4:35:75:DA"

    private data class Asset(val name: String, val url: String, val size: Long)

    data class Available(val versionName: String, val versionCode: Long, val apkUrl: String, val shaUrl: String, val size: Long)

    fun currentVersion(ctx: Context): Pair<String, Long> {
        val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return (p.versionName ?: "?") to p.longVersionCode
    }

    private fun get(url: String, accept: String? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "Afterglow")
        accept?.let { c.setRequestProperty("Accept", it) }
        require(c.url.protocol == "https")
        return c
    }

    /** Returns the newer release, or null when this is already the newest. */
    suspend fun check(ctx: Context): Available? = withContext(Dispatchers.IO) {
        val c = get(API, "application/vnd.github+json")
        val body = try {
            if (c.responseCode == 404) throw IllegalStateException("No releases have been published yet.")
            if (c.responseCode != 200) throw IllegalStateException("Couldn't reach the update server (${c.responseCode}).")
            c.inputStream.use { it.readBytes().decodeToString() }
        } finally { c.disconnect() }
        val r = org.json.JSONObject(body)
        val tag = r.getString("tag_name").trim()
        val code = Regex("""v?\d+\.\d+\.(\d+)""").matchEntire(tag)?.groupValues?.get(1)?.toLongOrNull()
            ?: throw IllegalStateException("Unexpected release name: $tag")
        if (code <= currentVersion(ctx).second) return@withContext null
        val arr = r.optJSONArray("assets") ?: org.json.JSONArray()
        val assets = (0 until arr.length()).map { arr.getJSONObject(it) }.map { Asset(it.getString("name"), it.getString("browser_download_url"), it.optLong("size")) }
        val apk = assets.firstOrNull { it.name.endsWith(".apk") } ?: throw IllegalStateException("The newest release has no APK.")
        val sha = assets.firstOrNull { it.name == "SHA256.txt" } ?: throw IllegalStateException("The newest release has no checksum.")
        Available(tag.removePrefix("v"), code, apk.url, sha.url, apk.size)
    }

    /** Downloads and verifies the APK. Returns the verified file (inside the app's private storage). */
    suspend fun download(ctx: Context, a: Available, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.noBackupFilesDir, "update").apply { deleteRecursively(); mkdirs() }
        val expected = get(a.shaUrl).let { c ->
            try { c.inputStream.use { it.readBytes().decodeToString() } } finally { c.disconnect() }
        }.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()
            ?: throw IllegalStateException("The checksum file is empty.")
        val file = File(dir, "afterglow-${a.versionName}.apk")
        val md = MessageDigest.getInstance("SHA-256")
        val c = get(a.apkUrl)
        try {
            if (c.responseCode != 200) throw IllegalStateException("Download failed (${c.responseCode}).")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: a.size
            if (total > MAX_APK) throw IllegalStateException("The update is unexpectedly large.")
            var got = 0L
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        got += n
                        if (got > MAX_APK) throw IllegalStateException("The update is unexpectedly large.")
                        md.update(buf, 0, n); out.write(buf, 0, n)
                        if (total > 0) onProgress((got.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally { c.disconnect() }
        val actual = md.digest().joinToString("") { "%02x".format(it) }
        if (actual != expected) { file.delete(); throw SecurityException("The download didn't match its checksum, so it wasn't installed.") }
        verifyApk(ctx, file, a.versionCode)
        file
    }

    private fun certSha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) }

    private fun verifyApk(ctx: Context, file: File, versionCode: Long) {
        val pm = ctx.packageManager
        val info = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: run { file.delete(); throw SecurityException("The download isn't a valid app.") }
        val signers = info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
            ?.map { certSha256(it.toByteArray()) }.orEmpty()
        val ok = info.packageName == ctx.packageName && info.longVersionCode == versionCode && signers.contains(CERT_SHA256)
        if (!ok) { file.delete(); throw SecurityException("The download isn't signed by Afterglow, so it wasn't installed.") }
    }

    /** True if Android lets Afterglow install updates (the user allows it once in system settings). */
    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    /** Hands the verified APK to Android's installer. Android shows its own confirmation when it needs one. */
    fun install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { s ->
            s.openWrite("afterglow.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val intent = Intent(ctx, InstallResultReceiver::class.java).setPackage(ctx.packageName)
            val pi = PendingIntent.getBroadcast(ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(pi.intentSender)
        }
    }
}

/** Receives the installer's answer; when Android wants the user to confirm, shows its screen. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                // Only ever launch the system installer's own confirmation screen.
                val target = confirm.resolveActivity(context.packageManager)?.packageName
                if (target != null && target != context.packageName) {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> File(context.noBackupFilesDir, "update").deleteRecursively()
            else -> {
                UpdateEvents.failed.value = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "The update couldn't be installed."
                File(context.noBackupFilesDir, "update").deleteRecursively()
            }
        }
    }
}

object UpdateEvents {
    val failed = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}
