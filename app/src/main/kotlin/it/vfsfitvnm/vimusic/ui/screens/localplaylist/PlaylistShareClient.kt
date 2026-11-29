package it.vfsfitvnm.vimusic.ui.screens.localplaylist

import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val ENDPOINT = "https://westapp.netlify.app/api/playlist-share"
private const val MAX_RESPONSE = 512 * 1024
private val shortIdPattern = Regex("[A-Za-z0-9_-]{16}")

internal fun validSharedPlaylistId(id: String?): String? = id?.takeIf(shortIdPattern::matches)

internal fun sharedPlaylistId(uri: Uri): String? = when {
    uri.scheme == "https" && uri.host == "westapp.netlify.app" &&
        uri.pathSegments.size == 2 && uri.pathSegments.first() == "p" ->
        validSharedPlaylistId(uri.pathSegments[1])
    uri.scheme == "west" && uri.host == "share" -> validSharedPlaylistId(uri.getQueryParameter("playlist"))
    else -> null
}

private fun request(method: String, id: String? = null, body: String? = null): String {
    val url = if (id == null) ENDPOINT else "$ENDPOINT?id=$id"
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = method
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 8000
        connection.readTimeout = 12000
        connection.setRequestProperty("Accept", "application/json")
        if (body != null) {
            val bytes = body.toByteArray(Charsets.UTF_8)
            require(bytes.size <= MAX_RESPONSE)
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
        }
        check(connection.responseCode in 200..299) { "Playlist service unavailable" }
        val output = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= MAX_RESPONSE)
                output.write(buffer, 0, count)
            }
        }
        return output.toString("UTF-8")
    } finally { connection.disconnect() }
}

internal fun publishPlaylistLink(content: String): String {
    val id = validSharedPlaylistId(JSONObject(request("POST", body = content)).getString("id"))
        ?: error("Invalid playlist share ID")
    return "https://westapp.netlify.app/p/$id"
}

internal fun fetchSharedPlaylist(id: String): PortablePlaylist {
    require(validSharedPlaylistId(id) != null)
    return decodePlaylist(request("GET", id = id))
}
