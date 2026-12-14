package com.afterglow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class ExportParserTest {
    private val parsed by lazy { ExportParser(MapSource.ofText(Fixtures.files())).parse() }

    @Test fun rootWrapperIsStripped() {
        val idx = PathIndex(Fixtures.files().keys)
        assertEquals(Fixtures.ROOT, idx.rootPrefix)
        assertTrue(idx.exists("media/stories/202406/s1.heic"))
    }

    @Test fun threadsParsedOldestFirstAcrossFiles() {
        val t = parsed.threads.first { !it.isRequest }
        assertEquals("Mira Kale", t.title)
        assertEquals(6, t.messages.size)
        assertEquals("first ever message", t.messages.first().text)
        assertTrue(t.messages.zipWithNext().all { (a, b) -> a.timeMs!! <= b.timeMs!! })
        assertEquals(setOf("Mira Kale", "Test User"), t.participants.toSet())
    }

    @Test fun messageTextKeepsLineBreaksAndEntities() {
        val t = parsed.threads.first { !it.isRequest }
        assertEquals("hey & hello 👋", t.messages[1].text)
        assertEquals(listOf("❤️Mira Kale"), t.messages[1].reactions)
        val link = t.messages.first { it.links.isNotEmpty() }
        assertEquals("look at this\nhttps://example.com/a\nso good", link.text)
        assertEquals("Example page title and description", link.preview?.text)
        assertEquals("https://example.com/a", link.preview?.url)
    }

    @Test fun photoAndVoiceResolved() {
        val t = parsed.threads.first { !it.isRequest }
        val photo = t.messages.flatMap { it.media }.first { it.kind == MediaKind.IMAGE }
        assertEquals("your_instagram_activity/messages/inbox/mirakale_123/photos/111.jpg", photo.path)
        val voice = t.messages.flatMap { it.media }.first { it.path.endsWith("222.mp4") }
        assertEquals(MediaKind.AUDIO, voice.kind)
    }

    @Test fun emptySharedMessageKept() {
        val t = parsed.threads.first { !it.isRequest }
        assertTrue(t.messages.last().isEmpty)
    }

    @Test fun requestBannerSkipped() {
        val r = parsed.threads.first { it.isRequest }
        assertEquals(1, r.messages.size)
        assertEquals("hi there", r.messages[0].text)
    }

    @Test fun savedPosts() {
        val s = parsed.savedPosts
        assertEquals(2, s.size)
        val reel = s[0]
        assertEquals("https://www.instagram.com/reel/AbC123_x/", reel.url)
        assertEquals("AbC123_x", reel.shortcode)
        assertEquals(PostKind.REEL, reel.kind)
        assertEquals("Aloo fry in 10 min #recipe", reel.caption)
        assertEquals("chef.r", reel.ownerUsername)
        assertEquals("Chef R", reel.ownerName)
        assertEquals(listOf("#recipe", "#food"), reel.hashtags)
        assertNotNull(reel.timeMs)
        assertEquals("https://www.instagram.com/p/ZZ9/", s[1].url)
        assertEquals(PostKind.POST, s[1].kind)
    }

    @Test fun collections() {
        val c = parsed.collections.single()
        assertEquals("Food", c.name)
        assertEquals(listOf("https://www.instagram.com/reel/AbC123_x/", "https://www.instagram.com/p/NEW42/"), c.itemUrls)
    }

    @Test fun music() {
        val m = parsed.music
        assertEquals(listOf("Song One", "Song Two", "Song Three"), m.map { it.title })
        assertEquals(listOf("Band A", "Band B", "Band C"), m.map { it.artist })
        assertNotNull(m[2].timeMs)
    }

    @Test fun storiesSortedWithHeicAndVideo() {
        val s = parsed.stories
        assertEquals(2, s.size)
        assertEquals(MediaKind.VIDEO, s[0].media?.kind)
        assertEquals("media/stories/202406/s1.heic", s[1].media?.path)
        assertEquals("beach day", s[1].caption)
    }

    @Test fun noLikedPostsInThisShape() {
        assertTrue(parsed.likedPosts.isEmpty())
    }

    @Test fun followingAndProfile() {
        val f = parsed.peopleLists.single()
        assertEquals("chef.r", f.people.single().username)
        assertNotNull(f.people.single().timeMs)
        assertEquals("test.user", parsed.profile.username)
        assertEquals("Test User", parsed.profile.name)
        assertEquals("just vibes", parsed.profile.bio)
        assertEquals("media/other/pp.jpg", parsed.profile.photo?.path)
        assertEquals("test.user", parsed.exportOwner)
    }

    @Test fun allMediaListsOnlyReferencedFiles() {
        val m = parsed.allMedia()
        assertEquals(5, m.size)
        assertTrue(parsed.warnings.isEmpty())
    }

    @Test fun meDetection() {
        assertEquals("Test User", Me.detect(parsed))
    }

    @Test fun dates() {
        val z = ZoneOffset.UTC
        assertEquals(Dates.parse("Dec 05, 2024 4:03 pm", z), Dates.parse("Dec 5, 2024, 4:03 PM", z))
        assertNotNull(Dates.parse("Jan 30, 2019, 3:39:12 PM", z))
        assertNotNull(Dates.parse("2024-03-01T10:00:00", z))
        assertNull(Dates.parse("yesterday", z))
        assertEquals(1733414580000L, Dates.parse("Dec 05, 2024 4:03 pm", z))
    }

    @Test fun links() {
        assertEquals("https://www.instagram.com/reel/X1/", Links.canonical("instagram.com/reels/X1?igsh=abc"))
        assertEquals("https://www.instagram.com/p/X2/", Links.canonical("https://www.instagram.com/someone/p/X2/"))
        assertEquals("chef.r", Links.profileUsername("https://www.instagram.com/_u/chef.r"))
        assertNull(Links.profileUsername("https://www.instagram.com/p/X2/"))
        assertEquals("https://www.instagram.com/reel/X1/embed/captioned/", Links.embedUrl("X1", PostKind.REEL))
    }

    @Test fun pathResolution() {
        val idx = PathIndex(listOf("a/your_instagram_activity/x/y.html", "a/media/z/1.jpg", "a/your_instagram_activity/x/photos/2.jpg"))
        assertEquals("media/z/1.jpg", idx.resolve("your_instagram_activity/x/y.html", "../../media/z/1.jpg"))
        assertEquals("media/z/1.jpg", idx.resolve("your_instagram_activity/x/y.html", "media/z/1.jpg"))
        assertEquals("your_instagram_activity/x/photos/2.jpg", idx.resolve("your_instagram_activity/x/y.html", "photos/2.jpg"))
        assertNull(idx.resolve("your_instagram_activity/x/y.html", "https://cdn/1.jpg"))
        assertNull(idx.resolve("your_instagram_activity/x/y.html", "nope.jpg"))
    }

    @Test fun jsonExportWarns() {
        val p = ExportParser(MapSource.ofText(mapOf("your_instagram_activity/messages/inbox/a/message_1.json" to "{}"))).parse()
        assertTrue(p.warnings.any { it.contains("HTML") })
        assertFalse(p.threads.isNotEmpty())
    }

    @Test fun brokenPageDoesNotStopOthers() {
        val files = Fixtures.files().toMutableMap()
        files[Fixtures.ROOT + "your_instagram_activity/saved/saved_music.html"] = "<html><body><main><div class='pam'>"
        val p = ExportParser(MapSource.ofText(files)).parse()
        assertEquals(2, p.savedPosts.size)
        assertEquals(2, p.threads.size)
    }
}
