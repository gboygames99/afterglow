package com.afterglow.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Statistics computed from the export on the device. Nothing here touches the network.
 * "Me" is the display name the user picked as theirs in chats; without it, sent/received can't be split.
 */
object Rewind {

    data class Person(val name: String, val threadId: String, val messages: Int, val fromMe: Int)

    data class Summary(
        /** Null = all time. */
        val year: Int?,
        val years: List<Int>,
        val firstActivity: LocalDate?,
        val messagesSent: Int,
        val messagesReceived: Int,
        val activeChats: Int,
        val topPeople: List<Person>,
        /** Index 0..23, messages you sent by hour of day (or all messages when "me" is unknown). */
        val hours: IntArray,
        val busiestHour: Int?,
        val busiestWeekday: DayOfWeek?,
        val busiestDay: Pair<LocalDate, Int>?,
        val topWords: List<Pair<String, Int>>,
        val topEmojis: List<Pair<String, Int>>,
        val photosShared: Int,
        val voiceNotes: Int,
        val saved: Int,
        val savedReels: Int,
        val topCreators: List<Pair<String, Int>>,
        val topHashtags: List<Pair<String, Int>>,
        val liked: Int,
        val stories: Int,
        val topArtists: List<Pair<String, Int>>,
        val searches: Int,
        val comments: Int,
    ) {
        val totalMessages get() = messagesSent + messagesReceived
        val isEmpty get() = totalMessages == 0 && saved == 0 && liked == 0 && stories == 0
    }

    private fun dayOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun years(e: ParsedExport, zone: ZoneId = ZoneId.systemDefault()): List<Int> {
        val all = HashSet<Int>()
        e.threads.forEach { t -> t.messages.forEach { m -> m.timeMs?.let { all += dayOf(it, zone).year } } }
        e.savedPosts.forEach { p -> p.timeMs?.let { all += dayOf(it, zone).year } }
        e.stories.forEach { s -> s.timeMs?.let { all += dayOf(it, zone).year } }
        return all.sortedDescending()
    }

    fun summary(e: ParsedExport, me: String?, year: Int? = null, zone: ZoneId = ZoneId.systemDefault()): Summary {
        fun inYear(ms: Long?) = year == null || (ms != null && dayOf(ms, zone).year == year)
        var sent = 0; var received = 0; var photos = 0; var voice = 0
        val hours = IntArray(24)
        val weekdays = IntArray(7)
        val perDay = HashMap<LocalDate, Int>()
        val words = HashMap<String, Int>()
        val emojis = HashMap<String, Int>()
        val people = ArrayList<Person>()
        var first: Long? = null
        var active = 0
        for (t in e.threads) {
            if (t.isRequest) continue
            var n = 0; var mine = 0
            for (m in t.messages) {
                if (m.isEmpty || !inYear(m.timeMs)) continue
                n++
                val isMine = me != null && m.sender == me
                if (isMine) { mine++; sent++ } else received++
                m.timeMs?.let { ms ->
                    if (first == null || ms < first!!) first = ms
                    val z = Instant.ofEpochMilli(ms).atZone(zone)
                    if (isMine || me == null) { hours[z.hour]++; weekdays[z.dayOfWeek.value - 1]++ }
                    perDay.merge(z.toLocalDate(), 1, Int::plus)
                }
                if (isMine || me == null) {
                    Text.words(m.text).forEach { words.merge(it, 1, Int::plus) }
                    Text.emojis(m.text).forEach { emojis.merge(it, 1, Int::plus) }
                    photos += m.media.count { it.kind == MediaKind.IMAGE }
                    voice += m.media.count { it.kind == MediaKind.AUDIO }
                }
            }
            if (n > 0) {
                active++
                val name = if (t.participants.size <= 2) t.participants.firstOrNull { it != me } ?: t.title else t.title
                people += Person(name, t.id, n, mine)
            }
        }
        val savedIn = e.savedPosts.filter { inYear(it.timeMs) }
        fun top(m: Map<String, Int>, n: Int) = m.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(n).map { it.key to it.value }
        val creators = savedIn.mapNotNull { it.ownerUsername?.takeIf(String::isNotBlank) }.groupingBy { it }.eachCount()
        val tags = savedIn.flatMap { it.hashtags }.map { it.removePrefix("#").lowercase() }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
        val artists = e.music.filter { inYear(it.timeMs) }.mapNotNull { it.artist.takeIf(String::isNotBlank) }.groupingBy { it }.eachCount()
        val activity = listOfNotNull(first, e.savedPosts.mapNotNull { it.timeMs }.minOrNull(), e.stories.mapNotNull { it.timeMs }.minOrNull()).minOrNull()
        return Summary(
            year = year,
            years = years(e, zone),
            firstActivity = activity?.let { dayOf(it, zone) },
            messagesSent = sent,
            messagesReceived = received,
            activeChats = active,
            topPeople = people.sortedByDescending { it.messages }.take(5),
            hours = hours,
            busiestHour = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 },
            busiestWeekday = weekdays.indices.maxByOrNull { weekdays[it] }?.takeIf { weekdays[it] > 0 }?.let { DayOfWeek.of(it + 1) },
            busiestDay = perDay.maxByOrNull { it.value }?.let { it.key to it.value },
            topWords = top(words, 8),
            topEmojis = top(emojis, 6),
            photosShared = photos,
            voiceNotes = voice,
            saved = savedIn.size,
            savedReels = savedIn.count { it.kind == PostKind.REEL },
            topCreators = top(creators, 5),
            topHashtags = top(tags, 6),
            liked = e.likedPosts.count { inYear(it.timeMs) },
            stories = e.stories.count { inYear(it.timeMs) },
            topArtists = top(artists, 3),
            searches = e.searches.count { inYear(it.timeMs) },
            comments = e.comments.count { inYear(it.timeMs) },
        )
    }

    // ---------------------------------------------------------------- one chat

    data class ChatStory(
        val first: LocalDate?,
        val last: LocalDate?,
        val total: Int,
        /** Messages per sender, most first. */
        val bySender: List<Pair<String, Int>>,
        val activeDays: Int,
        val longestStreak: Int,
        val longestStreakEnd: LocalDate?,
        val longestGapDays: Int,
        val longestGapEnd: LocalDate?,
        /** Messages per month from the first month to the last, for a small activity graph. */
        val months: List<Pair<LocalDate, Int>>,
        val busiestMonth: Pair<LocalDate, Int>?,
        val busiestHour: Int?,
        val topEmojis: List<Pair<String, Int>>,
        val photos: Int,
        val voiceNotes: Int,
        /** Median minutes before a reply, per person (only when someone else spoke last). */
        val replyMinutes: Map<String, Int>,
    )

    fun chat(t: ChatThread, zone: ZoneId = ZoneId.systemDefault()): ChatStory {
        val msgs = t.messages.filter { !it.isEmpty }
        val timed = msgs.filter { it.timeMs != null }
        val days = timed.map { dayOf(it.timeMs!!, zone) }.toSortedSet()
        var streak = 0; var best = 0; var bestEnd: LocalDate? = null; var prev: LocalDate? = null
        var gap = 0; var gapEnd: LocalDate? = null
        for (d in days) {
            if (prev != null && prev.plusDays(1) == d) streak++ else streak = 1
            if (streak > best) { best = streak; bestEnd = d }
            if (prev != null) {
                val g = (d.toEpochDay() - prev.toEpochDay() - 1).toInt()
                if (g > gap) { gap = g; gapEnd = d }
            }
            prev = d
        }
        val months = ArrayList<Pair<LocalDate, Int>>()
        if (days.isNotEmpty()) {
            val counts = timed.groupingBy { dayOf(it.timeMs!!, zone).withDayOfMonth(1) }.eachCount()
            var m = days.first().withDayOfMonth(1)
            val end = days.last().withDayOfMonth(1)
            while (!m.isAfter(end)) { months += m to (counts[m] ?: 0); m = m.plusMonths(1) }
        }
        val hours = IntArray(24)
        timed.forEach { hours[Instant.ofEpochMilli(it.timeMs!!).atZone(zone).hour]++ }
        val replies = HashMap<String, MutableList<Long>>()
        for (i in 1 until timed.size) {
            val a = timed[i - 1]; val b = timed[i]
            if (a.sender != b.sender && a.sender.isNotBlank() && b.sender.isNotBlank()) {
                val mins = (b.timeMs!! - a.timeMs!!) / 60_000
                if (mins in 0..(3 * 24 * 60)) replies.getOrPut(b.sender) { ArrayList() } += mins
            }
        }
        return ChatStory(
            first = days.firstOrNull(),
            last = days.lastOrNull(),
            total = msgs.size,
            bySender = msgs.filter { it.sender.isNotBlank() }.groupingBy { it.sender }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value },
            activeDays = days.size,
            longestStreak = best,
            longestStreakEnd = bestEnd,
            longestGapDays = gap,
            longestGapEnd = gapEnd,
            months = months,
            busiestMonth = months.maxByOrNull { it.second }?.takeIf { it.second > 0 },
            busiestHour = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 },
            topEmojis = msgs.flatMap { Text.emojis(it.text) + it.reactions.flatMap { r -> Text.emojis(r) } }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
            photos = msgs.sumOf { m -> m.media.count { it.kind == MediaKind.IMAGE } },
            voiceNotes = msgs.sumOf { m -> m.media.count { it.kind == MediaKind.AUDIO } },
            replyMinutes = replies.filterValues { it.size >= 3 }.mapValues { (_, v) -> v.sorted()[v.size / 2].toInt() },
        )
    }

    /** Index of the first message on or after [date], or the last message if none. */
    fun indexOnOrAfter(t: ChatThread, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Int {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val i = t.messages.indexOfFirst { (it.timeMs ?: Long.MIN_VALUE) >= start }
        return if (i >= 0) i else t.messages.lastIndex
    }

    // ---------------------------------------------------------------- text

    object Text {
        private val STOP = setOf(
            "the", "and", "you", "that", "this", "with", "have", "for", "are", "was", "but", "not", "what", "your", "just",
            "like", "they", "them", "then", "there", "their", "will", "would", "could", "should", "from", "about", "been",
            "were", "when", "where", "which", "who", "why", "how", "its", "it's", "i'm", "im", "dont", "don't", "can't",
            "cant", "yeah", "yes", "okay", "haha", "hahaha", "lol", "also", "too", "very", "really", "some", "much", "more",
            "into", "than", "only", "even", "know", "think", "going", "gonna", "want", "need", "here", "over", "make", "did",
            "does", "doing", "done", "him", "her", "his", "she", "he", "our", "out", "all", "any", "had", "has", "get", "got",
            "one", "two", "now", "well", "still", "back", "these", "those", "because", "being", "after", "before", "same",
            "sent", "attachment", "reacted", "message", "liked", "shared", "https", "http", "www", "com", "instagram",
        )
        private val WORD = Regex("""[\p{L}][\p{L}'’]{3,}""")

        fun words(s: String): List<String> =
            WORD.findAll(s).map { it.value.lowercase().replace('’', '\'').trim('\'') }.filter { it.length >= 4 && it !in STOP }.toList()

        /** Emoji clusters (single emoji incl. skin tones, flags and ZWJ sequences). */
        fun emojis(s: String): List<String> {
            val out = ArrayList<String>()
            var i = 0
            val cur = StringBuilder()
            fun flush() { if (cur.isNotEmpty()) { out += cur.toString(); cur.clear() } }
            while (i < s.length) {
                val cp = s.codePointAt(i)
                val n = Character.charCount(cp)
                val joins = cur.isNotEmpty() && (cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF || cur.endsWith("\u200D"))
                when {
                    isEmoji(cp) && joins -> cur.appendCodePoint(cp)
                    cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF -> if (cur.isNotEmpty()) cur.appendCodePoint(cp)
                    isRegional(cp) && cur.length == 2 && isRegional(cur.codePointAt(0)) -> { cur.appendCodePoint(cp); flush() }
                    isEmoji(cp) -> { flush(); cur.appendCodePoint(cp) }
                    else -> flush()
                }
                i += n
            }
            flush()
            return out
        }

        private fun isRegional(cp: Int) = cp in 0x1F1E6..0x1F1FF
        private fun isEmoji(cp: Int) = cp in 0x1F300..0x1FAFF || cp in 0x2600..0x27BF || isRegional(cp) || cp == 0x2764 || cp in 0x1F000..0x1F2FF
    }
}
