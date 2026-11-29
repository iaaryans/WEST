package it.vfsfitvnm.vimusic.ui.performance

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import coil.imageLoader
import it.vfsfitvnm.innertube.Innertube
import it.vfsfitvnm.innertube.models.bodies.SearchBody
import it.vfsfitvnm.innertube.requests.MoodExploreCategory
import it.vfsfitvnm.innertube.requests.MoodExploreShelf
import it.vfsfitvnm.innertube.requests.moodExploreCategories
import it.vfsfitvnm.innertube.requests.moodExploreShelves
import it.vfsfitvnm.innertube.requests.searchPage
import it.vfsfitvnm.innertube.utils.from
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

internal object MusicBrowseCache {
    private const val TEN_MINUTES = 10L * 60 * 1000
    private const val FIVE_MINUTES = 5L * 60 * 1000
    private const val RETRY_AFTER = 30_000L
    private val categories = TimedLruCache<String, List<MoodExploreCategory>>(2)
    private val shelves = TimedLruCache<String, List<MoodExploreShelf>>(48)
    private val songs = TimedLruCache<String, List<Innertube.SongItem>>(45)
    private val requestLocks = Array(64) { Mutex() }
    private val artworkRequests = Semaphore(4)
    private val artworkLocks = Array(32) { Mutex() }
    private val artworks = TimedLruCache<String, String>(200)
    private val warmLock = Mutex()
    private var warmed = false
    @Volatile private var disk: SharedPreferences? = null
    @Volatile private var diskCategories: List<MoodExploreCategory> = emptyList()

    fun initialize(context: Context) {
        disk = context.applicationContext.getSharedPreferences("west_mood_artwork_v1", Context.MODE_PRIVATE)
        diskCategories = runCatching {
            val array = JSONArray(disk?.getString("catalog", "[]") ?: "[]")
            (0 until minOf(array.length(), 200)).map { i ->
                val item = array.getJSONObject(i)
                MoodExploreCategory(item.getString("title"), item.getString("browse"),
                    if (item.isNull("params")) null else item.getString("params"),
                    if (item.isNull("stripe")) null else item.getLong("stripe"),
                    if (item.isNull("image")) null else item.getString("image"))
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCatalog(value: List<MoodExploreCategory>) {
        diskCategories = value
        val json = JSONArray()
        value.take(200).forEach { item ->
            json.put(JSONObject().apply {
                put("title", item.title); put("browse", item.browseId)
                put("params", item.params ?: JSONObject.NULL)
                put("stripe", item.stripeColor ?: JSONObject.NULL)
                put("image", item.imageUrl ?: JSONObject.NULL)
            })
        }
        disk?.edit()?.putString("catalog", json.toString())?.apply()
    }

    @Synchronized private fun saveArtwork(key: String, value: String) {
        val prefs = disk ?: return
        val entries = prefs.all.keys.filter { it.startsWith("artwork/") && it != key }
        val editor = prefs.edit()
        if (entries.size >= 240) entries.take(entries.size - 239).forEach { editor.remove(it) }
        editor.putString(key, value).apply()
    }
    private fun artworkKey(category: MoodExploreCategory) =
        "artwork/${category.browseId}/${category.params.orEmpty()}"

    fun peekExploreCategories(): List<MoodExploreCategory>? = categories.get("explore/all") ?: diskCategories.takeIf { it.isNotEmpty() }
    fun peekCategoryArtwork(category: MoodExploreCategory): String? =
        category.imageUrl ?: artworks.get(artworkKey(category)) ?: disk?.getString(artworkKey(category), null)

    fun invalidateAll() {
        categories.clear()
        shelves.clear()
        songs.clear()
        artworks.clear()
        diskCategories = emptyList()
        disk?.edit()?.clear()?.apply()
    }

    private suspend fun <V : Any> cached(
        key: String,
        cache: TimedLruCache<String, V>,
        force: Boolean = false,
        loader: suspend () -> V,
        isValid: (V) -> Boolean = { true }
    ): V {
        if (!force) cache.get(key)?.let { return it }
        val mutex = requestLocks[(key.hashCode() and Int.MAX_VALUE) % requestLocks.size]
        return mutex.withLock {
            if (!force) cache.get(key)?.let { return@withLock it }
            val value = loader()
            cache.put(key, value, if (isValid(value)) TEN_MINUTES else RETRY_AFTER)
            value
        }
    }

    suspend fun exploreCategories(force: Boolean = false): List<MoodExploreCategory> =
        cached("explore/all", categories, force, {
            Innertube.moodExploreCategories().getOrNull().orEmpty().also { if (it.isNotEmpty()) saveCatalog(it) }
        }, { it.isNotEmpty() })

    suspend fun categoryShelves(category: MoodExploreCategory, force: Boolean = false): List<MoodExploreShelf> {
        if (category.browseId.isBlank()) return emptyList()
        val key = "shelves/${category.browseId}/${category.params.orEmpty()}"
        return cached(key, shelves, force, {
            Innertube.moodExploreShelves(category).getOrNull().orEmpty()
        }, { it.isNotEmpty() })
    }

    suspend fun categoryArtwork(category: MoodExploreCategory): String? {
        peekCategoryArtwork(category)?.let { return it }
        if (category.browseId.isBlank()) return null
        val key = artworkKey(category)
        val lock = artworkLocks[(key.hashCode() and Int.MAX_VALUE) % artworkLocks.size]
        return lock.withLock {
            peekCategoryArtwork(category)?.let { return@withLock it }
            artworkRequests.withPermit {
                val image = categoryShelves(category).asSequence()
                    .flatMap { it.playlists.asSequence() }
                    .mapNotNull { it.imageUrl }.firstOrNull()
                if (!image.isNullOrBlank()) {
                    artworks.put(key, image, 24L * 60 * 60 * 1000)
                    saveArtwork(key, image)
                }
                image
            }
        }
    }

    /** Warm only a small first-page batch; normal visible requests retain priority. */
    suspend fun warmMoodspace(context: Context, preferredMoods: List<String> = emptyList()) = warmLock.withLock {
        if (warmed) return@withLock
        val catalog = peekExploreCategories() ?: exploreCategories()
        if (catalog.isEmpty()) return@withLock
        val preferred = preferredMoods.map { it.lowercase() }.toSet()
        val first = catalog.sortedByDescending { it.title.lowercase() in preferred }.take(8)
        first.chunked(2).forEach { batch ->
            supervisorScope {
                batch.map { category -> async {
                    val url = categoryArtwork(category)
                    if (url != null) context.imageLoader.execute(boundedArtworkRequest(context, url, 320))
                } }.awaitAll()
            }
        }
        warmed = true
    }

    suspend fun songs(query: String, force: Boolean = false): List<Innertube.SongItem> = cached(
        "songs/$query", songs, force = force, loader = {
            Innertube.searchPage(
                SearchBody(query = query, params = Innertube.SearchFilter.Song.value),
                Innertube.SongItem.Companion::from
            )?.getOrNull()?.items.orEmpty()
                .filter { it.info?.endpoint?.videoId != null }
                .distinctBy { it.key }
                .take(36)
        }, isValid = { it.isNotEmpty() })
}
