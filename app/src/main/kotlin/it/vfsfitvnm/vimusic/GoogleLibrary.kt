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

internal class GoogleLibrary(private val context: Context) {
    companion object {
        const val DRIVE = "https://www.googleapis.com/auth/drive.appdata"
        private const val FILE = "west-library-v1.json"
        private val http = OkHttpClient.Builder().followRedirects(false).build()
    }

    private val prefs = WestSync.prefs(context)
    private val user = requireNotNull(GoogleSignIn.getLastSignedInAccount(context))
    private val token: String
    init {
        check(user.id != null && user.id == prefs.getString("active",null))
        token = GoogleAuthUtil.getToken(context,requireNotNull(user.account),"oauth2:$DRIVE")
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
