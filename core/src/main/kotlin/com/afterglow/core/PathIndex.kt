package com.afterglow.core

import java.net.URLDecoder

/**
 * The export's files, with any wrapper folder (e.g. "instagram-name-2024-12-01-abc/") removed, and a way to turn
 * an href found inside one HTML page into the path of a real file in the export.
 */
class PathIndex(rawPaths: Collection<String>) {
    /** The wrapper folder in front of the export's own folders, "" if none. */
    val rootPrefix: String = detectRoot(rawPaths)

    /** Normalized path -> raw zip entry name. */
    val entries: Map<String, String> = rawPaths
        .filter { !it.endsWith("/") }
        .associateBy { normalize(it.removePrefix(rootPrefix)) }

    val paths: Set<String> get() = entries.keys

    private val byName: Map<String, List<String>> = entries.keys.groupBy { it.substringAfterLast('/') }

    fun raw(path: String): String? = entries[path]

    fun exists(path: String) = path in entries

    /** Returns a normalized path inside the export, or null for web links and anything that doesn't exist. */
    fun resolve(fromFile: String, href: String?): String? {
        if (href.isNullOrBlank()) return null
        val h = href.trim()
        if (h.startsWith("http:", true) || h.startsWith("https:", true) || h.startsWith("data:", true) ||
            h.startsWith("mailto:", true) || h.startsWith("#") || h.startsWith("javascript:", true)
        ) return null
        val variants = linkedSetOf(h.substringBefore('#').substringBefore('?'))
        runCatching { variants += URLDecoder.decode(variants.first().replace("+", "%2B"), "UTF-8") }
        val dir = fromFile.substringBeforeLast('/', "")
        for (v in variants) {
            val rel = normalize(if (dir.isEmpty()) v else "$dir/$v")
            if (rel in entries) return rel
            val abs = normalize(v)
            if (abs in entries) return abs
            // "../../your_instagram_activity/x.jpg" or a link written relative to some other folder:
            // match on the longest tail that names exactly one file.
            val tail = v.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
            if (tail.isEmpty()) continue
            val sameName = byName[tail.last()] ?: continue
            for (n in tail.size downTo 1) {
                val suffix = tail.takeLast(n).joinToString("/")
                val hits = sameName.filter { it == suffix || it.endsWith("/$suffix") }
                if (hits.size == 1) return hits[0]
                if (hits.isEmpty()) continue
                if (n == tail.size) return hits.minByOrNull { it.length }
            }
        }
        return null
    }

    companion object {
        private val markers = listOf(
            "your_instagram_activity/", "connections/", "personal_information/", "logged_information/",
            "ads_information/", "security_and_login_information/", "preferences/", "start_here.html", "media/",
        )

        fun detectRoot(paths: Collection<String>): String {
            var best: String? = null
            for (p in paths) {
                val n = p.replace('\\', '/')
                for (m in markers) {
                    val i = if (n.startsWith(m)) 0 else n.indexOf("/$m").let { if (it >= 0) it + 1 else -1 }
                    if (i >= 0) {
                        val prefix = n.substring(0, i)
                        if (best == null || prefix.length < best.length) best = prefix
                        break
                    }
                }
            }
            return best ?: ""
        }

        fun normalize(p: String): String {
            val out = ArrayList<String>()
            for (seg in p.replace('\\', '/').split('/')) {
                when (seg) {
                    "", "." -> {}
                    ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1)
                    else -> out += seg
                }
            }
            return out.joinToString("/")
        }

        fun kindOf(path: String): MediaKind = when (path.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "avif" -> MediaKind.IMAGE
            "mp4", "mov", "webm", "3gp", "mkv" -> MediaKind.VIDEO
            "m4a", "aac", "mp3", "ogg", "opus", "wav", "amr" -> MediaKind.AUDIO
            else -> MediaKind.OTHER
        }
    }
}
