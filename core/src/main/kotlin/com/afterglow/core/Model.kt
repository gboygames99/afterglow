package com.afterglow.core

/** Everything below is plain data read from the export. Paths are relative to the export's root folder. */

enum class MediaKind { IMAGE, VIDEO, AUDIO, OTHER }

data class MediaRef(val path: String, val kind: MediaKind)

data class LinkPreview(val text: String, val url: String?)

data class Message(
    val sender: String,
    val text: String,
    val timeMs: Long?,
    val dateText: String,
    val media: List<MediaRef>,
    val links: List<String>,
    val preview: LinkPreview?,
    val reactions: List<String>,
) {
    /** The export keeps a row for shared posts/reels and some system events but no content for them. */
    val isEmpty: Boolean get() = text.isBlank() && media.isEmpty() && links.isEmpty() && preview == null
}

data class ChatThread(
    val id: String,
    val title: String,
    val isRequest: Boolean,
    /** Oldest first. */
    val messages: List<Message>,
) {
    val participants: List<String> get() = messages.map { it.sender }.filter { it.isNotBlank() }.distinct()
    val lastTimeMs: Long? get() = messages.lastOrNull { it.timeMs != null }?.timeMs
}

enum class PostKind { POST, REEL, OTHER }

data class PostRef(
    val url: String,
    val shortcode: String?,
    val kind: PostKind,
    val caption: String = "",
    val ownerUsername: String? = null,
    val ownerName: String? = null,
    val hashtags: List<String> = emptyList(),
    val timeMs: Long? = null,
    val dateText: String = "",
)

data class SavedCollection(val name: String, val timeMs: Long?, val itemUrls: List<String>)

data class Track(val title: String, val artist: String, val timeMs: Long?, val dateText: String)

data class Story(val caption: String, val media: MediaRef?, val timeMs: Long?, val dateText: String)

data class Person(val username: String, val name: String?, val url: String?, val timeMs: Long?)

data class PeopleList(val title: String, val file: String, val people: List<Person>)

data class Profile(val username: String?, val name: String?, val bio: String?, val photo: MediaRef?)

data class Comment(val text: String, val mediaOwner: String?, val media: MediaRef?, val timeMs: Long?, val dateText: String)

data class SearchItem(val term: String, val timeMs: Long?)

data class PostList(val key: String, val title: String, val posts: List<PostRef>)

data class ParsedExport(
    val exportOwner: String?,
    val profile: Profile,
    val threads: List<ChatThread>,
    val savedPosts: List<PostRef>,
    val collections: List<SavedCollection>,
    val music: List<Track>,
    val likedPosts: List<PostRef>,
    val stories: List<Story>,
    /** posts_viewed, videos_watched, stories_viewed, ads_viewed … in that order, when present. */
    val history: List<PostList>,
    val peopleLists: List<PeopleList>,
    val searches: List<SearchItem>,
    val comments: List<Comment>,
    val profilePhotos: List<MediaRef>,
    val otherMedia: List<MediaRef>,
    val warnings: List<String>,
) {
    /** Every media file a screen can show; the importer copies only these out of the zip. */
    fun allMedia(): Set<String> = buildSet {
        threads.forEach { t -> t.messages.forEach { m -> m.media.forEach { add(it.path) } } }
        stories.forEach { s -> s.media?.let { add(it.path) } }
        comments.forEach { c -> c.media?.let { add(it.path) } }
        profile.photo?.let { add(it.path) }
        profilePhotos.forEach { add(it.path) }
        otherMedia.forEach { add(it.path) }
    }
}
