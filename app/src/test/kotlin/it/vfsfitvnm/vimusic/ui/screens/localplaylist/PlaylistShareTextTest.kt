package it.vfsfitvnm.vimusic.ui.screens.localplaylist

import it.vfsfitvnm.vimusic.models.Song
import org.junit.Assert.*
import org.junit.Test

class PlaylistShareTextTest {
    private fun song(id: String, title: String, artist: String? = null, artwork: String? = null) =
        Song(id = id, title = title, artistsText = artist, durationText = "3:20", thumbnailUrl = artwork)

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
