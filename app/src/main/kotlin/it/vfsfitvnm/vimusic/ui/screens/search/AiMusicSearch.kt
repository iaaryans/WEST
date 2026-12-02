package it.vfsfitvnm.vimusic.ui.screens.search

import it.vfsfitvnm.vimusic.together.WestTogether
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object AiMusicSearch {
    private val http = OkHttpClient.Builder().callTimeout(18, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build()

    suspend fun refine(query: String): String? = withContext(Dispatchers.IO) {
        if (query.isBlank() || query.length > 300) return@withContext null
        val body = JSONObject().put("query", query.trim()).toString()
        try {
            http.newCall(Request.Builder().url(WestTogether.DEFAULT_SERVER + "/v1/music-query")
                .post(body.toRequestBody("application/json".toMediaType())).build()).execute().use {
                if (!it.isSuccessful) return@use null
                val result = JSONObject(it.body?.string().orEmpty()).optString("query").trim()
                result.takeIf { value -> value.isNotBlank() && value.length <= 160 && value.none { it.isISOControl() } }
            }
        } catch (_: IOException) { null }
          catch (_: org.json.JSONException) { null }
    }
}
