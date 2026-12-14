package com.afterglow.app.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Fmt {
    private val zone get() = ZoneId.systemDefault()
    private val full = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.getDefault())
    private val day = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
    private val time = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val weekday = DateTimeFormatter.ofPattern("EEE h:mm a", Locale.getDefault())

    fun full(ms: Long?, fallback: String = ""): String = ms?.let { full.format(Instant.ofEpochMilli(it).atZone(zone)) } ?: fallback
    fun day(ms: Long?, fallback: String = ""): String = ms?.let { day.format(Instant.ofEpochMilli(it).atZone(zone)) } ?: fallback

    /** Chat separator: "9:14 PM" today, "Mon 9:14 PM" this week, else the full date. */
    fun separator(ms: Long?, fallback: String): String {
        if (ms == null) return fallback
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        val today = LocalDate.now(zone)
        return when {
            t.toLocalDate() == today -> time.format(t)
            t.toLocalDate().isAfter(today.minusDays(7)) -> weekday.format(t)
            else -> full.format(t)
        }
    }

    /** Inbox style: "now", "5m", "3h", "2d", "4w", "2y". */
    fun ago(ms: Long?): String {
        if (ms == null) return ""
        val s = (System.currentTimeMillis() - ms) / 1000
        return when {
            s < 60 -> "now"
            s < 3600 -> "${s / 60}m"
            s < 86400 -> "${s / 3600}h"
            s < 7 * 86400 -> "${s / 86400}d"
            s < 365 * 86400 -> "${s / (7 * 86400)}w"
            else -> "${s / (365 * 86400)}y"
        }
    }

    fun count(n: Int): String = when {
        n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0).replace(".0M", "M")
        n >= 10_000 -> "${n / 1000}K"
        n >= 1000 -> "%.1fK".format(n / 1000.0).replace(".0K", "K")
        else -> n.toString()
    }
}
