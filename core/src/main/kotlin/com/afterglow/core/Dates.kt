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

    fun parse(raw: String?, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (raw.isNullOrBlank()) return null
        val s = normalize(raw)
        if (s.isEmpty()) return null
        runCatching { return OffsetDateTime.parse(raw.trim()).toInstant().toEpochMilli() }
        for (p in dateTimes) {
            runCatching { return LocalDateTime.parse(s, p).atZone(zone).toInstant().toEpochMilli() }
        }
        for (p in datesOnly) {
            runCatching { return LocalDate.parse(s, p).atStartOfDay(zone).toInstant().toEpochMilli() }
        }
        return null
    }

    fun looksLikeDate(raw: String?): Boolean = parse(raw) != null

    internal fun normalize(raw: String): String = raw
        .replace(' ', ' ').replace(' ', ' ')
        .replace(",", " ")
        .replace(Regex("(?i)\\b([ap])\\.?m\\.?(?=\\s|$)"), "$1M")
        .replace(Regex("\\s+"), " ")
        .trim()
}
