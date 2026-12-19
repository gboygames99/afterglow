package com.afterglow.app.data

import android.content.Context
import com.afterglow.core.ChatThread
import com.afterglow.core.Links
import com.afterglow.core.MediaKind
import com.afterglow.core.Message
import com.afterglow.core.ParsedExport
import com.afterglow.core.PostKind
import com.afterglow.core.PostRef
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Opens the encrypted database and media vault once per process. */
class Store(context: Context) {
    private val keys = Keys(context)
    val db: Db = Db.open(context, keys.databaseKey())
    val vault = MediaVault(context, keys.mediaKey())
    val prefs = Prefs(context)

    init {
        vault.removeUnfinished()
        vault.clearPlayCache()
    }

    /** True when an earlier import was interrupted (app killed mid-way); its partial data is removed. */
    fun dropUnfinishedImport(): Boolean {
        if (db.meta("import_state") == "running") {
            db.clearAll(); vault.wipe(); return true
        }
        return false
    }

    fun hasData(): Boolean = db.meta("import_state") == "done"

    fun load(): Library {
        backfillSizes()
        return Library(db.load(), db.mediaMap(), db.meta("me"), db.meta("source_name"), db.meta("imported_at")?.toLongOrNull())
    }

    /** Imports made by v1.0.3 didn't record pixel sizes; read them once from the vault. */
    private fun backfillSizes() {
        val missing = db.mediaMap().filter { (_, m) -> m.w == 0 && (m.kind == MediaKind.IMAGE || m.kind == MediaKind.VIDEO) }
        if (missing.isEmpty() || db.meta("sizes_backfilled") == "1") return
        db.tx {
            for ((path, m) in missing) {
                val (w, h) = runCatching {
                    if (m.kind == MediaKind.IMAGE) vault.read(m.vault)?.let(MediaProbe::imageSize) ?: (0 to 0)
                    else vault.playable(m.vault, path.substringAfterLast('.', "mp4"))?.let(MediaProbe::videoSize) ?: (0 to 0)
                }.getOrDefault(0 to 0)
                if (w > 0) db.setMediaSize(path, w, h)
            }
            db.setMeta("sizes_backfilled", "1")
        }
        vault.clearPlayCache()
    }

    fun deleteEverything() {
        db.clearAll()
        db.clearTransfer()
        vault.wipe()
    }
}

/** The imported export plus lookups the screens need. Built once, off the main thread. */
class Library(
    val export: ParsedExport,
    val media: Map<String, MediaInfo>,
    val me: String?,
    val sourceName: String?,
    val importedAt: Long?,
) {
    val threads: List<ChatThread> = export.threads.filter { !it.isRequest }
    val requests: List<ChatThread> = export.threads.filter { it.isRequest }
    val threadById: Map<String, ChatThread> = export.threads.associateBy { it.id }

    /** Newest saved first. */
    val saved: List<PostRef> = export.savedPosts.sortedByDescending { it.timeMs ?: Long.MIN_VALUE }

    /** Saved and history posts merged by URL; saved info wins (it has the richest caption/owner data). */
    val allPosts: Map<String, PostRef> = buildMap {
        export.history.asReversed().forEach { l -> l.posts.forEach { put(it.url, it) } }
        export.likedPosts.forEach { put(it.url, it) }
        export.savedPosts.forEach { put(it.url, it) }
    }

    val savedUrls: Set<String> = export.savedPosts.mapTo(HashSet()) { it.url }

    val reels: List<PostRef> = (saved.filter { it.kind == PostKind.REEL } +
        export.likedPosts.filter { it.kind == PostKind.REEL } +
        export.history.filter { it.key == "videos_watched" || it.key == "stories_viewed" }.flatMap { it.posts }.filter { it.kind == PostKind.REEL })
        .distinctBy { it.url }

    val explore: List<PostRef> = (export.history.flatMap { it.posts } + export.likedPosts)
        .filter { it.shortcode != null }.distinctBy { it.url }

    fun post(url: String): PostRef = allPosts[url] ?: PostRef(url, Links.shortcode(url), Links.kind(url))

    val following = export.peopleLists.firstOrNull { it.file.endsWith("following.html") }

    /** Display names that appear as senders, most chats first; used to pick "you" in Settings. */
    val senders: List<String> = export.threads.flatMap { it.participants }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }

    /** Every photo in a chat, oldest first, for the swipeable photo viewer. */
    fun chatPhotos(t: ChatThread): List<String> = t.messages.flatMap { m -> m.media.filter { it.kind == MediaKind.IMAGE }.map { it.path } }

    /** Things that happened on today's date in earlier years. */
    data class Memory(val yearsAgo: Int, val thread: ChatThread?, val index: Int, val message: Message?, val post: PostRef?)

    fun onThisDay(today: LocalDate = LocalDate.now()): List<Memory> {
        val zone = ZoneId.systemDefault()
        fun match(ms: Long?): Int? {
            ms ?: return null
            val d = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            return if (d.monthValue == today.monthValue && d.dayOfMonth == today.dayOfMonth && d.year < today.year) today.year - d.year else null
        }
        val out = ArrayList<Memory>()
        for (t in threads) {
            val i = t.messages.indexOfFirst { match(it.timeMs) != null && it.text.isNotBlank() }
            if (i >= 0) out += Memory(match(t.messages[i].timeMs)!!, t, i, t.messages[i], null)
        }
        saved.forEach { p -> match(p.timeMs)?.let { out += Memory(it, null, -1, null, p) } }
        return out.sortedBy { it.yearsAgo }.take(12)
    }
}
