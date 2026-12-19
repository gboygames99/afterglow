package com.afterglow.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.afterglow.core.ChatThread
import com.afterglow.core.Comment
import com.afterglow.core.LinkPreview
import com.afterglow.core.MediaKind
import com.afterglow.core.MediaRef
import com.afterglow.core.Message
import com.afterglow.core.ParsedExport
import com.afterglow.core.PeopleList
import com.afterglow.core.Person
import com.afterglow.core.PostKind
import com.afterglow.core.PostList
import com.afterglow.core.PostRef
import com.afterglow.core.Profile
import com.afterglow.core.SavedCollection
import com.afterglow.core.SearchItem
import com.afterglow.core.Story
import com.afterglow.core.Track
import com.afterglow.core.Transfer
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** A media file in the vault, with its pixel size (0 when unknown). */
data class MediaInfo(val vault: String, val kind: MediaKind, val w: Int, val h: Int) {
    val aspect: Float get() = if (w > 0 && h > 0) w.toFloat() / h else 0f
}

/** SQLCipher database (AES-256, raw 256-bit key) holding everything read from the export. */
class Db private constructor(private val db: SupportSQLiteDatabase) {

    companion object {
        private const val VERSION = 3
        @Volatile private var loaded = false

        fun open(context: Context, key: ByteArray): Db {
            if (!loaded) { System.loadLibrary("sqlcipher"); loaded = true }
            val hex = key.joinToString("") { "%02x".format(it) }
            key.fill(0)
            val config = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name("afterglow.db")
                .callback(object : SupportSQLiteOpenHelper.Callback(VERSION) {
                    override fun onCreate(db: SupportSQLiteDatabase) = SCHEMA.forEach { db.execSQL(it) }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        // v2: pixel size of each media file, so screens can reserve space before decoding (no jumps).
                        if (oldVersion < 2) {
                            db.execSQL("ALTER TABLE media ADD COLUMN w INTEGER DEFAULT 0")
                            db.execSQL("ALTER TABLE media ADD COLUMN h INTEGER DEFAULT 0")
                        }
                        // v3: progress of moving saves to a new account.
                        if (oldVersion < 3) db.execSQL(TRANSFER_TABLE)
                    }
                })
                .build()
            return Db(SupportOpenHelperFactory("x'$hex'".toByteArray()).create(config).writableDatabase)
        }

        private val TABLES = listOf("threads", "messages", "posts", "collections", "music", "stories", "people", "searches", "comments", "media", "meta")

        val SCHEMA = listOf(
            "CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)",
            "CREATE TABLE threads(id TEXT PRIMARY KEY, ord INTEGER, title TEXT, is_request INTEGER)",
            """CREATE TABLE messages(thread_id TEXT, idx INTEGER, sender TEXT, text TEXT, time_ms INTEGER, date_text TEXT,
                media TEXT, links TEXT, preview_text TEXT, preview_url TEXT, reactions TEXT)""",
            "CREATE INDEX idx_msg_thread ON messages(thread_id, idx)",
            """CREATE TABLE posts(list TEXT, idx INTEGER, url TEXT, shortcode TEXT, kind TEXT, caption TEXT, owner_user TEXT,
                owner_name TEXT, hashtags TEXT, time_ms INTEGER, date_text TEXT)""",
            "CREATE INDEX idx_posts_list ON posts(list, idx)",
            "CREATE TABLE collections(idx INTEGER, name TEXT, time_ms INTEGER, urls TEXT)",
            "CREATE TABLE music(idx INTEGER, title TEXT, artist TEXT, time_ms INTEGER, date_text TEXT)",
            "CREATE TABLE stories(idx INTEGER, caption TEXT, media_kind TEXT, media_path TEXT, time_ms INTEGER, date_text TEXT)",
            "CREATE TABLE people(list_idx INTEGER, list_title TEXT, list_file TEXT, idx INTEGER, username TEXT, name TEXT, url TEXT, time_ms INTEGER)",
            "CREATE TABLE searches(idx INTEGER, term TEXT, time_ms INTEGER)",
            "CREATE TABLE comments(idx INTEGER, text TEXT, owner TEXT, media_kind TEXT, media_path TEXT, time_ms INTEGER, date_text TEXT)",
            "CREATE TABLE media(path TEXT PRIMARY KEY, vault TEXT, kind TEXT, w INTEGER DEFAULT 0, h INTEGER DEFAULT 0)",
            TRANSFER_TABLE,
        )

        /** Not cleared by a re-import: progress follows the post links, which stay the same. */
        const val TRANSFER_TABLE = "CREATE TABLE IF NOT EXISTS transfer(key TEXT PRIMARY KEY, state TEXT, at INTEGER)"
    }

    private inline fun <T> query(sql: String, vararg args: Any?, crossinline map: (Cursor) -> T): List<T> =
        db.query(sql, args).use { c -> buildList { while (c.moveToNext()) add(map(c)) } }

    private fun Cursor.str(i: Int) = getString(i) ?: ""
    private fun Cursor.strOrNull(i: Int) = if (isNull(i)) null else getString(i)
    private fun Cursor.longOrNull(i: Int) = if (isNull(i)) null else getLong(i)
    private fun lines(s: String) = s.split('\n').filter { it.isNotEmpty() }

    fun <T> tx(block: () -> T): T {
        db.beginTransaction()
        try { val r = block(); db.setTransactionSuccessful(); return r } finally { db.endTransaction() }
    }

    fun meta(k: String): String? = query("SELECT v FROM meta WHERE k=?", k) { it.strOrNull(0) }.firstOrNull()

    fun setMeta(k: String, v: String?) {
        if (v == null) db.delete("meta", "k=?", arrayOf(k))
        else db.insert("meta", CONFLICT_REPLACE, ContentValues().apply { put("k", k); put("v", v) })
    }

    fun transferStates(): Map<String, Transfer.State> = query("SELECT key, state FROM transfer") {
        it.str(0) to runCatching { Transfer.State.valueOf(it.str(1)) }.getOrDefault(Transfer.State.DONE)
    }.toMap()

    fun setTransfer(key: String, state: Transfer.State?) {
        if (state == null) db.delete("transfer", "key=?", arrayOf(key))
        else db.insert("transfer", CONFLICT_REPLACE, ContentValues().apply { put("key", key); put("state", state.name); put("at", System.currentTimeMillis()) })
    }

    /** Items marked done since [sinceMs] (for "today"). */
    fun transferDoneSince(sinceMs: Long): Int = query("SELECT COUNT(*) FROM transfer WHERE state='DONE' AND at>=?", sinceMs) { it.getInt(0) }.first()

    fun clearTransfer() { db.execSQL("DELETE FROM transfer") }

    fun clearAll() = tx { TABLES.forEach { db.execSQL("DELETE FROM $it") } }

    fun putMedia(path: String, vault: String, kind: MediaKind, w: Int = 0, h: Int = 0) {
        db.insert("media", CONFLICT_REPLACE, ContentValues().apply {
            put("path", path); put("vault", vault); put("kind", kind.name); put("w", w); put("h", h)
        })
    }

    fun setMediaSize(path: String, w: Int, h: Int) {
        db.update("media", CONFLICT_REPLACE, ContentValues().apply { put("w", w); put("h", h) }, "path=?", arrayOf(path))
    }

    fun mediaMap(): Map<String, MediaInfo> = query("SELECT path, vault, kind, w, h FROM media") {
        it.str(0) to MediaInfo(it.str(1), runCatching { MediaKind.valueOf(it.str(2)) }.getOrDefault(MediaKind.OTHER), it.getInt(3), it.getInt(4))
    }.toMap()

    private fun encMedia(m: List<MediaRef>) = m.joinToString("\n") { "${it.kind.name}|${it.path}" }
    private fun decMedia(s: String) = lines(s).mapNotNull { l ->
        val k = l.substringBefore('|'); val p = l.substringAfter('|', "")
        if (p.isEmpty()) null else MediaRef(p, runCatching { MediaKind.valueOf(k) }.getOrDefault(MediaKind.OTHER))
    }

    /** Writes the whole export (after [clearAll]); media rows are written separately as files are encrypted. */
    fun save(p: ParsedExport, me: String?) = tx {
        setMeta("owner", p.exportOwner)
        setMeta("me", me)
        setMeta("profile.username", p.profile.username)
        setMeta("profile.name", p.profile.name)
        setMeta("profile.bio", p.profile.bio)
        setMeta("profile.photo", p.profile.photo?.let { encMedia(listOf(it)) })
        setMeta("profile_photos", encMedia(p.profilePhotos))
        setMeta("other_media", encMedia(p.otherMedia))
        setMeta("warnings", p.warnings.joinToString("\n"))
        p.threads.forEachIndexed { ti, t ->
            db.insert("threads", CONFLICT_REPLACE, ContentValues().apply {
                put("id", t.id); put("ord", ti); put("title", t.title); put("is_request", if (t.isRequest) 1 else 0)
            })
            t.messages.forEachIndexed { i, m ->
                db.insert("messages", CONFLICT_REPLACE, ContentValues().apply {
                    put("thread_id", t.id); put("idx", i); put("sender", m.sender); put("text", m.text)
                    put("time_ms", m.timeMs); put("date_text", m.dateText); put("media", encMedia(m.media))
                    put("links", m.links.joinToString("\n")); put("preview_text", m.preview?.text)
                    put("preview_url", m.preview?.url); put("reactions", m.reactions.joinToString("\n"))
                })
            }
        }
        fun posts(list: String, ps: List<PostRef>) = ps.forEachIndexed { i, x ->
            db.insert("posts", CONFLICT_REPLACE, ContentValues().apply {
                put("list", list); put("idx", i); put("url", x.url); put("shortcode", x.shortcode); put("kind", x.kind.name)
                put("caption", x.caption); put("owner_user", x.ownerUsername); put("owner_name", x.ownerName)
                put("hashtags", x.hashtags.joinToString(" ")); put("time_ms", x.timeMs); put("date_text", x.dateText)
            })
        }
        posts("saved", p.savedPosts)
        posts("liked", p.likedPosts)
        setMeta("history_lists", p.history.joinToString("\n") { "${it.key}|${it.title}" })
        p.history.forEach { posts("h:${it.key}", it.posts) }
        p.collections.forEachIndexed { i, c ->
            db.insert("collections", CONFLICT_REPLACE, ContentValues().apply {
                put("idx", i); put("name", c.name); put("time_ms", c.timeMs); put("urls", c.itemUrls.joinToString("\n"))
            })
        }
        p.music.forEachIndexed { i, m ->
            db.insert("music", CONFLICT_REPLACE, ContentValues().apply {
                put("idx", i); put("title", m.title); put("artist", m.artist); put("time_ms", m.timeMs); put("date_text", m.dateText)
            })
        }
        p.stories.forEachIndexed { i, s ->
            db.insert("stories", CONFLICT_REPLACE, ContentValues().apply {
                put("idx", i); put("caption", s.caption); put("media_kind", s.media?.kind?.name); put("media_path", s.media?.path)
                put("time_ms", s.timeMs); put("date_text", s.dateText)
            })
        }
        p.peopleLists.forEachIndexed { li, l ->
            l.people.forEachIndexed { i, x ->
                db.insert("people", CONFLICT_REPLACE, ContentValues().apply {
                    put("list_idx", li); put("list_title", l.title); put("list_file", l.file); put("idx", i)
                    put("username", x.username); put("name", x.name); put("url", x.url); put("time_ms", x.timeMs)
                })
            }
        }
        p.searches.forEachIndexed { i, s ->
            db.insert("searches", CONFLICT_REPLACE, ContentValues().apply { put("idx", i); put("term", s.term); put("time_ms", s.timeMs) })
        }
        p.comments.forEachIndexed { i, c ->
            db.insert("comments", CONFLICT_REPLACE, ContentValues().apply {
                put("idx", i); put("text", c.text); put("owner", c.mediaOwner); put("media_kind", c.media?.kind?.name)
                put("media_path", c.media?.path); put("time_ms", c.timeMs); put("date_text", c.dateText)
            })
        }
    }

    /** Reads everything back. The export is small (a few MB of text), so screens work from memory. */
    fun load(): ParsedExport {
        val msgs = HashMap<String, MutableList<Message>>()
        query("SELECT thread_id, sender, text, time_ms, date_text, media, links, preview_text, preview_url, reactions FROM messages ORDER BY thread_id, idx") { c ->
            val preview = if (c.isNull(7) && c.isNull(8)) null else LinkPreview(c.str(7), c.strOrNull(8))
            msgs.getOrPut(c.str(0)) { ArrayList() } += Message(
                c.str(1), c.str(2), c.longOrNull(3), c.str(4), decMedia(c.str(5)), lines(c.str(6)), preview, lines(c.str(9)),
            )
        }
        val threads = query("SELECT id, title, is_request FROM threads ORDER BY ord") { c ->
            ChatThread(c.str(0), c.str(1), c.getInt(2) == 1, msgs[c.str(0)].orEmpty())
        }
        val posts = HashMap<String, MutableList<PostRef>>()
        query("SELECT list, url, shortcode, kind, caption, owner_user, owner_name, hashtags, time_ms, date_text FROM posts ORDER BY list, idx") { c ->
            posts.getOrPut(c.str(0)) { ArrayList() } += PostRef(
                c.str(1), c.strOrNull(2), runCatching { PostKind.valueOf(c.str(3)) }.getOrDefault(PostKind.OTHER), c.str(4),
                c.strOrNull(5), c.strOrNull(6), c.str(7).split(' ').filter { it.isNotEmpty() }, c.longOrNull(8), c.str(9),
            )
        }
        val history = lines(meta("history_lists").orEmpty()).map { l ->
            val k = l.substringBefore('|')
            PostList(k, l.substringAfter('|'), posts["h:$k"].orEmpty())
        }
        val people = query("SELECT list_idx, list_title, list_file, username, name, url, time_ms FROM people ORDER BY list_idx, idx") { c ->
            Triple(c.getInt(0), c.str(1) to c.str(2), Person(c.str(3), c.strOrNull(4), c.strOrNull(5), c.longOrNull(6)))
        }.groupBy { it.first }.toSortedMap().values.map { rows ->
            PeopleList(rows[0].second.first, rows[0].second.second, rows.map { it.third })
        }
        fun mediaOf(kind: String?, path: String?) = if (path.isNullOrEmpty()) null
            else MediaRef(path, runCatching { MediaKind.valueOf(kind ?: "") }.getOrDefault(MediaKind.OTHER))
        return ParsedExport(
            exportOwner = meta("owner"),
            profile = Profile(meta("profile.username"), meta("profile.name"), meta("profile.bio"), decMedia(meta("profile.photo").orEmpty()).firstOrNull()),
            threads = threads,
            savedPosts = posts["saved"].orEmpty(),
            collections = query("SELECT name, time_ms, urls FROM collections ORDER BY idx") { SavedCollection(it.str(0), it.longOrNull(1), lines(it.str(2))) },
            music = query("SELECT title, artist, time_ms, date_text FROM music ORDER BY idx") { Track(it.str(0), it.str(1), it.longOrNull(2), it.str(3)) },
            likedPosts = posts["liked"].orEmpty(),
            stories = query("SELECT caption, media_kind, media_path, time_ms, date_text FROM stories ORDER BY idx") {
                Story(it.str(0), mediaOf(it.strOrNull(1), it.strOrNull(2)), it.longOrNull(3), it.str(4))
            },
            history = history,
            peopleLists = people,
            searches = query("SELECT term, time_ms FROM searches ORDER BY idx") { SearchItem(it.str(0), it.longOrNull(1)) },
            comments = query("SELECT text, owner, media_kind, media_path, time_ms, date_text FROM comments ORDER BY idx") {
                Comment(it.str(0), it.strOrNull(1), mediaOf(it.strOrNull(2), it.strOrNull(3)), it.longOrNull(4), it.str(5))
            },
            profilePhotos = decMedia(meta("profile_photos").orEmpty()),
            otherMedia = decMedia(meta("other_media").orEmpty()),
            warnings = lines(meta("warnings").orEmpty()),
        )
    }
}
