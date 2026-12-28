package com.afterglow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class RewindTest {
    private val z = ZoneOffset.UTC
    private fun at(d: String, h: Int = 12) = LocalDate.parse(d).atTime(h, 0).toInstant(z).toEpochMilli()
    private fun msg(who: String, text: String, d: String, h: Int = 12, media: List<MediaRef> = emptyList()) =
        Message(who, text, at(d, h), d, media, emptyList(), null, emptyList())

    private val chat = ChatThread(
        "t1", "Mira", false,
        listOf(
            msg("Mira", "morning! 😂😂", "2024-01-01", 9),
            msg("Me", "coffee later? ☕", "2024-01-01", 10),
            msg("Mira", "yes please", "2024-01-02", 10),
            msg("Me", "sunset photos", "2024-01-03", 22, listOf(MediaRef("a.jpg", MediaKind.IMAGE))),
            msg("Mira", "❤️", "2024-01-10", 22),
            msg("Me", "coffee coffee tomorrow", "2025-03-05", 22),
        ),
    )
    private val export = ParsedExport(
        "me", Profile(null, null, null, null), listOf(chat),
        listOf(PostRef("https://instagram.com/reel/x/", "x", PostKind.REEL, ownerUsername = "artist", hashtags = listOf("#Travel"), timeMs = at("2024-05-01"))),
        emptyList(), listOf(Track("Song", "Band", at("2024-02-02"), "")), emptyList(), emptyList(), emptyList(), emptyList(),
        emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
    )

    @Test fun summaryAllTime() {
        val s = Rewind.summary(export, "Me", null, z)
        assertEquals(3, s.messagesSent)
        assertEquals(3, s.messagesReceived)
        assertEquals("Mira", s.topPeople.first().name)
        assertEquals(22, s.busiestHour)
        assertEquals("coffee", s.topWords.first().first)
        assertEquals(3, s.topWords.first().second)
        assertEquals("☕", s.topEmojis.first().first)
        assertEquals(1, s.photosShared)
        assertEquals(1, s.savedReels)
        assertEquals("artist", s.topCreators.first().first)
        assertEquals("travel", s.topHashtags.first().first)
        assertEquals(listOf(2025, 2024), s.years)
        assertEquals(LocalDate.parse("2024-01-01"), s.firstActivity)
    }

    @Test fun summaryOneYear() {
        val s = Rewind.summary(export, "Me", 2025, z)
        assertEquals(1, s.messagesSent)
        assertEquals(0, s.messagesReceived)
        assertEquals(0, s.saved)
    }

    @Test fun chatStory() {
        val c = Rewind.chat(chat, z)
        assertEquals(6, c.total)
        assertEquals(3, c.longestStreak)
        assertEquals(LocalDate.parse("2024-01-03"), c.longestStreakEnd)
        assertEquals(LocalDate.parse("2025-03-05"), c.longestGapEnd)
        assertEquals(15, c.months.size)
        assertEquals(5, c.months.first().second)
        assertEquals("😂", c.topEmojis.first().first)
        assertTrue(c.replyMinutes.isEmpty() || c.replyMinutes.values.all { it >= 0 })
        assertEquals(3, Rewind.indexOnOrAfter(chat, LocalDate.parse("2024-01-03"), z))
        assertEquals(5, Rewind.indexOnOrAfter(chat, LocalDate.parse("2030-01-01"), z))
    }

    @Test fun emojiClusters() {
        assertEquals(listOf("👍🏽", "❤️", "🇮🇳", "👨‍👩‍👧"), Rewind.Text.emojis("ok 👍🏽 love ❤️ from 🇮🇳 and 👨‍👩‍👧!"))
    }
}
