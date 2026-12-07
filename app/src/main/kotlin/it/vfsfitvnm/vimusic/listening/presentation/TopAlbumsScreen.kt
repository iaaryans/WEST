package it.vfsfitvnm.vimusic.listening.presentation

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import it.vfsfitvnm.vimusic.ui.components.themed.browsePageColor
import it.vfsfitvnm.vimusic.ui.styling.detailSurface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import it.vfsfitvnm.compose.persist.persistList
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.listening.data.ListeningStatsRepository
import it.vfsfitvnm.vimusic.listening.data.TopAlbumEntry
import it.vfsfitvnm.vimusic.listening.domain.ListeningPeriodType
import it.vfsfitvnm.vimusic.listening.domain.formatListeningDuration
import it.vfsfitvnm.vimusic.listening.domain.formatPlural
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.components.themed.HeaderIconButton
import it.vfsfitvnm.vimusic.ui.components.themed.ValueSelectorDialog
import it.vfsfitvnm.vimusic.ui.styling.Dimensions
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.px
import it.vfsfitvnm.vimusic.utils.medium
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import it.vfsfitvnm.vimusic.utils.thumbnail
import java.time.ZoneId

/**
 * Most played albums: artwork, artist, play count and listening time;
 * tapping an album opens its page.
 */
@ExperimentalFoundationApi
@ExperimentalAnimationApi
@Composable
fun TopAlbumsScreen(
    onAlbumClick: (String) -> Unit,
    categorySelector: (@Composable () -> Unit)? = null
) {
    val (colorPalette, typography, thumbnailShape) = LocalAppearance.current

    var periodType by rememberSaveable { mutableStateOf(ListeningPeriodType.AllTime) }

    var entries by persistList<TopAlbumEntry>("listening/topAlbums")

    val zone = ZoneId.systemDefault()

    LaunchedEffect(periodType) {
        ListeningStatsRepository.topAlbums(periodFor(periodType, zone), limit = 50).collect { entries = it }
    }


    LazyColumn(
        contentPadding = LocalPlayerAwareWindowInsets.current
            .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
            .asPaddingValues(),
        modifier = Modifier
            .background(browsePageColor(colorPalette.background0))
            .fillMaxSize()
    ) {
        item(key = "header", contentType = 0) {
            InsightHeader(if (categorySelector == null) "Top Albums" else "Top Charts") {
                }
        }

        if (categorySelector != null) item(key = "category-selector") { categorySelector() }

        item(key = "period") { InsightRankingPeriod(periodType) { periodType = it } }

        if (entries.isEmpty()) {
            item(key = "empty", contentType = 1) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    EmptyState(
                        title = "No albums yet",
                        text = "Albums appear here once their songs are counted as played."
                    )
                }
            }
        } else {
            items(entries.chunked(2), key = { it.first().albumId }) { pair ->
                val start = entries.indexOf(pair.first())
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEachIndexed { offset, entry ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .background(colorPalette.detailSurface).clickable { onAlbumClick(entry.albumId) }.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InsightArtwork(entry.albumId, entry.thumbnailUrl, entry.title ?: entry.albumId,
                                Modifier.fillMaxWidth().aspectRatio(1f))
                            BasicText("${start + offset + 1} · ${entry.title ?: entry.albumId}",
                                style = typography.xs.semiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            BasicText(entry.artistsText.orEmpty(), style = typography.xxs.secondary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            BasicText(formatPlural(entry.playCount, "play") + " · " + formatListeningDuration(entry.totalPlayedMs),
                                style = typography.xxs.secondary, maxLines = 2)
                        }
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}
