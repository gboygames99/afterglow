package com.afterglow.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/**
 * Instagram's HTML export writes dates like "Dec 05, 2024 4:03 pm" (newer) or "Jan 30, 2019, 3:39 PM" (older).
 * We accept those and a few close variants. If a date can't be read we keep the text as written and return null,
 * so nothing is ever shown with a made-up time.
 */
object Dates {
    private fun f(p: String): DateTimeFormatter =
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p).toFormatter(Locale.ENGLISH)

    private val dateTimes = listOf(
        "MMM d yyyy h:mm a", "MMM d yyyy h:mm:ss a", "MMM d yyyy H:mm", "MMM d yyyy H:mm:ss",
        "MMMM d yyyy h:mm a", "MMMM d yyyy H:mm", "d MMM yyyy h:mm a", "d MMM yyyy H:mm",
        "yyyy-MM-dd H:mm:ss", "yyyy-MM-dd H:mm", "yyyy-MM-dd'T'H:mm:ss", "yyyy-MM-dd'T'H:mm",
    ).map(::f)
    private val datesOnly = listOf("MMM d yyyy", "MMMM d yyyy", "d MMM yyyy", "yyyy-MM-dd").map(::f)

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private const val NONE = Long.MIN_VALUE

    /**
     * Exports repeat the same few date shapes thousands of times, so: a hand-written fast path for
     * "Mon d, yyyy h:mm[:ss] am/pm" (no exceptions, no regex), a per-string cache, then the slow formatters.
     */
    fun parse(raw: String?, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (raw.isNullOrBlank()) return null
        val key = raw + "|" + zone.id
        cache[key]?.let { return if (it == NONE) null else it }
        val r = fast(raw, zone) ?: slow(raw, zone)
        if (cache.size < 200_000) cache[key] = r ?: NONE
        return r
    }

    private fun fast(raw: String, zone: ZoneId): Long? {
        val t = ArrayList<String>(6)
        val sb = StringBuilder()
        for (ch in raw) {
            if (ch == ' ' || ch == ',' || ch == '\u00A0' || ch == '\u202F' || ch == '\t') { if (sb.isNotEmpty()) { t += sb.toString(); sb.setLength(0) } }
            else sb.append(ch)
        }
        if (sb.isNotEmpty()) t += sb.toString()
        if (t.size < 3) return null
        val m = months.indexOf(t[0].take(3).lowercase()).takeIf { it >= 0 } ?: return null
        val day = t[1].toIntOrNull()?.takeIf { it in 1..31 } ?: return null
        val year = t[2].toIntOrNull()?.takeIf { it in 1970..2100 } ?: return null
        var hour = 0; var minute = 0; var second = 0
        if (t.size >= 4) {
            val hm = t[3].split(':')
            if (hm.size !in 2..3) return null
            hour = hm[0].toIntOrNull() ?: return null
            minute = hm[1].toIntOrNull() ?: return null
            second = if (hm.size == 3) hm[2].toIntOrNull() ?: return null else 0
            val ap = t.getOrNull(4)?.lowercase()?.replace(".", "")
            when (ap) {
                "am" -> { if (hour == 12) hour = 0 }
                "pm" -> { if (hour < 12) hour += 12 }
                null -> {}
                else -> return null
            }
            if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        }
        return runCatching { LocalDateTime.of(year, m + 1, day, hour, minute, second).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
    }

    private fun slow(raw: String, zone: ZoneId): Long? {
        val s = normalize(raw)
        if (s.isEmpty()) return null
        for (p in dateTimes) {
            runCatching { return LocalDateTime.parse(s, p).atZone(zone).toInstant().toEpochMilli() }
        }
        for (p in datesOnly) {
            runCatching { return LocalDate.parse(s, p).atStartOfDay(zone).toInstant().toEpochMilli() }
        }
        if (raw.contains('T')) runCatching { return OffsetDateTime.parse(raw.trim()).toInstant().toEpochMilli() }
        return null
    }

    fun looksLikeDate(raw: String?): Boolean = parse(raw) != null

    private val ampm = Regex("(?i)\\b([ap])\\.?m\\.?(?=\\s|$)")
    private val spaces = Regex("\\s+")

    internal fun normalize(raw: String): String = raw
        .replace('\u202F', ' ').replace('\u00A0', ' ')
        .replace(",", " ")
        .replace(ampm, "$1M")
        .replace(spaces, " ")
        .trim()
}
