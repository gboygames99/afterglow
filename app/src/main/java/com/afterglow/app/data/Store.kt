package com.afterglow.app.data

import android.content.Context
import com.afterglow.core.ChatThread
import com.afterglow.core.ParsedExport
import com.afterglow.core.PostKind
import com.afterglow.core.PostRef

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

    fun load(): Library = Library(db.load(), db.mediaMap(), db.meta("me"), db.meta("source_name"), db.meta("imported_at")?.toLongOrNull())

    fun deleteEverything() {
        db.clearAll()
        vault.wipe()
    }
}

/** The imported export plus lookups the screens need. */
class Library(
    val export: ParsedExport,
    val media: Map<String, String>,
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

    val reels: List<PostRef> = (saved.filter { it.kind == PostKind.REEL } +
        export.likedPosts.filter { it.kind == PostKind.REEL } +
        export.history.filter { it.key == "videos_watched" || it.key == "stories_viewed" }.flatMap { it.posts }.filter { it.kind == PostKind.REEL })
        .distinctBy { it.url }

    val explore: List<PostRef> = (export.history.flatMap { it.posts } + export.likedPosts)
        .filter { it.shortcode != null }.distinctBy { it.url }

    fun post(url: String): PostRef = allPosts[url] ?: PostRef(url, com.afterglow.core.Links.shortcode(url), com.afterglow.core.Links.kind(url))

    val following = export.peopleLists.firstOrNull { it.file.endsWith("following.html") }

    /** Display names that appear as senders, most chats first; used to pick "you" in Settings. */
    val senders: List<String> = export.threads.flatMap { it.participants }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }
}
