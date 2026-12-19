package com.afterglow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferTest {
    private val p by lazy { ExportParser(MapSource.ofText(Fixtures.files())).parse() }

    @Test fun oldestFirstByDefault() {
        val items = Transfer.items(p, Transfer.Scope.AllSaved)
        assertEquals(listOf("https://www.instagram.com/p/ZZ9/", "https://www.instagram.com/reel/AbC123_x/"), items.map { it.key })
        assertEquals(listOf("Food"), items[1].collections)
        val newest = Transfer.items(p, Transfer.Scope.AllSaved, oldestFirst = false)
        assertEquals(items.reversed().map { it.key }, newest.map { it.key })
    }

    @Test fun collectionIncludesLinksMissingFromSaved() {
        val items = Transfer.items(p, Transfer.Scope.Collection("Food"))
        assertEquals(setOf("https://www.instagram.com/reel/AbC123_x/", "https://www.instagram.com/p/NEW42/"), items.map { it.key }.toSet())
    }

    @Test fun unsortedAndMusic() {
        assertEquals(listOf("https://www.instagram.com/p/ZZ9/"), Transfer.items(p, Transfer.Scope.Unsorted).map { it.key })
        val music = Transfer.items(p, Transfer.Scope.Music)
        assertEquals(3, music.size)
        assertEquals("Song Three", music.first().track?.title) // oldest saved first (file is newest first)
    }

    @Test fun nextSkipsHandledAndProgressCounts() {
        val items = Transfer.items(p, Transfer.Scope.AllSaved)
        val states = mutableMapOf<String, Transfer.State>()
        assertEquals(items[0], Transfer.next(items, states, Transfer.Scope.AllSaved))
        states[items[0].key] = Transfer.State.SKIPPED
        assertEquals(items[1], Transfer.next(items, states, Transfer.Scope.AllSaved))
        states[items[1].key] = Transfer.State.DONE
        assertNull(Transfer.next(items, states, Transfer.Scope.AllSaved))
        val pr = Transfer.progress(items, states)
        assertEquals(1, pr.done); assertEquals(1, pr.skipped); assertEquals(0, pr.remaining)
        val skipped = Transfer.items(p, Transfer.Scope.Skipped, states = states)
        assertEquals(listOf(items[0].key), skipped.map { it.key })
        assertTrue(Transfer.next(skipped, states, Transfer.Scope.Skipped) != null)
    }
}
