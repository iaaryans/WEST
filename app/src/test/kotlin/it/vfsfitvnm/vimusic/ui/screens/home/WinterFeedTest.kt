package it.vfsfitvnm.vimusic.ui.screens.home

import org.junit.Assert.*
import org.junit.Test

class WinterFeedTest {
    @Test fun rotation() {
        assertTrue(WinterFeed.moods(-1).isEmpty())
        assertTrue(WinterFeed.moods(15).isEmpty())
        for(day in 0..14) {
            val moods=WinterFeed.moods(day)
            assertEquals(4,moods.distinctBy { it.title }.size)
            assertTrue(moods.all { it.query.isNotBlank() })
        }
        assertEquals("Christmas Hits", WinterFeed.moods(6).first().title)
        assertEquals("New Year Party", WinterFeed.moods(12).first().title)
    }
    @Test fun spread() {
        val base=(0..19).toList()
        for(slot in 0..2) {
            val mixed=WinterFeed.mix(base,listOf(21,22,23),slot)
            assertEquals(base,mixed.filter { it<20 })
            assertEquals(listOf(slot,slot+4,slot+8),mixed.indices.filter { mixed[it]>20 })
        }
    }
    @Test fun emptyAndShortFeeds() {
        assertEquals(listOf(4),WinterFeed.mix(emptyList(),listOf(4,5,6),2))
        assertEquals(listOf(1,4),WinterFeed.mix(listOf(1),listOf(4,5,6),2))
        assertEquals(listOf(1,2),WinterFeed.mix(listOf(1,2),emptyList(),2))
    }
}
