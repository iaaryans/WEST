package it.vfsfitvnm.vimusic

import android.content.SharedPreferences
import androidx.sqlite.db.SupportSQLiteDatabase
import it.vfsfitvnm.vimusic.models.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal object CloudLibrary {
    private fun hash(value: String) = UUID.nameUUIDFromBytes(value.toByteArray()).toString()
    internal fun songs(db: SupportSQLiteDatabase, playlist: Long? = null): JSONArray {
        val sql = "SELECT s.id,s.title,s.artistsText,s.durationText,s.thumbnailUrl FROM Song s " +
            if (playlist == null) "WHERE s.likedAt IS NOT NULL" else
                "JOIN SongPlaylistMap m ON s.id=m.songId WHERE m.playlistId=$playlist ORDER BY m.position"
        val result = JSONArray()
        db.query(sql).use { cursor ->
            while (cursor.moveToNext()) {
                val row = JSONArray()
                for (i in 0..4) row.put(cursor.getString(i) ?: JSONObject.NULL)
                result.put(row)
            }
        }
        return result
    }

    internal fun restoreSong(row: JSONArray): String {
        fun opt(index: Int) = if (row.isNull(index)) null else row.getString(index)
        val id = row.getString(0)
        Database.insert(Song(id,row.getString(1),opt(2),opt(3),opt(4)))
        return id
    }

    fun sync(prefs: SharedPreferences, remote: JSONObject, send: (JSONObject) -> JSONObject?): Boolean {
        var complete = true
        val room = DatabaseInitializer.Instance
        val db = room.openHelper.writableDatabase
        val local = mutableMapOf<String,JSONObject>()
        val ids = mutableMapOf<String,Long>()
        val rows = remote.getJSONArray("records")
        val server = (0 until rows.length()).map { rows.getJSONObject(it) }
            .associateBy { it.getString("kind") + "/" + it.getString("record_id") }
        room.runInTransaction(Runnable {
            val likes = songs(db)
            for (i in 0 until likes.length()) {
                val song = likes.getJSONArray(i)
                local["favourite/"+song.getString(0)] = JSONObject().put("song",song)
            }
            db.query("SELECT id,name FROM Playlist").use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val uuid = prefs.getString("playlist$id",null) ?: UUID.randomUUID().toString().also {
                        check(prefs.edit().putString("playlist$id",it).commit())
                    }
                    val key = "playlist/$uuid"
                    ids[key] = id
                    local[key] = JSONObject().put("name",cursor.getString(1)).put("tracks",songs(db,id))
                }
            }
        })
        for (key in server.keys + local.keys) {
            val row = server[key]
            val revision = row?.getLong("revision") ?: 0L
            val previous = prefs.getLong("rev:$key",0)
            val here = local[key]
            val there = row?.optJSONObject("payload")
            val fingerprint = hash(here.toString())
            val changed = prefs.getString("hash:$key",null) != fingerprint
            val kind = key.substringBefore('/')
            val id = key.substringAfter('/')
            var synced = here
            var version = revision
            if (here.toString() != there.toString()) {
                if (previous == revision && changed) {
                    val update = JSONObject().put("kind",kind).put("record_id",id)
                        .put("revision",revision).put("operation",hash("$key/$revision/$fingerprint"))
                        .put("payload",here ?: JSONObject.NULL)
                    val response = send(update)
                    if (response == null) {
                        complete = false
                        continue
                    }
                    version = response.getLong("revision")
                } else {
                    room.runInTransaction(Runnable {
                        if (changed && previous > 0L && here != null && kind == "playlist") {
                            val original = ids.getValue(key)
                            val copy = Database.insert(Playlist(name = here.getString("name") + " (local edits)"))
                            check(copy > 0)
                            db.execSQL(
                                "INSERT INTO SongPlaylistMap(songId,playlistId,position) " +
                                    "SELECT songId,?,position FROM SongPlaylistMap WHERE playlistId=?",
                                arrayOf<Any>(copy, original)
                            )
                            complete = false
                        }
                        if (kind == "favourite") {
                            if (there != null) check(restoreSong(there.getJSONArray("song")) == id)
                            db.execSQL("UPDATE Song SET likedAt=? WHERE id=?",
                                arrayOf<Any?>(if (there == null) null else System.currentTimeMillis(),id))
                        } else if (kind == "playlist") {
                            val old = ids[key]
                            if (there == null) {
                                if (old != null) Database.delete(Playlist(old,""))
                            } else {
                                val name = there.getString("name")
                                val target = old ?: Database.insert(Playlist(name=name))
                                check(target > 0)
                                if (old != null) {
                                    db.execSQL("UPDATE Playlist SET name=? WHERE id=?",arrayOf<Any>(name,target))
                                    Database.clearPlaylist(target)
                                }
                                val tracks = there.getJSONArray("tracks")
                                for (pos in 0 until tracks.length()) {
                                    val track = restoreSong(tracks.getJSONArray(pos))
                                    Database.insert(SongPlaylistMap(track,target,pos))
                                }
                                check(prefs.edit().putString("playlist$target",id).commit())
                            }
                        }
                    })
                    synced = there
                }
            }
            check(prefs.edit().putLong("rev:$key",version).putString("hash:$key",hash(synced.toString())).commit())
        }
        return complete
    }
}
