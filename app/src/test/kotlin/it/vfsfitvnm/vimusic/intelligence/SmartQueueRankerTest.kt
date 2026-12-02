package it.vfsfitvnm.vimusic.intelligence

import org.junit.Assert.*
import org.junit.Test

class SmartQueueRankerTest {
    private fun track(id: String, artist: String = "") = SmartQueueRanker.Track(id, "Song $id", artist)

    @Test fun selectedSearchResultStartsFirstAndFollowingResultsStayInOrder() {
        val output = SmartQueueRanker.searchQueue(track("b"), listOf(track("a"), track("b"), track("c")))
        assertEquals(listOf("b", "c", "a"), output.map { it.id })
    }

    @Test fun handlesOneResultAndDeduplicatesAndBoundsSearchQueue() {
        assertEquals(listOf("one"), SmartQueueRanker.searchQueue(track("one"), listOf(track("one"), track("one"))).map { it.id })
        val output = SmartQueueRanker.searchQueue(track("7"), (0..30).map { track(it.toString()) }, 12)
        assertEquals(12, output.size)
        assertEquals("7", output.first().id)
        assertEquals(12, output.map { it.id }.toSet().size)
    }

    @Test fun currentlyPlayingAndAlreadyQueuedTracksNeverRepeatInRadio() {
        val output = SmartQueueRanker.radioQueue(
            listOf(track("a"), track("b"), track("b"), track("c")), track("a"),
            setOf("a", "c"), SmartQueueRanker.Signals()
        )
        assertEquals(listOf("b"), output.map { it.id })
    }

    @Test fun onboardingArtistImprovesDiscoveryRelevance() {
        val output = SmartQueueRanker.radioQueue(
            listOf(track("generic", "Unknown"), track("preferred", "Arijit Singh")), null,
            emptySet(), SmartQueueRanker.Signals(preferredArtists = setOf("Arijit Singh"))
        )
        assertEquals("preferred", output.first().id)
    }

    @Test fun mutedAndRecentlyPlayedArePenalized() {
        val output = SmartQueueRanker.radioQueue(
            listOf(track("muted"), track("recent"), track("new")), null, emptySet(),
            SmartQueueRanker.Signals(mutedSongs = setOf("muted"), recentlyPlayed = setOf("recent"))
        )
        assertEquals("new", output.first().id)
        assertTrue(output.none { it.id == "muted" })
    }

    @Test fun manualOrderIsNotReplacedByIntelligence() {
        val output = SmartQueueRanker.searchQueue(track("requested"), listOf(track("other"), track("requested")))
        assertEquals(listOf("requested", "other"), output.map { it.id })
    }

    @Test fun seedQueueExcludesUnrelatedSearchHits() {
        val result = SmartQueueRanker.seedQueue(track("seed", "Jagjit Singh"), listOf(
            track("rap", "Seedhe Maut"), track("ghazal", "Jagjit Singh, Chitra Singh"), track("pop", "Other")
        ))
        assertEquals(listOf("seed", "ghazal"), result.map { it.id })
    }

    @Test fun similarModePrioritizesCurrentArtistOverUnrelatedFavorite() {
        val result = SmartQueueRanker.radioQueue(
            listOf(track("rap", "Seedhe Maut"), track("ghazal", "Jagjit Singh, Chitra Singh")),
            track("seed", "Jagjit Singh"), emptySet(), SmartQueueRanker.Signals(
                preferredArtists = setOf("Seedhe Maut"), favoriteSongs = setOf("rap"),
                boostedSongs = setOf("rap"), artistAffinity = mapOf("Seedhe Maut" to 100),
                discoveryPercent = 100
            )
        )
        assertEquals("ghazal", result.first().id)
    }

    @Test fun providerOrderBeatsLateUnrelatedFavorite() {
        val candidates = (0..10).map { track("p$it", "Artist $it") } + track("favorite", "Unrelated")
        val result = SmartQueueRanker.radioQueue(candidates, track("seed", "Different"), emptySet(),
            SmartQueueRanker.Signals(favoriteSongs = setOf("favorite"), preferredArtists = setOf("Unrelated")))
        assertEquals("p0", result.first().id)
    }

    @Test fun earlySkipIsPenalized() {
        val result = SmartQueueRanker.radioQueue(listOf(track("skip", "Artist"), track("next", "Artist")),
            track("seed", "Artist"), emptySet(), SmartQueueRanker.Signals(skippedSongs = setOf("skip")))
        assertEquals("next", result.first().id)
    }

    @Test fun discoverReducesSameArtistBiasWithoutRandomTracks() {
        val candidates = listOf(track("related", "Other")) + (1..4).map { track("p$it", "Other $it") } + track("same", "Seed")
        val current = track("seed", "Seed")
        assertEquals("same", SmartQueueRanker.radioQueue(candidates, current, emptySet(), SmartQueueRanker.Signals()).first().id)
        assertEquals("related", SmartQueueRanker.radioQueue(candidates, current, emptySet(), SmartQueueRanker.Signals(style = "Discover")).first().id)
    }

    @Test fun unsolicitedKaraokeDoesNotBeatOriginalCandidate() {
        val current = SmartQueueRanker.Track("seed", "A song", "Artist")
        val candidates = listOf(
            SmartQueueRanker.Track("karaoke", "Other song (Karaoke)", "Artist"),
            SmartQueueRanker.Track("original", "Other song", "Artist")
        )
        assertEquals("original", SmartQueueRanker.radioQueue(candidates, current, emptySet(),
            SmartQueueRanker.Signals()).first().id)
    }

    @Test fun strongScriptMismatchLosesToMatchingScript() {
        val current = SmartQueueRanker.Track("seed", "दिल की बात", "Artist")
        val candidates = listOf(SmartQueueRanker.Track("other", "أغنية جميلة", "Other"),
            SmartQueueRanker.Track("matching", "प्यार का गीत", "Different"))
        assertEquals("matching", SmartQueueRanker.radioQueue(candidates, current, emptySet(),
            SmartQueueRanker.Signals()).first().id)
    }

    @Test fun emptyAndInvalidInputsDoNotCrash() {
        assertTrue(SmartQueueRanker.searchQueue(track(""), listOf(track("a"))).isEmpty())
        assertTrue(SmartQueueRanker.radioQueue(emptyList(), null, emptySet(), SmartQueueRanker.Signals()).isEmpty())
    }
}
