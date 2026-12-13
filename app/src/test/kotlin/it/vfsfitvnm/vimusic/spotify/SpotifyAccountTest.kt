package it.vfsfitvnm.vimusic.spotify

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SpotifyAccountTest {
    @Test fun likedSongsAndPlaylistItemsHaveDifferentWrappers() {
        val track = JSONObject("""{"name":"Title","type":"track","artists":[{"name":"A"},{"name":"B"}]}""")
        for (key in listOf("item","track")) {
            assertEquals(SpotifyImportTrack("Title","A, B"), SpotifyRows.track(JSONObject().put(key,track)))
        }
        assertNull(SpotifyRows.track(JSONObject().put("item",track.put("type","episode"))))
        assertNull(SpotifyRows.track(JSONObject().put("item",track.put("type","track").put("is_local",true))))
        assertNull(SpotifyRows.track(JSONObject("""{"track":null}""")))
    }

    @Test fun onlyOwnPlaylistsWithValidIds() {
        val row = JSONObject("""{"id":"0123456789012345678901","owner":{"id":"owner"},"name":"Library"}""")
        assertEquals("Library",SpotifyRows.own(row,"owner")?.name)
        assertNull(SpotifyRows.own(row,"other"))
        assertNull(SpotifyRows.own(row.put("id","../invalid"),"owner"))
    }
}
