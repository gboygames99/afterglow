package com.afterglow.app.ui

import com.afterglow.app.data.Library
import com.afterglow.core.ChatThread
import com.afterglow.core.Message
import com.afterglow.core.PostRef
import com.afterglow.core.Track
import java.text.Normalizer

/** Plain, accent- and case-insensitive search over everything in the export. Runs in memory. */
object Search {
    data class Hit(val thread: ChatThread, val index: Int, val message: Message)

    data class Results(
        val people: List<Pair<String, String>>,
        val threads: List<ChatThread>,
        val messages: List<Hit>,
        val posts: List<PostRef>,
        val music: List<Track>,
    ) {
        val isEmpty get() = people.isEmpty() && threads.isEmpty() && messages.isEmpty() && posts.isEmpty() && music.isEmpty()
    }

    fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase()

    fun run(lib: Library, query: String): Results {
        val q = fold(query.trim().removePrefix("@"))
        fun has(s: String?) = s != null && fold(s).contains(q)

        val people = LinkedHashMap<String, String>()
        lib.export.peopleLists.forEach { l -> l.people.forEach { p -> if (has(p.username) || has(p.name)) people.putIfAbsent(p.username, p.name ?: l.title) } }
        lib.allPosts.values.forEach { p -> p.ownerUsername?.let { u -> if (has(u) || has(p.ownerName)) people.putIfAbsent(u, p.ownerName ?: "Posted something you saved or viewed") } }

        val threads = lib.export.threads.filter { has(it.title) || it.participants.any(::has) }
        val messages = ArrayList<Hit>()
        for (t in lib.export.threads) {
            t.messages.forEachIndexed { i, m -> if (has(m.text) || has(m.preview?.text)) messages += Hit(t, i, m) }
        }
        messages.sortByDescending { it.message.timeMs ?: 0L }

        val posts = lib.allPosts.values.filter { p -> has(p.caption) || has(p.ownerUsername) || has(p.ownerName) || p.hashtags.any(::has) }
        val music = lib.export.music.filter { has(it.title) || has(it.artist) }
        return Results(people.map { it.key to it.value }, threads, messages, posts, music)
    }
}
