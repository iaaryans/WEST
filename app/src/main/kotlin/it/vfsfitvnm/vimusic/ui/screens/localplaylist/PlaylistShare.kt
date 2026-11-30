package it.vfsfitvnm.vimusic.ui.screens.localplaylist

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Base64
import it.vfsfitvnm.vimusic.sharing.SongShareCard
import it.vfsfitvnm.vimusic.sharing.WEST_SHARE_HOME
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.io.ByteArrayInputStream
import android.widget.Toast
import androidx.core.content.FileProvider
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.internal
import it.vfsfitvnm.vimusic.models.Playlist
import it.vfsfitvnm.vimusic.models.PlaylistWithSongs
import it.vfsfitvnm.vimusic.models.Song
import it.vfsfitvnm.vimusic.models.SongPlaylistMap
import java.io.File
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val videoId = Regex("[A-Za-z0-9_-]{11}")
private const val MAX_FILE_BYTES = 8 * 1024 * 1024
private const val MAX_TRACKS = 10000
internal const val WEST_PLAYLIST_MIME = "application/vnd.west.playlist+json"

internal data class PortablePlaylist(val name: String, val songs: List<Song>)

private fun label(value: String, fallback: String): String =
    value.trim().ifBlank { fallback }.take(500)

private fun publicArtwork(value: String?): String? {
    if (value == null || value.length > 2048) return null
    val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    return value.takeIf {
        uri.scheme == "https" && uri.userInfo == null &&
            (host == "i.ytimg.com" || host.endsWith(".googleusercontent.com") || host == "yt3.ggpht.com")
    }
}

internal fun encodePlaylist(name: String, songs: List<Song>): String {
    require(songs.size <= MAX_TRACKS)
    require(songs.all { videoId.matches(it.id) }) { "Playlist contains non-portable tracks" }
    return JSONObject().apply {
        put("format", "west-playlist")
        put("version", 1)
        put("name", label(name, "WEST playlist"))
        put("tracks", JSONArray().apply {
            songs.distinctBy { it.id }.forEach { song ->
                put(JSONObject().apply {
                    put("id", song.id)
                    put("title", label(song.title, "Unknown song"))
                    put("artist", song.artistsText?.take(500) ?: JSONObject.NULL)
                    put("duration", song.durationText?.take(32) ?: JSONObject.NULL)
                    put("artwork", publicArtwork(song.thumbnailUrl) ?: JSONObject.NULL)
                })
            }
        })
    }.toString()
}

internal fun decodePlaylist(json: String): PortablePlaylist {
    val root = JSONObject(json)
    require(root.getString("format") == "west-playlist" && root.getInt("version") == 1)
    val tracks = root.getJSONArray("tracks")
    require(tracks.length() <= MAX_TRACKS)
    val songs = (0 until tracks.length()).map { index ->
        val track = tracks.getJSONObject(index)
        val id = track.getString("id")
        require(videoId.matches(id)) { "Invalid song ID" }
        fun optional(key: String, max: Int): String? =
            if (track.isNull(key)) null else track.getString(key).take(max)
        Song(id = id, title = label(track.getString("title"), "Unknown song"),
            artistsText = optional("artist", 500), durationText = optional("duration", 32),
            thumbnailUrl = publicArtwork(optional("artwork", 2048)))
    }.distinctBy { it.id }
    return PortablePlaylist(label(root.getString("name"), "WEST playlist"), songs)
}

private const val MAX_SHARE_LINK = 6000

internal fun playlistShareLink(content: String): String? {
    val compressed = ByteArrayOutputStream().apply {
        GZIPOutputStream(this).use { it.write(content.toByteArray(Charsets.UTF_8)) }
    }.toByteArray()
    val encoded = Base64.encodeToString(compressed, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    return "${WEST_SHARE_HOME}#playlist=$encoded".takeIf { it.length <= MAX_SHARE_LINK }
}

internal fun decodePlaylistLink(encoded: String): PortablePlaylist {
    require(encoded.length <= MAX_SHARE_LINK && encoded.matches(Regex("[A-Za-z0-9_-]+")))
    val bytes = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    val out = ByteArrayOutputStream()
    GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(out.size() + count <= MAX_FILE_BYTES)
            out.write(buffer, 0, count)
        }
    }
    return decodePlaylist(out.toString("UTF-8"))
}

private suspend fun playlistArtwork(context: Context, songs: List<Song>): Bitmap? {
    val covers = songs.mapNotNull { publicArtwork(it.thumbnailUrl) }.distinct().take(4)
    if (covers.isEmpty()) return null
    val bitmap = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.rgb(48, 43, 65))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    var loaded = 0
    for ((index, url) in covers.withIndex()) {
        val art = SongShareCard.loadArtwork(context, url) ?: continue
        try {
            val side = minOf(art.width, art.height)
            val left = (art.width - side) / 2
            val top = (art.height - side) / 2
            val x = (index % 2) * 400f
            val y = (index / 2) * 400f
            val destination = if (covers.size == 1) RectF(0f, 0f, 800f, 800f)
                else RectF(x, y, x + 400f, y + 400f)
            canvas.drawBitmap(art, Rect(left, top, left + side, top + side), destination, paint)
            loaded++
        } finally { art.recycle() }
    }
    if (loaded == 0) { bitmap.recycle(); return null }
    return bitmap
}

internal suspend fun shareLocalPlaylist(context: Context, playlist: PlaylistWithSongs) {
    try {
        val intent = withContext(Dispatchers.IO) {
            val content = encodePlaylist(playlist.playlist.name, playlist.songs)
            val bytes = content.toByteArray(Charsets.UTF_8)
            require(bytes.size <= MAX_FILE_BYTES)
            val directory = File(context.cacheDir, "shared")
            check(directory.isDirectory || directory.mkdirs())
            val file = File.createTempFile("WEST-playlist-", ".westplaylist", directory)
            try {
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val link = try {
                    publishPlaylistLink(content)
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { null }
                val art = playlistArtwork(context, playlist.songs)
                val bitmap = try {
                    SongShareCard.render(context, art, label(playlist.playlist.name, "WEST playlist"),
                        "${playlist.songs.size} songs · WEST Playlist", WEST_SHARE_HOME)
                } finally { art?.recycle() }
                val card = File.createTempFile("WEST-playlist-card-", ".png", directory)
                try {
                    card.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                } finally { bitmap.recycle() }
                val cardUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", card)
                if (link != null) Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, cardUri)
                    putExtra(Intent.EXTRA_TEXT, "${playlist.playlist.name} · ${playlist.songs.size} songs\n$link")
                    clipData = ClipData.newRawUri("WEST playlist card", cardUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } else Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "Import the attached WEST playlist in Library → Import Playlist.\n$WEST_SHARE_HOME")
                    clipData = ClipData.newRawUri("WEST playlist", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }
        if (intent.type != "image/png") Toast.makeText(context, "Short link unavailable. Sharing a portable playlist file instead.", Toast.LENGTH_LONG).show()
        context.startActivity(Intent.createChooser(intent, "Share playlist"))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Toast.makeText(context, if (playlist.songs.any { !videoId.matches(it.id) })
            "Playlist contains tracks that cannot be shared as playable songs"
        else "Couldn't share playlist", Toast.LENGTH_LONG).show()
    }
}

/** Import creates a new local playlist; it never replaces existing songs or playlists. */
internal suspend fun importWestPlaylist(context: Context, uri: Uri): Playlist = withContext(Dispatchers.IO) {
    require(uri.scheme == "content")
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(out.size() + count <= MAX_FILE_BYTES) { "Playlist file too large" }
            out.write(buffer, 0, count)
        }
        out.toByteArray()
    } ?: error("Cannot open playlist")
    savePortablePlaylist(decodePlaylist(String(bytes, Charsets.UTF_8)))
}

internal suspend fun savePortablePlaylist(portable: PortablePlaylist): Playlist = withContext(Dispatchers.IO) {
    var id = -1L
    Database.internal.runInTransaction {
        id = Database.insert(Playlist(name = portable.name))
        check(id > 0)
        portable.songs.forEachIndexed { index, song ->
            Database.insert(song)
            Database.insert(SongPlaylistMap(songId = song.id, playlistId = id, position = index))
        }
    }
    Playlist(id = id, name = portable.name)
}
