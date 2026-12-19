package com.afterglow.core

/**
 * The plan for re-saving everything on a new account, by hand, one item at a time.
 * Pure logic (no Android), so ordering and "what's next" are unit-tested.
 */
object Transfer {
    enum class State { DONE, SKIPPED }

    sealed interface Scope {
        data object AllSaved : Scope
        data class Collection(val name: String) : Scope
        /** Saved posts that aren't in any collection. */
        data object Unsorted : Scope
        data object Music : Scope
        data object Skipped : Scope
    }

    data class Item(
        val key: String,
        val post: PostRef? = null,
        val track: Track? = null,
        /** Collections the post was in on the old account, so you can save it into the same ones. */
        val collections: List<String> = emptyList(),
    ) {
        val title: String get() = post?.let { it.ownerUsername?.let { u -> "@$u" } ?: "Post" } ?: track?.title.orEmpty()
    }

    fun musicKey(t: Track) = "music:${t.title}|${t.artist}"

    /**
     * Items in the order to save them. Oldest first by default: Instagram lists saves newest-first, so
     * re-saving oldest-first rebuilds the same order on the new account.
     */
    fun items(p: ParsedExport, scope: Scope, oldestFirst: Boolean = true, states: Map<String, State> = emptyMap()): List<Item> {
        val inCollections = HashMap<String, MutableList<String>>()
        p.collections.forEach { c -> c.itemUrls.forEach { inCollections.getOrPut(it) { ArrayList() } += c.name } }
        val saved = p.savedPosts.filter { it.shortcode != null }.distinctBy { it.url }
        val byUrl = saved.associateBy { it.url }

        fun postItem(post: PostRef) = Item(post.url, post = post, collections = inCollections[post.url].orEmpty())
        fun ordered(list: List<PostRef>): List<PostRef> {
            // Stable: undated posts keep file order (the export lists newest first).
            val asc = list.withIndex().sortedWith(compareBy<IndexedValue<PostRef>>({ it.value.timeMs ?: Long.MIN_VALUE }, { -it.index })).map { it.value }
            return if (oldestFirst) asc else asc.asReversed()
        }
        val tracks = (if (oldestFirst) p.music.asReversed() else p.music).distinctBy(::musicKey).map { Item(musicKey(it), track = it) }

        return when (scope) {
            Scope.AllSaved -> ordered(saved).map(::postItem)
            is Scope.Collection -> {
                val c = p.collections.firstOrNull { it.name == scope.name } ?: return emptyList()
                // Collection items may be missing from saved_posts; build them from the link.
                val posts = c.itemUrls.distinct().mapNotNull { u -> byUrl[u] ?: Links.shortcode(u)?.let { PostRef(u, it, Links.kind(u)) } }
                ordered(posts).map(::postItem)
            }
            Scope.Unsorted -> ordered(saved.filter { it.url !in inCollections }).map(::postItem)
            Scope.Music -> tracks
            Scope.Skipped -> (ordered(saved).map(::postItem) + tracks).filter { states[it.key] == State.SKIPPED }
        }
    }

    /** The first item not yet done (skipped items count as handled, except in the Skipped scope). */
    fun next(items: List<Item>, states: Map<String, State>, scope: Scope): Item? =
        items.firstOrNull { val s = states[it.key]; if (scope == Scope.Skipped) s == State.SKIPPED else s == null }

    data class Progress(val done: Int, val skipped: Int, val total: Int) {
        val remaining get() = (total - done - skipped).coerceAtLeast(0)
        val fraction get() = if (total == 0) 0f else (done + skipped).toFloat() / total
    }

    fun progress(items: List<Item>, states: Map<String, State>): Progress =
        Progress(items.count { states[it.key] == State.DONE }, items.count { states[it.key] == State.SKIPPED }, items.size)
}
