package it.vfsfitvnm.vimusic.ui.screens.localplaylist

import it.vfsfitvnm.vimusic.models.Song
import org.junit.Assert.*
import org.junit.Test

class PlaylistShareTextTest {
    private fun song(id: String, title: String, artist: String? = null, artwork: String? = null) =
        Song(id = id, title = title, artistsText = artist, durationText = "3:20", thumbnailUrl = artwork)

    @Test fun keepsPublishedShortLink() {
        val link = "https://westapp.netlify.app/p/AbCdEf1234_-5678"
        assertEquals(link, shortLinkOrAttachment("portable playlist", publish = { link }))
    }

    @Test fun rejectsLegacyOrUnexpectedPublishedUrls() {
        val invalidLinks = listOf(
            "https://westapp.netlify.app/#playlist=" + "A".repeat(500),
            "https://example.com/p/AbCdEf1234_-5678",
            "https://westapp.netlify.app/p/AbCdEf1234_-5678?unexpected=1",
            "https://westapp.netlify.app/p/short"
        )
        invalidLinks.forEach { url ->
            var failures = 0
            assertNull(shortLinkOrAttachment("portable playlist", publish = { url }, onFailure = { failures++ }))
            assertEquals(1, failures)
        }
    }

    @Test fun usesAttachmentWhenShortLinkIsUnavailable() {
        val data = encodePlaylist("Mix", listOf(song("abcdefghijk", "First")))
        val result = shortLinkOrAttachment(data, publish = { throw java.io.IOException("Offline") })
        assertNull(result)
        assertEquals("Mix", decodePlaylist(data).name)
    }

    @Test(expected = kotlinx.coroutines.CancellationException::class)
    fun cancellationDoesNotOpenAttachmentShareSheet() {
        shortLinkOrAttachment("portable playlist", publish = { throw kotlinx.coroutines.CancellationException() })
    }

    @Test fun preservesPlaylistNameAndTrackOrder() {
        val songs = listOf(song("abcdefghijk", "First", "Artist A"),
            song("ABCDEFGHIJK", "Second", "Artist B"))
        val imported = decodePlaylist(encodePlaylist("My mix", songs))
        assertEquals("My mix", imported.name)
        assertEquals(songs, imported.songs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPortableLocalTracks() {
        encodePlaylist("Mix", listOf(song("content://private/music/42", "Local track")))
    }

    @Test fun stripsPrivateArtworkAndKeepsPublicArtwork() {
        val result = decodePlaylist(encodePlaylist("Mix", listOf(
            song("abcdefghijk", "First", artwork = "content://private/cover"),
            song("ABCDEFGHIJK", "Second", artwork = "https://i.ytimg.com/vi/ABCDEFGHIJK/default.jpg")
        )))
        assertNull(result.songs[0].thumbnailUrl)
        assertNotNull(result.songs[1].thumbnailUrl)
    }

    @Test fun removesDuplicatesAndNeverExportsListeningHistory() {
        val track = song("abcdefghijk", "Song").copy(likedAt = 123L, totalPlayTimeMs = 1000)
        val data = encodePlaylist("Mix", listOf(track, track))
        assertFalse(data.contains("likedAt"))
        assertFalse(data.contains("totalPlayTimeMs"))
        val result = decodePlaylist(data)
        assertEquals(1, result.songs.size)
        assertNull(result.songs.single().likedAt)
        assertEquals(0L, result.songs.single().totalPlayTimeMs)
    }
}
