package it.vfsfitvnm.vimusic

import android.content.Context
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import it.vfsfitvnm.vimusic.models.*
import java.io.IOException

internal class GoogleLibrary(private val context: Context, permission: String) {
    companion object {
        const val DRIVE = "https://www.googleapis.com/auth/drive.appdata"
        const val YOUTUBE = "https://www.googleapis.com/auth/youtube.readonly"
        private const val FILE = "west-library-v1.json"
        private val http = OkHttpClient.Builder().followRedirects(false).build()
    }

    private val prefs = WestSync.prefs(context)
    private val user = requireNotNull(GoogleSignIn.getLastSignedInAccount(context))
    private val token: String
    init {
        check(user.id != null && user.id == prefs.getString("active",null))
        token = GoogleAuthUtil.getToken(context,requireNotNull(user.account),"oauth2:$permission")
    }

    private fun call(url: String, body: RequestBody? = null, patch: Boolean = false): JSONObject {
        check(user.id == prefs.getString("active",null))
        val builder = Request.Builder().url(url).header("Authorization","Bearer $token")
        if (body != null) {
            if (patch) builder.patch(body) else builder.post(body)
        }
        return http.newCall(builder.build()).execute().use {
            if (it.code == 401) GoogleAuthUtil.clearToken(context,token)
            if (!it.isSuccessful) throw IOException("Google API returned ${it.code}")
            JSONObject(requireNotNull(it.body).string())
        }
    }

    private fun fileId(): String? {
        val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("spaces","appDataFolder")
            .addQueryParameter("q","name='$FILE' and trashed=false")
            .addQueryParameter("orderBy","modifiedTime desc").build()
        return call(url.toString()).getJSONArray("files").optJSONObject(0)?.getString("id")
    }

    fun backup() {
        val room = DatabaseInitializer.Instance
        val db = room.openHelper.writableDatabase
        val data = JSONObject().put("version",1).put("account",user.id)
        room.runInTransaction(Runnable {
            data.put("likes",CloudLibrary.songs(db))
            val playlists = JSONArray()
            db.query("SELECT id,name FROM Playlist ORDER BY id").use { cursor ->
                while (cursor.moveToNext()) {
                    playlists.put(JSONObject().put("name",cursor.getString(1))
                        .put("tracks",CloudLibrary.songs(db,cursor.getLong(0))))
                }
            }
            data.put("playlists",playlists)
        })
        val json = "application/json; charset=UTF-8".toMediaType()
        val content = data.toString().toRequestBody(json)
        val root = "https://www.googleapis.com/upload/drive/v3/files"
        val id = fileId()
        if (id == null) {
            val meta = JSONObject().put("name",FILE).put("parents",JSONArray().put("appDataFolder"))
            val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
                .addPart(meta.toString().toRequestBody(json)).addPart(content).build()
            call("$root?uploadType=multipart",body)
        } else call("$root/$id?uploadType=media",content,true)
        prefs.edit().putLong("lastBackup",System.currentTimeMillis()).apply()
    }

    fun restore(): String {
        val id = fileId() ?: return "No WEST backup found"
        val data = call("https://www.googleapis.com/drive/v3/files/$id?alt=media")
        check(data.getInt("version")==1 && data.getString("account")==user.id)
        applyLibrary(data)
        return "Drive library restored"
    }

    private fun pages(resource: String, query: String, consume: (JSONObject)->Unit) {
        var next = ""
        do {
            val url = "https://www.googleapis.com/youtube/v3/$resource?maxResults=50&$query"
                .toHttpUrl().newBuilder().apply {
                    if (next.isNotEmpty()) addQueryParameter("pageToken",next)
                }.build()
            val page = call(url.toString())
            val items = page.getJSONArray("items")
            for (i in 0 until items.length()) consume(items.getJSONObject(i))
            next = page.optString("nextPageToken","")
        } while (next.isNotEmpty())
    }

    private fun track(item: JSONObject): JSONArray? {
        val snippet = item.getJSONObject("snippet")
        val id = snippet.optJSONObject("resourceId")?.optString("videoId") ?: item.optString("id")
        if (!id.matches(Regex("[A-Za-z0-9_-]{11}")) || !snippet.has("thumbnails")) return null
        val artist = snippet.optString("videoOwnerChannelTitle",snippet.optString("channelTitle"))
        return JSONArray().put(id).put(snippet.getString("title")).put(artist).put(JSONObject.NULL)
            .put("https://i.ytimg.com/vi/$id/hqdefault.jpg")
    }

    fun youtube(): String {
        val likes = JSONArray()
        val playlists = JSONArray()
        pages("videos","part=snippet&myRating=like") { track(it)?.let { row -> likes.put(row) } }
        pages("playlists","part=snippet&mine=true") { item ->
            val id = item.getString("id")
            val tracks = JSONArray()
            pages("playlistItems","part=snippet&playlistId=$id") { video ->
                track(video)?.let { tracks.put(it) }
            }
            playlists.put(JSONObject().put("name",item.getJSONObject("snippet").getString("title"))
                .put("tracks",tracks))
        }
        applyLibrary(JSONObject().put("likes",likes).put("playlists",playlists))
        return "Read ${likes.length()} likes and ${playlists.length()} playlists"
    }

    private fun applyLibrary(data: JSONObject) {
        val room = DatabaseInitializer.Instance
        val db = room.openHelper.writableDatabase
        room.runInTransaction(Runnable {
            check(user.id == prefs.getString("active",null))
            val likes = data.getJSONArray("likes")
            for (i in 0 until likes.length()) {
                val id = CloudLibrary.restoreSong(likes.getJSONArray(i))
                db.execSQL("UPDATE Song SET likedAt=? WHERE id=? AND likedAt IS NULL",
                    arrayOf<Any>(System.currentTimeMillis()-i,id))
            }
            val lists = data.getJSONArray("playlists")
            for (i in 0 until lists.length()) {
                val list = lists.getJSONObject(i)
                val name = list.getString("name")
                val tracks = list.getJSONArray("tracks")
                val ids = (0 until tracks.length()).map { CloudLibrary.restoreSong(tracks.getJSONArray(it)) }.distinct()
                val exists = db.query("SELECT id FROM Playlist WHERE name=?",arrayOf<Any>(name)).use { cursor ->
                    var found = false
                    while (!found && cursor.moveToNext()) {
                        val rows = CloudLibrary.songs(db,cursor.getLong(0))
                        found = rows.length()==ids.size && ids.indices.all { rows.getJSONArray(it).getString(0)==ids[it] }
                    }
                    found
                }
                if (exists) continue
                val target = Database.insert(Playlist(name=name))
                check(target > 0)
                ids.forEachIndexed { pos,id -> Database.insert(SongPlaylistMap(id,target,pos)) }
            }
        })
    }
}
