package com.afterglow.core

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** Read access to the export (a zip on the phone, a map in tests). Paths are the raw entry names. */
interface ExportSource {
    val rawPaths: List<String>
    fun read(rawPath: String): ByteArray?
}

class MapSource(private val files: Map<String, ByteArray>) : ExportSource {
    override val rawPaths: List<String> = files.keys.toList()
    override fun read(rawPath: String) = files[rawPath]
    companion object {
        fun ofText(files: Map<String, String>) = MapSource(files.mapValues { it.value.toByteArray() })
    }
}

/**
 * Parses an Instagram "Download your information" export in HTML format.
 * Each section is parsed on its own; a page that fails adds a warning and the rest still loads.
 */
class ExportParser(private val src: ExportSource, private val progress: (String) -> Unit = {}) {

    val index = PathIndex(src.rawPaths)
    private val warnings = ArrayList<String>()

    private fun doc(path: String): Document? {
        val raw = index.raw(path) ?: return null
        val bytes = src.read(raw) ?: return null
        return Jsoup.parse(String(bytes, Charsets.UTF_8), "")
    }

    private fun find(vararg candidates: String): String? = candidates.firstOrNull { index.exists(it) }
        ?: candidates.firstNotNullOfOrNull { c -> index.paths.firstOrNull { it.endsWith("/$c") } }

    private fun findAll(regex: Regex): List<String> = index.paths.filter { regex.containsMatchIn(it) }.sorted()

    private inline fun <T> section(name: String, fallback: T, block: () -> T): T {
        progress(name)
        return try { block() } catch (t: Throwable) {
            warnings += "$name: ${t.javaClass.simpleName}: ${t.message ?: ""}".take(200)
            fallback
        }
    }

    fun parse(): ParsedExport {
        val htmlCount = index.paths.count { it.endsWith(".html", true) }
        val jsonCount = index.paths.count { it.endsWith(".json", true) }
        if (htmlCount == 0 && jsonCount > 0) {
            warnings += "This export is in JSON format. Request a new export and choose the HTML format."
        }
        val owner = section("Header", null) {
            index.paths.firstOrNull { it.endsWith(".html") }?.let { doc(it) }?.let(Html::generatedBy)
        }
        val profile = section("Profile", Profile(owner, null, null, null)) { parseProfile(owner) }
        val threads = section("Messages", emptyList()) { parseThreads() }
        val saved = section("Saved posts", emptyList()) {
            find("your_instagram_activity/saved/saved_posts.html", "saved/saved_posts.html")?.let { parsePostList(it) }.orEmpty()
        }
        val collections = section("Collections", emptyList()) {
            find("your_instagram_activity/saved/saved_collections.html", "saved/saved_collections.html")?.let(::parseCollections).orEmpty()
        }
        val music = section("Saved music", emptyList()) {
            find("your_instagram_activity/saved/saved_music.html", "saved/saved_music.html")?.let(::parseMusic).orEmpty()
        }
        val liked = section("Liked posts", emptyList()) {
            findAll(Regex("(^|/)likes/liked_posts(_\\d+)?\\.html$")).flatMap { parsePostList(it) }
        }
        val stories = section("Stories", emptyList()) {
            find("your_instagram_activity/media/stories.html", "content/stories.html")?.let(::parseStories).orEmpty()
        }
        val history = section("History", emptyList()) {
            listOf(
                "posts_viewed" to "Posts you viewed",
                "videos_watched" to "Videos you watched",
                "stories_viewed" to "Stories you viewed",
                "suggested_profiles_viewed" to "Suggested profiles",
                "ads_viewed" to "Ads you saw",
            ).mapNotNull { (key, title) ->
                val path = findAll(Regex("(^|/)$key\\.html$")).firstOrNull() ?: return@mapNotNull null
                val posts = runCatching { parsePostList(path) }.getOrElse { warnings += "$key: ${it.message}"; emptyList() }
                if (posts.isEmpty()) null else PostList(key, title, posts)
            }
        }
        val people = section("Connections", emptyList()) { parsePeopleLists() }
        val searches = section("Searches", emptyList()) {
            findAll(Regex("(^|/)recent_searches/[^/]+\\.html$")).flatMap(::parseSearches)
        }
        val comments = section("Comments", emptyList()) {
            findAll(Regex("(^|/)comments/post_comments(_\\d+)?\\.html$")).flatMap(::parseComments)
        }
        val profilePhotos = section("Profile photos", emptyList()) {
            find("your_instagram_activity/media/profile_photos.html")?.let(::mediaIn).orEmpty()
        }
        val other = section("Other media", emptyList()) {
            listOfNotNull(
                find("your_instagram_activity/media/other_content.html"),
                find("your_instagram_activity/media/posts_1.html"),
                find("your_instagram_activity/media/reels.html"),
            ).flatMap(::mediaIn).distinct()
        }
        return ParsedExport(
            exportOwner = owner,
            profile = profile.copy(photo = profile.photo ?: profilePhotos.lastOrNull()),
            threads = threads, savedPosts = saved, collections = collections, music = music, likedPosts = liked,
            stories = stories, history = history, peopleLists = people, searches = searches, comments = comments,
            profilePhotos = profilePhotos, otherMedia = other, warnings = warnings.toList(),
        )
    }

    // ---------------------------------------------------------------- messages

    private val messageFile = Regex("(^|/)messages/(inbox|message_requests)/([^/]+)/message_(\\d+)\\.html$")

    fun parseThreads(): List<ChatThread> {
        val byThread = findAll(messageFile).groupBy { messageFile.find(it)!!.groupValues.let { g -> g[2] + "/" + g[3] } }
        return byThread.mapNotNull { (key, files) ->
            runCatching { parseThread(key, files) }.getOrElse {
                warnings += "Chat ${key.substringAfter('/')}: ${it.message}"; null
            }
        }.sortedByDescending { it.lastTimeMs ?: Long.MIN_VALUE }
    }

    private fun parseThread(key: String, files: List<String>): ChatThread {
        val ordered = files.sortedBy { messageFile.find(it)!!.groupValues[4].toInt() } // message_1 = newest
        var title = ""
        val newestFirst = ArrayList<Message>()
        for (f in ordered) {
            val d = doc(f) ?: continue
            if (title.isEmpty()) title = Html.title(d)
            for (e in Html.entries(d)) parseMessage(e, f)?.let { newestFirst += it }
        }
        val chrono = newestFirst.asReversed().toList()
        // Keep file order when times are missing; otherwise sort by time (stable, so equal minutes keep file order).
        val msgs = if (chrono.all { it.timeMs != null }) chrono.sortedBy { it.timeMs } else chrono
        val folder = key.substringAfter('/')
        return ChatThread(
            id = key,
            title = title.ifBlank { folder.substringBeforeLast('_').replace('_', ' ') },
            isRequest = key.startsWith("message_requests"),
            messages = msgs,
        )
    }

    internal fun parseMessage(entry: Element, file: String): Message? {
        val h2 = entry.children().firstOrNull { it.tagName() == "h2" } ?: return null
        val content = entry.children().firstOrNull { it.tagName() == "div" && it.hasClass("_a6-p") }
        val dateText = Html.entryDate(entry)
        if (content == null && dateText == null) return null // the "message request" banner row
        val media = content?.let { mediaIn(it, file) }.orEmpty()
        val links = content?.select("a[href]")?.map { it.attr("href").trim() }
            ?.filter { it.startsWith("http", true) }?.distinct().orEmpty()
        val texts = ArrayList<String>()
        var preview: LinkPreview? = null
        val reactions = ArrayList<String>()
        val blocks = content?.children()?.singleOrNull()?.takeIf { it.tagName() == "div" }?.children() ?: content?.children()
        for (b in blocks.orEmpty()) {
            if (b.select("img, video, audio, source").isNotEmpty()) continue
            if (b.select("ul, li").isNotEmpty()) {
                b.select("li").map { it.text().trim() }.filter { it.isNotEmpty() }.forEach { reactions += it }
                continue
            }
            if (b.children().any { it.tagName() == "div" }) {
                val parts = b.select("div").filter { it.ownText().isNotBlank() }.map { it.ownText().trim() }
                val url = b.selectFirst("a[href]")?.attr("href")
                val t = parts.firstOrNull { it != url }.orEmpty()
                if (t.isNotEmpty() || url != null) preview = LinkPreview(t, url)
                continue
            }
            val t = Html.text(b)
            if (t.isNotBlank()) texts += t
        }
        if (blocks.isNullOrEmpty() && content != null) Html.text(content).takeIf { it.isNotBlank() }?.let { texts += it }
        return Message(
            sender = h2.text().trim(),
            text = texts.joinToString("\n"),
            timeMs = Dates.parse(dateText),
            dateText = dateText.orEmpty(),
            media = media,
            links = links,
            preview = preview,
            reactions = reactions,
        )
    }

    // ---------------------------------------------------------------- media

    private fun mediaIn(path: String): List<MediaRef> = doc(path)?.let { mediaIn(it, path) }.orEmpty()

    internal fun mediaIn(el: Element, file: String): List<MediaRef> {
        val out = LinkedHashMap<String, MediaRef>()
        for (m in el.select("img[src], video[src], audio[src], source[src], a[href]")) {
            val href = if (m.tagName() == "a") m.attr("href") else m.attr("src")
            val p = index.resolve(file, href) ?: continue
            if (p.endsWith(".html", true)) continue
            var kind = PathIndex.kindOf(p)
            if (m.tagName() == "audio") kind = MediaKind.AUDIO
            if (kind == MediaKind.OTHER) continue
            // Voice notes are .mp4 files in an "audio" folder.
            if (kind == MediaKind.VIDEO && p.contains("/audio/")) kind = MediaKind.AUDIO
            out.putIfAbsent(p, MediaRef(p, kind))
        }
        return out.values.toList()
    }

    // ---------------------------------------------------------------- posts

    fun parsePostList(path: String): List<PostRef> {
        val d = doc(path) ?: return emptyList()
        return Html.entries(d).mapNotNull(::parsePostEntry)
    }

    internal fun parsePostEntry(entry: Element): PostRef? {
        val anchors = entry.select("a[href]").map { it.attr("href").trim() }
        val href = anchors.firstOrNull { Links.shortcode(it) != null }
            ?: anchors.firstOrNull { it.contains("instagram.com", true) } ?: return null
        val kvs = Html.kv(entry)
        val ownerBlock = Html.section(entry, "Owner")
        val ownerKv = ownerBlock?.let(Html::kv).orEmpty()
        val ownerHref = ownerBlock?.select("a[href]")?.map { it.attr("href") }?.firstNotNullOfOrNull(Links::profileUsername)
        val ownerUsername = Html.firstValue(ownerKv, "Username", "User name")?.removePrefix("@")?.trim()
            ?: ownerHref
        val ownerName = Html.firstValue(ownerKv, "Name", "Full name")?.trim()
        val caption = Html.firstValue(kvs, "Caption", "Title").orEmpty()
        val tags = LinkedHashSet<String>()
        Html.section(entry, "Hashtags")?.let { sec ->
            sec.select("div._a6-p").filter { it.children().isEmpty() }.map { it.text().trim() }
                .filter { it.isNotEmpty() && !it.equals("Name", true) }
                .forEach { tags += "#" + it.removePrefix("#") }
        }
        Regex("#[\\p{L}\\p{N}_]+").findAll(caption).forEach { tags += it.value }
        val dateText = Html.entryDate(entry)
            ?: kvs.firstOrNull { it.key.contains("time", true) || it.key.contains("date", true) }?.value
        val url = Links.canonical(href)
        return PostRef(
            url = url,
            shortcode = Links.shortcode(url),
            kind = Links.kind(url),
            caption = caption,
            ownerUsername = ownerUsername?.takeIf { it.isNotBlank() },
            ownerName = ownerName?.takeIf { it.isNotBlank() && it != ownerUsername },
            hashtags = tags.toList(),
            timeMs = Dates.parse(dateText),
            dateText = dateText.orEmpty(),
        )
    }

    fun parseCollections(path: String): List<SavedCollection> {
        val d = doc(path) ?: return emptyList()
        return Html.entries(d).mapNotNull { e ->
            val kvs = Html.kv(e)
            val name = Html.firstValue(kvs, "Name") ?: return@mapNotNull null
            val urls = e.select("a[href]").map { it.attr("href") }.filter { Links.shortcode(it) != null }
                .map(Links::canonical).distinct()
            val dateText = kvs.firstOrNull { Dates.looksLikeDate(it.value) }?.value ?: Html.entryDate(e)
            SavedCollection(name, Dates.parse(dateText), urls)
        }
    }

    // ---------------------------------------------------------------- music

    fun parseMusic(path: String): List<Track> {
        val d = doc(path) ?: return emptyList()
        val out = ArrayList<Track>()
        for (e in Html.entries(d)) {
            val kvs = Html.kv(e).filter { it.value.isNotBlank() }
            val dateKv = kvs.lastOrNull { Dates.looksLikeDate(it.value) }
            val dateText = dateKv?.value ?: Html.entryDate(e).orEmpty()
            val rest = kvs.filter { it !== dateKv }
            // Rows come as (title-ish, artist-ish) pairs; the same pair is sometimes written twice.
            val titleKey = rest.firstOrNull()?.key ?: continue
            val pairs = LinkedHashSet<Pair<String, String>>()
            var i = 0
            while (i < rest.size) {
                if (rest[i].key == titleKey) {
                    val artist = rest.getOrNull(i + 1)?.takeIf { it.key != titleKey }?.value.orEmpty()
                    pairs += rest[i].value to artist
                    i += if (artist.isEmpty()) 1 else 2
                } else i++
            }
            pairs.forEach { (t, a) -> out += Track(t, a, Dates.parse(dateText), dateText) }
        }
        return out
    }

    // ---------------------------------------------------------------- stories

    fun parseStories(path: String): List<Story> {
        val d = doc(path) ?: return emptyList()
        return Html.entries(d).mapNotNull { e ->
            val media = mediaIn(e, path).firstOrNull()
            val caption = e.children().firstOrNull { it.tagName() == "h2" }?.text()?.trim().orEmpty()
            val dateText = Html.entryDate(e)
            if (media == null && caption.isEmpty()) null
            else Story(caption, media, Dates.parse(dateText), dateText.orEmpty())
        }.sortedBy { it.timeMs ?: Long.MAX_VALUE }
    }

    // ---------------------------------------------------------------- people

    private val peopleDir = Regex("(^|/)connections/followers_and_following/([^/]+)\\.html$")

    fun parsePeopleLists(): List<PeopleList> {
        val order = listOf("following", "followers", "close_friends", "recently_unfollowed", "pending", "removed_suggestions", "blocked", "restricted")
        return findAll(peopleDir).mapNotNull { p ->
            val d = doc(p) ?: return@mapNotNull null
            val people = Html.entries(d).mapNotNull(::parsePerson)
            if (people.isEmpty()) null else PeopleList(Html.title(d).ifBlank { p.substringAfterLast('/').removeSuffix(".html") }, p, people)
        }.sortedBy { l ->
            val n = l.file.substringAfterLast('/')
            order.indexOfFirst { n.startsWith(it) }.let { if (it < 0) order.size else it }
        }
    }

    internal fun parsePerson(e: Element): Person? {
        val kvs = Html.kv(e)
        val href = e.select("a[href]").map { it.attr("href") }.firstOrNull { it.contains("instagram.com", true) }
        val username = Html.firstValue(kvs, "Username")
            ?: e.children().firstOrNull { it.tagName() == "h2" }?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: href?.let(Links::profileUsername)
            ?: return null
        val dateText = Html.entryDate(e)
            ?: e.select("div").lastOrNull { it.children().isEmpty() && Dates.looksLikeDate(it.text()) }?.text()
        return Person(username.removePrefix("@"), Html.firstValue(kvs, "Name"), href, Dates.parse(dateText))
    }

    private fun parseSearches(path: String): List<SearchItem> {
        val d = doc(path) ?: return emptyList()
        return Html.entries(d).mapNotNull { e ->
            val p = parsePerson(e) ?: return@mapNotNull null
            val kvs = Html.kv(e)
            val term = Html.firstValue(kvs, "Search", "Value") ?: p.username
            SearchItem(term, p.timeMs)
        }
    }

    // ---------------------------------------------------------------- comments, profile

    private fun parseComments(path: String): List<Comment> {
        val d = doc(path) ?: return emptyList()
        return Html.entries(d).mapNotNull { e ->
            val kvs = Html.kv(e).filter { it.value.isNotBlank() }
            val timeKv = kvs.firstOrNull { it.key.equals("Time", true) } ?: kvs.lastOrNull { Dates.looksLikeDate(it.value) }
            val others = kvs.filter { it !== timeKv }
            val text = Html.firstValue(others, "Comment") ?: others.getOrNull(0)?.value ?: return@mapNotNull null
            val owner = Html.firstValue(others, "Media Owner", "Owner") ?: others.getOrNull(1)?.value
            Comment(text, owner, mediaIn(e, path).firstOrNull(), Dates.parse(timeKv?.value), timeKv?.value.orEmpty())
        }
    }

    private fun parseProfile(owner: String?): Profile {
        val p = find("personal_information/personal_information/personal_information.html")
            ?: return Profile(owner, null, null, null)
        val d = doc(p) ?: return Profile(owner, null, null, null)
        val kvs = Html.kv(d)
        val photo = mediaIn(d, p).firstOrNull { it.kind == MediaKind.IMAGE }
        return Profile(
            username = Html.firstValue(kvs, "Username") ?: owner,
            name = Html.firstValue(kvs, "Name", "Full name"),
            bio = Html.firstValue(kvs, "Bio"),
            photo = photo,
        )
    }
}

object Links {
    private val post = Regex("instagram\\.com/(?:[A-Za-z0-9_.]+/)?(p|reel|reels|tv)/([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
    private val profile = Regex("instagram\\.com/(?:_u/)?([A-Za-z0-9_.]{1,30})/?(?:[?#].*)?$", RegexOption.IGNORE_CASE)
    private val reserved = setOf("p", "reel", "reels", "tv", "explore", "stories", "accounts", "direct", "_u")

    fun shortcode(url: String): String? = post.find(url)?.groupValues?.get(2)

    fun kind(url: String): PostKind = when (post.find(url)?.groupValues?.get(1)?.lowercase()) {
        "p" -> PostKind.POST
        "reel", "reels", "tv" -> PostKind.REEL
        else -> PostKind.OTHER
    }

    /** https://www.instagram.com/p/CODE/ – one spelling per post, so the same post saved twice matches. */
    fun canonical(url: String): String {
        val m = post.find(url) ?: return url.trim()
        val type = if (m.groupValues[1].equals("p", true)) "p" else "reel"
        return "https://www.instagram.com/$type/${m.groupValues[2]}/"
    }

    fun embedUrl(shortcode: String, kind: PostKind): String =
        "https://www.instagram.com/${if (kind == PostKind.REEL) "reel" else "p"}/$shortcode/embed/captioned/"

    fun profileUsername(url: String): String? {
        val m = profile.find(url.trim()) ?: return null
        val u = m.groupValues[1]
        return if (u.lowercase() in reserved) null else u
    }
}
