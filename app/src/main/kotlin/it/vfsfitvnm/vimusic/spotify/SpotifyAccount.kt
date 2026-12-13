package it.vfsfitvnm.vimusic.spotify

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import androidx.compose.runtime.*
import it.vfsfitvnm.vimusic.BuildConfig
import kotlinx.coroutines.*
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

internal data class SpotifyCollection(val id: String?, val name: String) {
    val liked get() = id == null
    val url get() = if (liked) "https://open.spotify.com/collection/tracks" else "https://open.spotify.com/playlist/$id"
}

internal object SpotifyRows {
    fun track(row: JSONObject): SpotifyImportTrack? {
        val item = row.optJSONObject("item") ?: row.optJSONObject("track") ?: return null
        if (item.optString("type", "track") != "track" || item.optBoolean("is_local")) return null
        val title = item.optString("name").trim()
        val artists = item.optJSONArray("artists") ?: return null
        val author = (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name") }
            .filter { it.isNotBlank() }.joinToString(", ")
        if (title.isBlank() || author.isBlank()) return null
        return SpotifyImportTrack(title, author)
    }
    fun own(row: JSONObject, user: String): SpotifyCollection? {
        if (user.isBlank() || row.optJSONObject("owner")?.optString("id") != user) return null
        val id = row.optString("id")
        if (!id.matches(Regex("[A-Za-z0-9]{22}"))) return null
        return SpotifyCollection(id, row.optString("name").ifBlank { "Spotify playlist" })
    }
}

/** Read-only, one-session PKCE. Tokens never go to WEST Cloud or local storage. */
internal object SpotifyAccount {
    const val REDIRECT = "westmusic-spotify://callback"
    private val client get() = BuildConfig.SPOTIFY_CLIENT_ID
    val configured get() = client.isNotBlank()
    private val http = OkHttpClient.Builder().followRedirects(false)
        .callTimeout(30, TimeUnit.SECONDS).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Pair<String,String>? = null
    private var started = 0L
    private var job: Job? = null
    private var token: String? = null
    private var expires = 0L
    var collections by mutableStateOf<List<SpotifyCollection>>(emptyList())
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE)
    private fun random() = encode(ByteArray(48).also { SecureRandom().nextBytes(it) })

    fun disconnect() {
        job?.cancel()
        pending = null
        collections = emptyList()
        token = null
        message = null
        busy = false
    }

    fun connect(context: Context) {
        if (!configured) return
        disconnect()
        val verifier = random()
        val state = random()
        pending = state to verifier
        started = SystemClock.elapsedRealtime()
        val challenge = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val uri = Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", client).appendQueryParameter("response_type","code")
            .appendQueryParameter("redirect_uri", REDIRECT).appendQueryParameter("state", state)
            .appendQueryParameter("scope", "playlist-read-private user-library-read")
            .appendQueryParameter("code_challenge_method","S256").appendQueryParameter("code_challenge",challenge)
            .appendQueryParameter("show_dialog","true").build()
        try { context.startActivity(Intent(Intent.ACTION_VIEW,uri)) }
        catch (_: android.content.ActivityNotFoundException) { pending = null; message = "Open Spotify sign-in with a browser." }
    }

    fun callback(uri: Uri) {
        val session = pending ?: return
        if (!uri.isHierarchical || uri.toString().substringBefore('?') != REDIRECT ||
            uri.getQueryParameter("state") != session.first) return
        pending = null
        val code = uri.getQueryParameter("code")
        if (code.isNullOrBlank() || SystemClock.elapsedRealtime() - started > 600000L) {
            message = "Spotify sign-in cancelled or expired. Try again."
            return
        }
        busy = true
        job = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val form = FormBody.Builder().add("grant_type","authorization_code")
                        .add("code",code).add("client_id",client).add("redirect_uri",REDIRECT)
                        .add("code_verifier",session.second).build()
                    val auth = read(Request.Builder().url("https://accounts.spotify.com/api/token").post(form).build())
                    val access = auth.getString("access_token")
                    val expiry = SystemClock.elapsedRealtime() + auth.getLong("expires_in") * 1000L
                    val user = get("me",access).getString("id")
                    val own = pages("me/playlists",access).mapNotNull { SpotifyRows.own(it,user) }.distinctBy { it.id }
                    Triple(access,expiry,own)
                }
                token = result.first
                expires = result.second
                collections = listOf(SpotifyCollection(null,"Liked Songs")) + result.third
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = errorText(e) }
            finally { busy = false }
        }
    }

    private class ApiFailure(val status: Int) : Exception()
    private fun errorText(e: Exception) = when ((e as? ApiFailure)?.status) {
        401 -> "Spotify session expired. Disconnect and reconnect."
        403 -> "Spotify restricted access. Check app access and account permissions."
        429 -> "Spotify rate limit reached. Try again later."
        else -> "Could not read Spotify. Check your connection and retry."
    }
    private fun read(request: Request): JSONObject = http.newCall(request).execute().use {
        if (!it.isSuccessful) throw ApiFailure(it.code)
        JSONObject(requireNotNull(it.body).string())
    }
    private fun get(path: String, access: String) = read(Request.Builder()
        .url("https://api.spotify.com/v1/$path").header("Authorization","Bearer $access").build())

    private suspend fun pages(path: String, access: String): List<JSONObject> {
        val rows = mutableListOf<JSONObject>()
        var offset = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val page = get("$path?limit=50&offset=$offset",access)
            val items = page.getJSONArray("items")
            for (i in 0 until items.length()) items.optJSONObject(i)?.let { rows.add(it) }
            if (page.isNull("next") || page.optString("next").isBlank()) return rows
            check(items.length() > 0)
            offset += items.length()
        }
    }

    suspend fun tracks(collection: SpotifyCollection): List<SpotifyImportTrack> {
        val access = token
        check(access != null && SystemClock.elapsedRealtime() < expires) { "Spotify session expired. Disconnect and reconnect." }
        return withContext(Dispatchers.IO) {
            try {
                val path = if (collection.liked) "me/tracks" else "playlists/${collection.id}/items"
                pages(path,access).mapNotNull(SpotifyRows::track)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error(errorText(e)) }
        }
    }
}
