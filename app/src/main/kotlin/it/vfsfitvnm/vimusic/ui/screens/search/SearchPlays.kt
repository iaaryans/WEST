package it.vfsfitvnm.vimusic.ui.screens.search

import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.media3.common.MediaItem
import it.vfsfitvnm.vimusic.models.Song
import it.vfsfitvnm.vimusic.utils.pauseSearchHistoryKey
import org.json.JSONArray
import kotlinx.coroutines.delay

internal object SearchPlays {
    const val KEY="search.plays.v2"
    private data class Play(val song:Song,val at:Long)
    private fun read(p:SharedPreferences,now:Long=System.currentTimeMillis()):List<Play> {
        val data=runCatching { JSONArray(p.getString(KEY,"[]") ?: "[]") }.getOrElse { JSONArray() }
        return (0 until data.length()).mapNotNull { i ->
            val r=data.optJSONArray(i) ?: return@mapNotNull null
            val at=r.optLong(5)
            if(SearchExpiry.remaining(at,now)==0L || r.optString(0).isBlank()) return@mapNotNull null
            Play(Song(r.optString(0),r.optString(1),r.optString(2),r.optString(3).ifBlank { null },
                r.optString(4).ifBlank { null }),at)
        }
    }
    private fun write(p:SharedPreferences,rows:List<Play>) {
        val data=JSONArray()
        rows.forEach { (s,at) -> data.put(JSONArray().put(s.id).put(s.title).put(s.artistsText.orEmpty())
            .put(s.durationText.orEmpty()).put(s.thumbnailUrl.orEmpty()).put(at)) }
        if(rows.isEmpty()) p.edit().remove(KEY).apply() else p.edit().putString(KEY,data.toString()).apply()
    }
    fun prune(p:SharedPreferences) {
        if(p.contains(KEY)) write(p,read(p))
    }
    fun record(p:SharedPreferences,item:MediaItem) {
        if(p.getBoolean(pauseSearchHistoryKey,false) || item.mediaId.isBlank()) return
        val m=item.mediaMetadata
        val song=Song(item.mediaId,m.title?.toString() ?: return,m.artist?.toString(),
            m.extras?.getString("durationText"),m.artworkUri?.toString())
        val now=System.currentTimeMillis()
        write(p,listOf(Play(song,now))+read(p,now).filterNot { it.song.id==song.id })
    }
    fun remove(p:SharedPreferences,id:String)=write(p,read(p).filterNot { it.song.id==id })
    @Composable fun rows(p:SharedPreferences,includePaused:Boolean=false):List<Song> {
        var entries by remember(p) { mutableStateOf(read(p)) }
        var paused by remember(p) { mutableStateOf(p.getBoolean(pauseSearchHistoryKey,false)) }
        DisposableEffect(p) {
            val observer=SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
                if(key==KEY || key==pauseSearchHistoryKey || key==null) {
                    paused=p.getBoolean(pauseSearchHistoryKey,false)
                    entries=read(p)
                }
            }
            p.registerOnSharedPreferenceChangeListener(observer)
            prune(p)
            entries=read(p)
            onDispose { p.unregisterOnSharedPreferenceChangeListener(observer) }
        }
        LaunchedEffect(entries) {
            val oldest=entries.minOfOrNull { it.at } ?: return@LaunchedEffect
            while(true) {
                val remaining=SearchExpiry.remaining(oldest,System.currentTimeMillis())
                if(remaining==0L) { prune(p); entries=read(p); break }
                delay(remaining.coerceAtMost(60000L))
            }
        }
        return if(paused && !includePaused) emptyList() else entries.map { it.song }
    }
}
