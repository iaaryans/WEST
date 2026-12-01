package it.vfsfitvnm.vimusic.listening.presentation

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import it.vfsfitvnm.vimusic.ui.styling.detailSurface
import it.vfsfitvnm.vimusic.ui.styling.dockSurface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import it.vfsfitvnm.innertube.Innertube
import it.vfsfitvnm.innertube.models.bodies.BrowseBody
import it.vfsfitvnm.innertube.requests.artistPage
import it.vfsfitvnm.innertube.requests.albumPage
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.listening.domain.ListeningPeriodType
import it.vfsfitvnm.vimusic.ui.performance.boundedArtworkRequest
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private val artworkPermits = Semaphore(3)
private val artworkCache = LruCache<String, String>(200)

@Composable
internal fun InsightArtwork(
    id: String?,
    saved: String?,
    name: String,
    modifier: Modifier = Modifier,
    artist: Boolean = false,
    song: Boolean = false
) {
    val (palette, type) = LocalAppearance.current
    val key = "${if (artist) "artist" else if (song) "song" else "album"}/$id"
    val initial = saved?.takeIf { it.isNotBlank() } ?: artworkCache.get(key)
    var url by remember(key, initial) { mutableStateOf(initial) }
    var failed by remember(key, initial) { mutableStateOf<String?>(null) }
    var attempted by remember(key, initial) { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(key, initial, failed) {
        if (song || attempted || id.isNullOrBlank() || (url != null && failed == null)) return@LaunchedEffect
        attempted = true
        try {
            val recovered = withContext(Dispatchers.IO) {
                artworkPermits.withPermit {
                    val cached = artworkCache.get(key)?.takeIf { it != failed }
                    cached ?: if (artist) {
                        Database.artist(id).first()?.thumbnailUrl?.takeIf { it.isNotBlank() && it != failed }
                            ?: Innertube.artistPage(BrowseBody(browseId = id))?.getOrNull()?.thumbnail?.url?.takeIf { it != failed }
                    } else {
                        Database.album(id).first()?.thumbnailUrl?.takeIf { it.isNotBlank() && it != failed }
                            ?: Innertube.albumPage(BrowseBody(browseId = id))?.getOrNull()?.thumbnail?.url?.takeIf { it != failed }
                            ?: Database.albumSongs(id).first().firstNotNullOfOrNull { it.thumbnailUrl?.takeIf { u -> u.isNotBlank() && u != failed } }
                    }
                }
            }
            if (!recovered.isNullOrBlank()) {
                artworkCache.put(key, recovered)
                url = recovered
            }
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { /* Offline or unavailable: retain the placeholder. */ }
    }
    Box(modifier.clip(if (artist) CircleShape else RoundedCornerShape(14.dp))
        .background(palette.background2), contentAlignment = Alignment.Center) {
        if (artist) BasicText(name.take(1).uppercase(), style = type.l.semiBold.copy(color = palette.accent))
        else Image(painterResource(if (song) R.drawable.musical_notes else R.drawable.disc),
            contentDescription = null, modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(palette.textSecondary))
        val current = url
        if (current != null && current != failed) {
            val request = remember(context, current) { boundedArtworkRequest(context, current, 512) }
            AsyncImage(model = request, contentDescription = name, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(), onError = { failed = current })
        }
    }
}

@Composable
internal fun InsightHeader(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    val (palette, type) = LocalAppearance.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            BasicText("YOUR LISTENING", style = type.xxs.semiBold.copy(color = palette.textSecondary))
            BasicText(title, style = type.xxl.semiBold.copy(color = palette.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
internal fun InsightSegments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val (palette, type) = LocalAppearance.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(palette.dockSurface)
        .border(1.dp, palette.text.copy(alpha = .10f), RoundedCornerShape(24.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                .background(if (active) palette.accent.copy(alpha = .24f) else androidx.compose.ui.graphics.Color.Transparent)
                .selectable(active, role = Role.Tab, onClick = { onSelect(index) }).heightIn(min = 44.dp).padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center) {
                BasicText(label, style = type.xxs.semiBold.copy(color = if (active) palette.text else palette.textSecondary),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun InsightRankingPeriod(period: ListeningPeriodType, select: (ListeningPeriodType) -> Unit) {
    val periods = listOf(ListeningPeriodType.Month, ListeningPeriodType.Year, ListeningPeriodType.AllTime)
    InsightSegments(listOf("Month", "Year", "All"), periods.indexOf(period), { select(periods[it]) },
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

@Composable
internal fun InsightFeatured(title: String, name: String, detail: String, id: String?, url: String?,
                             artist: Boolean = false, song: Boolean = false, onClick: () -> Unit) {
    val (palette, type) = LocalAppearance.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
        .clip(RoundedCornerShape(22.dp)).background(palette.detailSurface)
        .border(1.dp, palette.text.copy(alpha = .12f), RoundedCornerShape(22.dp))
        .clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText("#1", style = type.l.semiBold.copy(color = palette.accent))
            BasicText(title, Modifier.weight(1f).padding(start = 10.dp), style = type.xs.semiBold.copy(color = palette.textSecondary))
            if (song) Image(painterResource(R.drawable.play), "Play ranking",
                Modifier.size(20.dp), colorFilter = ColorFilter.tint(palette.text))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            InsightArtwork(id, url, name, Modifier.size(76.dp), artist, song)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(name, style = type.m.semiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(detail, style = type.xs.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun InsightLogo(modifier: Modifier = Modifier) {
    val palette = LocalAppearance.current.colorPalette
    Image(painterResource(if (palette.isDark) R.drawable.west_logo_wordmark_dark else R.drawable.west_logo_wordmark_light),
        contentDescription = "WEST", contentScale = ContentScale.Fit, modifier = modifier)
}
