package it.vfsfitvnm.innertube.requests

import it.vfsfitvnm.innertube.Innertube
import it.vfsfitvnm.innertube.models.PlayerResponse
import it.vfsfitvnm.innertube.models.bodies.PlayerBody
import it.vfsfitvnm.innertube.utils.runCatchingNonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

private val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    isLenient = true
}

private const val signatureTimestamp = 20717

private data class ClientSpec(
    val label: String,
    val clientName: String,
    val clientVersion: String,
    val clientHeaderName: String?,
    val clientHeaderValue: String?,
    val userAgent: String,
    val origin: String?,
    val extraContext: Map<String, String> = emptyMap(),
)

private fun spec(
    label: String,
    clientName: String,
    clientVersion: String,
    clientHeaderName: String? = null,
    clientHeaderValue: String? = null,
    userAgent: String,
    origin: String? = null,
    extraContext: Map<String, String> = emptyMap(),
) = ClientSpec(label, clientName, clientVersion, clientHeaderName, clientHeaderValue, userAgent, origin, extraContext)

/**
 * Anonymous clients tried in order. Each entry was verified against the live
 * InnerTube endpoint; all of them return direct stream URLs (url inside
 * adaptiveFormats) without requiring a PO token.
 */
private val anonymousClients = listOf(
    // Primary: unchanged from the original WEST resolver.
    spec(
        label = "VISIONOS",
        clientName = "VISIONOS",
        clientVersion = "1.02",
        clientHeaderName = "101",
        clientHeaderValue = "1.02",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
        origin = "https://www.youtube.com",
        extraContext = mapOf(
            "deviceMake" to "Apple",
            "deviceModel" to "RealityDevice17,1",
            "userAgent" to "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            "osName" to "visionOS",
            "osVersion" to "26.5.23O471",
        ),
    ),
    spec(
        label = "ANDROID_VR",
        clientName = "ANDROID_VR",
        clientVersion = "1.60.19",
        userAgent = "Mozilla/5.0 (Quest 3) com.google.android.apps.youtube.vr.oculus/1.60.19 (Mozilla/5.0 (Linux; Android 12L; Quest 3) AppleWebKit/537.36 (KHTML, like Gecko) OculusBrowser/20.9.0.0.18.298578619 Mobile Safari/537.36)",
    ),
    spec(
        label = "ANDROID",
        clientName = "ANDROID",
        clientVersion = "20.10.43",
        clientHeaderName = "3",
        clientHeaderValue = "20.10.43",
        userAgent = "com.google.android.youtube/20.10.43 (Linux; U; Android 15) gzip",
        extraContext = mapOf(
            "deviceMake" to "Google",
            "deviceModel" to "Pixel 9",
            "osName" to "Android",
            "osVersion" to "15",
        ),
    ),
    spec(
        label = "IOS",
        clientName = "IOS",
        clientVersion = "20.10.4",
        clientHeaderName = "5",
        clientHeaderValue = "20.10.4",
        userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS18_1_0 like Mac OS X)",
        extraContext = mapOf(
            "deviceMake" to "Apple",
            "deviceModel" to "iPhone16,2",
            "osName" to "iPhone",
            "osVersion" to "18.1.0.22B83",
        ),
    ),
)

/**
 * Clients used only for the signed-in fallback. YouTube answers anonymous
 * player requests with LOGIN_REQUIRED ("confirm you're not a bot") for many
 * tracks; retrying with a Bearer token from the signed-in Google account
 * resolves them without needing any PO token.
 */
private val signedInClients = listOf(
    spec(
        label = "WEB_REMIX-auth",
        clientName = "WEB_REMIX",
        clientVersion = "1.20250310.01.00",
        clientHeaderName = "67",
        clientHeaderValue = "1.20250310.01.00",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
        origin = "https://music.youtube.com",
        extraContext = mapOf(
            "osName" to "Windows",
            "osVersion" to "10.0",
        ),
    ),
    spec(
        label = "ANDROID-auth",
        clientName = "ANDROID",
        clientVersion = "20.10.43",
        clientHeaderName = "3",
        clientHeaderValue = "20.10.43",
        userAgent = "com.google.android.youtube/20.10.43 (Linux; U; Android 15) gzip",
        extraContext = mapOf(
            "deviceMake" to "Google",
            "deviceModel" to "Pixel 9",
            "osName" to "Android",
            "osVersion" to "15",
        ),
    ),
)

/** Client that most recently produced a playable response; tried first. */
@Volatile
private var preferredClient: ClientSpec? = null

private fun PlayerResponse?.usable(): Boolean =
    this?.playabilityStatus?.status == "OK" && this?.streamingData?.highestQualityFormat != null

private fun playerPayload(
    videoId: String,
    client: ClientSpec,
    visitorData: String?,
): JsonObject = buildJsonObject {
    put("videoId", JsonPrimitive(videoId))
    put("contentCheckOk", JsonPrimitive(true))
    put("racyCheckOk", JsonPrimitive(true))
    put("playbackContext", buildJsonObject {
        put("contentPlaybackContext", buildJsonObject {
            put("html5Preference", JsonPrimitive("HTML5_PREF_WANTS"))
            put("signatureTimestamp", JsonPrimitive(signatureTimestamp))
        })
    })
    put("context", buildJsonObject {
        put("client", buildJsonObject {
            put("clientName", JsonPrimitive(client.clientName))
            put("clientVersion", JsonPrimitive(client.clientVersion))
            // An empty visitorData string is worse than none: the endpoint
            // rejects the whole request. Only send a real value.
            if (!visitorData.isNullOrBlank()) put("visitorData", JsonPrimitive(visitorData))
            put("hl", JsonPrimitive("en"))
            put("gl", JsonPrimitive("US"))
            client.extraContext.forEach { (key, value) -> put(key, JsonPrimitive(value)) }
        })
    })
}

private fun executeClientRequest(
    videoId: String,
    client: ClientSpec,
    visitorData: String?,
    authToken: String?,
): PlayerResponse? {
    return try {
        val payload = playerPayload(videoId, client, visitorData).toString()

        val conn = (URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("User-Agent", client.userAgent)
            client.clientHeaderName?.let { setRequestProperty("X-YouTube-Client-Name", it) }
            client.clientHeaderValue?.let { setRequestProperty("X-YouTube-Client-Version", it) }
            client.origin?.let { setRequestProperty("Origin", it) }
            if (!visitorData.isNullOrBlank()) {
                setRequestProperty("X-Goog-Visitor-Id", visitorData)
            }
            if (!authToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $authToken")
            }
            setRequestProperty(
                "X-Goog-FieldMask",
                "playabilityStatus.status,playerConfig.audioConfig,streamingData.adaptiveFormats,videoDetails.videoId"
            )
        }

        conn.outputStream.use { os ->
            os.write(payload.toByteArray(Charsets.UTF_8))
        }

        val code = conn.responseCode
        val responseText = if (code in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else {
            conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
        }

        println("[PlayerResolver] HTTP $code from ${client.label} for $videoId: ${responseText.take(120)}")
        json.decodeFromString<PlayerResponse>(responseText)
    } catch (e: Exception) {
        println("[PlayerResolver] Error fetching player for $videoId via ${client.label}: $e")
        null
    }
}

suspend fun Innertube.player(body: PlayerBody) = runCatchingNonCancellable {
    withContext(Dispatchers.IO) {
        val preferred = preferredClient
        val chain = buildList {
            if (preferred != null) add(preferred)
            anonymousClients.forEach { if (it != preferred) add(it) }
        }

        var visitorData = getOrFetchVisitorData()
        var lastResponse: PlayerResponse? = null
        var visitorDataRefreshed = false

        // 1. Anonymous chain: preferred client first, then the full list.
        for (client in chain) {
            var resp = executeClientRequest(body.videoId, client, visitorData, null)
            if (resp != null && resp.usable()) {
                preferredClient = client
                return@withContext resp
            }

            // A stale or missing visitor id surfaces as ERROR or
            // LOGIN_REQUIRED: refresh it once and retry the same client.
            if (!visitorDataRefreshed) {
                visitorDataRefreshed = true
                val refreshed = getOrFetchVisitorData(forceRefresh = true)
                if (!refreshed.isNullOrBlank() && refreshed != visitorData) {
                    visitorData = refreshed
                    resp = executeClientRequest(body.videoId, client, visitorData, null)
                    if (resp != null && resp.usable()) {
                        preferredClient = client
                        return@withContext resp
                    }
                }
            }
            lastResponse = resp ?: lastResponse
        }

        // 2. Signed-in fallback: retry with the account token when one is
        //    available. Guests (no provider configured) skip this entirely.
        val provider = Innertube.authTokenProvider
        if (provider != null) {
            val token = runCatching { provider() }.getOrNull()
            if (!token.isNullOrBlank()) {
                for (client in signedInClients) {
                    val resp = executeClientRequest(body.videoId, client, visitorData, token)
                    if (resp != null && resp.usable()) {
                        preferredClient = client
                        return@withContext resp
                    }
                    lastResponse = resp ?: lastResponse
                }
            }
        }

        // Return whatever response was obtained (or empty response with UNPLAYABLE)
        lastResponse ?: PlayerResponse(
            playabilityStatus = PlayerResponse.PlayabilityStatus(status = "UNPLAYABLE"),
            playerConfig = null,
            streamingData = null,
            videoDetails = PlayerResponse.VideoDetails(videoId = body.videoId)
        )
    }
}
