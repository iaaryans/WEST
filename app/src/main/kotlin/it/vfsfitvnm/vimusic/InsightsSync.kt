package it.vfsfitvnm.vimusic

import android.content.SharedPreferences
import androidx.sqlite.db.SupportSQLiteDatabase
import it.vfsfitvnm.vimusic.listening.data.ListeningHistoryEntity
import it.vfsfitvnm.vimusic.listening.data.listeningHistory
import it.vfsfitvnm.vimusic.models.*
import it.vfsfitvnm.vimusic.personalization.TasteProfileStore
import org.json.JSONArray
import org.json.JSONObject

/** Positive IDs are local captures. Negative IDs identify imported server rows.
 * The server also deduplicates device backups by song and session timing. */
internal object InsightsSync {
    const val ENABLED = "insightsSync.v1"
    const val PRIVATE = "privateListening"
    // No saved value means automatic sync. Preserve an explicit per-profile opt-out.
    fun enabled(state: SharedPreferences): Boolean = state.getBoolean(ENABLED, true)

    fun canTransfer(state: SharedPreferences, prefs: SharedPreferences): Boolean =
        enabled(state) && !prefs.getBoolean(PRIVATE, false)

    private const val PAGE = 30

    private fun credits(db: SupportSQLiteDatabase, song: String, artists: Boolean): JSONArray {
        val sql = if (artists)
            "SELECT a.id,a.name,a.thumbnailUrl,NULL FROM Artist a JOIN SongArtistMap m ON a.id=m.artistId WHERE m.songId=? LIMIT 20"
        else "SELECT a.id,a.title,a.thumbnailUrl,a.authorsText FROM Album a JOIN SongAlbumMap m ON a.id=m.albumId WHERE m.songId=? LIMIT 20"
        val out = JSONArray()
        db.query(sql, arrayOf<Any>(song)).use { c ->
            while (c.moveToNext()) {
                val row = JSONArray()
                for (i in 0..3) row.put(c.getString(i) ?: JSONObject.NULL)
                out.put(row)
            }
        }
        return out
    }

    private fun restore(db: SupportSQLiteDatabase, entry: JSONObject) {
        val play = entry.getJSONObject("play")
        val song = play.getJSONArray("song")
        val id = song.getString(0)
        val start = play.getLong("start")
        val end = play.getLong("end")
        val ms = play.getLong("ms")
        val importedId = -entry.getLong("seq")
        require(importedId < 0)
        val exists = db.query("SELECT 1 FROM ListeningHistory WHERE timestamp=? AND songId=? AND endedAt=? AND playedMs=? LIMIT 1",
            arrayOf<Any>(start, id, end, ms)).use { it.moveToFirst() }
        if (exists) return
        CloudLibrary.restoreSong(song)
        fun JSONArray.optional(i: Int) = if (isNull(i)) null else getString(i)
        val artists = play.getJSONArray("artists")
        for (i in 0 until artists.length()) {
            val a = artists.getJSONArray(i)
            val artist = Artist(a.getString(0), a.optional(1), a.optional(2))
            Database.insert(listOf(artist), listOf(SongArtistMap(id, artist.id)))
        }
        val albums = play.getJSONArray("albums")
        for (i in 0 until albums.length()) {
            val a = albums.getJSONArray(i)
            val album = Album(a.getString(0), a.optional(1), a.optional(2), authorsText = a.optional(3))
            Database.insert(album, SongAlbumMap(id, album.id, null))
        }
        Database.listeningHistory.insert(ListeningHistoryEntity(importedId, id, start, end, ms, play.getBoolean("counted")))
    }

    fun sync(state: SharedPreferences, prefs: SharedPreferences, owner: String, post: (JSONObject) -> JSONObject): Boolean {
        val room = DatabaseInitializer.Instance
        val db = room.openHelper.writableDatabase
        repeat(12) {
            if (!canTransfer(state, prefs)) return false
            val after = state.getLong("insights.pull", 0)
            var sent = state.getLong("insights.push", 0)
            val batch = JSONArray()
            db.query("""SELECT h.id,h.timestamp,h.endedAt,h.playedMs,h.counted,s.id,s.title,s.artistsText,s.durationText,s.thumbnailUrl
                FROM ListeningHistory h JOIN Song s ON s.id=h.songId WHERE h.id>? ORDER BY h.id LIMIT $PAGE""",
                arrayOf<Any>(sent)).use { c ->
                while (c.moveToNext()) {
                    sent = c.getLong(0)
                    val song = JSONArray()
                    for (i in 5..9) song.put(c.getString(i) ?: JSONObject.NULL)
                    batch.put(JSONObject().put("song", song).put("start", c.getLong(1))
                        .put("end", c.getLong(2)).put("ms", c.getLong(3)).put("counted", c.getInt(4) != 0)
                        .put("artists", credits(db, c.getString(5), true)).put("albums", credits(db, c.getString(5), false)))
                }
            }
            val moods = TasteProfileStore.load(prefs).moods
            val local = JSONArray(moods).toString()
            val baseline = state.getString("insights.taste", null)
            val body = JSONObject().put("owner", owner).put("after", after).put("plays", batch)
            if (baseline != local && (baseline != null || moods.isNotEmpty())) body.put("moods", JSONArray(moods))
            val result = post(body)
            if (!canTransfer(state, prefs)) return false
            val rows = result.getJSONArray("rows")
            var last = after
            room.runInTransaction(Runnable {
                for (i in 0 until rows.length()) {
                    val entry = rows.getJSONObject(i)
                    check(entry.getLong("seq") > last)
                    restore(db, entry)
                    last = entry.getLong("seq")
                }
            })
            val edit = state.edit().putLong("insights.pull", last).putLong("insights.push", sent)
            val remote = result.optJSONArray("moods")
            if (remote != null && TasteProfileStore.load(prefs).moods == moods) {
                val values = (0 until remote.length()).map { remote.getString(it) }
                if (values != moods) {
                    val profile = JSONObject(prefs.getString(TasteProfileStore.PROFILE,null) ?: "{}")
                    check(prefs.edit().putString(TasteProfileStore.PROFILE, profile.put("moods",remote).toString()).commit())
                }
                edit.putString("insights.taste", remote.toString())
            }
            check(edit.commit())
            if (batch.length() < PAGE && rows.length() < PAGE) return true
        }
        return false
    }
}
