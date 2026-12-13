package it.vfsfitvnm.vimusic.ui.screens.home

import it.vfsfitvnm.vimusic.ui.components.themed.browsePageColor

import it.vfsfitvnm.vimusic.ui.styling.glassSurface

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import it.vfsfitvnm.vimusic.WestSync
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.window.Popup
import it.vfsfitvnm.vimusic.updater.AppUpdateManager
import it.vfsfitvnm.vimusic.updater.UpdateUiState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import it.vfsfitvnm.vimusic.ui.screens.settings.westSyncNotice
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import it.vfsfitvnm.vimusic.westWaveform
import it.vfsfitvnm.vimusic.ui.components.themed.LocalReducedMotion
import it.vfsfitvnm.vimusic.Season

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import it.vfsfitvnm.vimusic.utils.preferences
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import it.vfsfitvnm.compose.persist.persist
import it.vfsfitvnm.innertube.Innertube
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.LocalPlayerServiceBinder
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.models.Song
import it.vfsfitvnm.vimusic.ui.components.LocalMenuState
import it.vfsfitvnm.vimusic.ui.performance.SmoothArtwork
import it.vfsfitvnm.vimusic.ui.performance.HomeRelatedFeedCache
import it.vfsfitvnm.vimusic.ui.performance.rememberPressMotion
import it.vfsfitvnm.vimusic.ui.components.themed.HeaderIconButton
import it.vfsfitvnm.vimusic.ui.components.themed.IconButton
import it.vfsfitvnm.vimusic.ui.components.themed.NonQueuedMediaItemMenu
import it.vfsfitvnm.vimusic.ui.items.AlbumItem
import it.vfsfitvnm.vimusic.ui.items.ArtistItem
import it.vfsfitvnm.vimusic.ui.items.PlaylistItem
import it.vfsfitvnm.vimusic.ui.items.SongItemPlaceholder
import it.vfsfitvnm.vimusic.ui.styling.Dimensions
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.px
import it.vfsfitvnm.vimusic.utils.DisposableListener
import it.vfsfitvnm.vimusic.utils.asMediaItem
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import it.vfsfitvnm.vimusic.utils.shouldBePlaying
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WEST's Listen Now home, adapted to the BitChord Home layout from the supplied source:
 * portrait Top Picks, four-track Recents pages and artwork-led horizontal shelves.
 * WEST owns its typography, music providers, Smart Queue and Intelligence signals.
 * No Moodspace promotion or shortcut is placed on Home; it has its own nav tab.
 * See HOME-EXPLORE-ATTRIBUTION.txt for source and GPL-3.0 attribution.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
@Composable
fun QuickPicks(
    onMix: () -> Unit,
    onFind: () -> Unit,
    onImport: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onInsights: () -> Unit,
    onSettings: () -> Unit,
    onOffline: () -> Unit,
    onAppearance: () -> Unit = onSettings,
    onAbout: () -> Unit = onSettings,
    onEnergy: () -> Unit = onFind,
    onOpenPlayer: () -> Unit = {},
) {
    val (palette, typography) = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current
    val menuState = LocalMenuState.current
    DisposableEffect(Unit) {
        Season.home=true
        onDispose { Season.home=false }
    }
    val signedIn = WestSync.connected
    val profileContext = LocalContext.current
    val account = if (signedIn) com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(profileContext) else null
    val listener = profileContext.preferences.getString("west.name",null)?.trim().orEmpty()
        .ifBlank { account?.givenName.orEmpty() }
    val stationTitle = if (listener.isBlank()) "Your Station" else "$listener’s Station"
    val winterDay=Season.day
    val artworkContext = LocalContext.current.applicationContext
    LaunchedEffect(artworkContext) {
        kotlinx.coroutines.delay(1500)
        try {
            it.vfsfitvnm.vimusic.ui.performance.MusicBrowseCache.warmMoodspace(artworkContext)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Prefetch is optional; normal Moodspace loading remains available.
        }
    }

    var trending by persist<Song?>("home/trending")
    var relatedPageResult by persist<Result<Innertube.RelatedPage?>?>("home/relatedPageResult")
    val listState = rememberLazyListState()
    val store = remember(listState) { HomeFeedStore(snapshotFlow { listState.isScrollInProgress }) }
    val discoveryPrefs = rememberHomeDiscoveryPreferences(LocalContext.current.preferences)
    val tasteFeed = rememberTasteDiscoveryFeed(store, discoveryPrefs.enabled)
    val intelligenceFeed = rememberIntelligenceFeed(store)
    val freshFeed = rememberFreshDiscoveryFeed(store, discoveryPrefs)
    var recent by persist("home/fluid/recents", emptyList<Song>())
    LaunchedEffect(store) {
        Database.recentlyPlayed().distinctUntilChanged().collectLatest { songs ->
            store.awaitIdle()
            recent = songs
        }
    }
    val hasLibrary by remember { Database.hasLibraryContent() }.collectAsState(initial = null)
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(retry, store) {
        var forceRefresh = retry > 0
        Database.trending().distinctUntilChangedBy { it?.id }.collectLatest { song ->
            val seed = song?.id ?: "J7p4bzqLvCw"
            val changed = trending?.id != song?.id
            store.awaitIdle()
            trending = song
            val warm = HomeRelatedFeedCache.peek(seed)
            if (warm != null && !forceRefresh) relatedPageResult = warm
            // Keep the last displayed feed while its new recommendations load.
            if (changed || warm == null || forceRefresh || relatedPageResult == null) {
                val next = withContext(Dispatchers.Default) { HomeRelatedFeedCache.load(seed, force = forceRefresh) }
                store.awaitIdle()
                relatedPageResult = next
            }
            forceRefresh = false
        }
    }

    val related = relatedPageResult?.getOrNull()
    val originalSongs = remember(related) {
        HomeShelfPolicy.unique(related?.songs.orEmpty().filter {
            it.info?.endpoint?.videoId != null
        }) { it.key }
    }
    val winterMoods = remember(winterDay) { WinterFeed.moods(winterDay) }
    val daily = it.vfsfitvnm.vimusic.WinterCycle.mix(winterDay)
    var winterSongs by remember(daily) { mutableStateOf(emptyList<Innertube.SongItem>()) }
    LaunchedEffect(daily,store) {
        val query = daily?.second ?: return@LaunchedEffect
        store.awaitIdle()
        try {
            winterSongs = it.vfsfitvnm.vimusic.ui.performance.MusicBrowseCache.songs(query)
        } catch (cancel:kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_:Exception) { winterSongs = emptyList() }
    }
    val fresh = freshFeed.value
    val taste = tasteFeed.value
    val seasonal = remember(winterSongs, originalSongs, fresh.songs, taste.songs, discoveryPrefs.muted, recent, trending) {
        val seen = (originalSongs + fresh.songs + taste.songs).mapTo(hashSetOf()) { it.key }
        seen.addAll(discoveryPrefs.muted)
        recent.forEach { seen.add(it.id) }
        trending?.let { seen.add(it.id) }
        winterSongs.filter { it.key.isNotBlank() && seen.add(it.key) }.take(10)
    }
    val relatedSongs = remember(originalSongs,seasonal) {
        WinterFeed.mix(originalSongs,seasonal.drop(1).filterIndexed { i,_ -> i%3==0 },1)
    }
    val mixedFresh = remember(fresh,seasonal) {
        fresh.copy(songs=WinterFeed.mix(fresh.songs,seasonal.drop(1).filterIndexed { i,_ -> i%3==1 },2))
    }
    val mixedTaste = remember(taste,seasonal) {
        if(taste.songs.isEmpty()) taste else taste.copy(songs=WinterFeed.mix(taste.songs,seasonal.drop(1).filterIndexed { i,_ -> i%3==2 },1))
    }
    val relatedAlbums = remember(related) { HomeShelfPolicy.unique(
        related?.albums.orEmpty().filter { it.info?.endpoint?.browseId != null }
    ) { it.key } }
    val relatedArtists = remember(related) { HomeShelfPolicy.unique(
        related?.artists.orEmpty().filter { it.info?.endpoint?.browseId != null }
    ) { it.key } }
    val relatedPlaylists = remember(related) { HomeShelfPolicy.unique(
        related?.playlists.orEmpty().filter { it.info?.endpoint?.browseId != null }
    ) { it.key } }
    val recents = remember(recent) { HomeShelfPolicy.unique(recent) { it.id }.take(32) }
    val recentPages = remember(recents) { HomeShelfPolicy.pages(recents) }
    val quickRows = remember(relatedSongs, trending) {
        (listOfNotNull(trending?.let { HomePickRow.Local(it) }) +
            relatedSongs.map { HomePickRow.Online(it) }).let {
            HomeShelfPolicy.unique(it) { row -> row.id }
        }
    }
    val quickPages = remember(quickRows) { HomeShelfPolicy.pages(quickRows) }
    val quickMedia = remember(relatedSongs, trending) {
        (listOfNotNull(trending?.asMediaItem) + relatedSongs.map { it.asMediaItem })
            .distinctBy { it.mediaId }
    }
    val songArt = Dimensions.thumbnails.song
    val coverDp = 148.dp
    val coverPx = coverDp.px
    val artistDp = 116.dp
    val artistPx = artistDp.px
    val insets = LocalPlayerAwareWindowInsets.current.asPaddingValues()

    // Every playable Home shelf goes through WEST Hybrid Smart Queue, not single-track forcePlay.
    fun playLocal(song: Song, context: List<Song>) {
        binder?.playSmartQueue(song.asMediaItem, context.map(Song::asMediaItem))
    }
    fun playOnline(song: Innertube.SongItem) {
        binder?.playSmartQueue(song.asMediaItem, relatedSongs.map { it.asMediaItem })
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageWidth = minOf(maxWidth * 0.88f, 440.dp)
        val cardWidth = minOf(maxWidth * 0.60f, 280.dp)
        CompositionLocalProvider(LocalHomeFeedStore provides store,
            LocalHomeSinglePageFits provides (pageWidth + 32.dp <= maxWidth)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().background(browsePageColor(palette.background0)),
            contentPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                bottom = insets.calculateBottomPadding() + 20.dp
            )
        ) {
            item(key = "west-wordmark", contentType = "header") {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        // Compact, tightly cropped theme-aware wordmark. Both variants
                        // retain WEST's red wave, with no extra tagline on Home.
                        Column(modifier = Modifier.weight(1f)) {
                            HomeWordmark(palette.isDark, binder?.player)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WestHomeActions(onSettings, onInsights)
                        }
                    }
                }
            }

            // The lead shelf uses 3:4 portrait cards with artwork and overlaid labels.
            // Its recommendations come from WEST playback, rather than fake hardcoded songs.
            item(key = "top-picks-title", contentType = "shelf-title") {
                HomeShelfTitle("Top Picks for You")
            }
            item(key = "top-picks", contentType = "portrait-shelf") {
                Column(Modifier.fillMaxWidth()) {
                    HomeHorizontalRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        relatedAlbums.firstOrNull()?.let { album ->
                            item(key = "lead-album/${album.key}", contentType = "portrait-card") {
                                PortraitPickCard("", album.info?.name.orEmpty(),
                                    album.authors?.joinToString(", ") { it.name.orEmpty() }.orEmpty(),
                                    album.thumbnail?.url, Color(0xFF69533A), cardWidth,
                                    onClick = { onAlbumClick(album.key) })
                            }
                        }
                        seasonal.firstOrNull()?.let { track ->
                            item(key="seasonal/"+track.key,contentType="portrait-card") {
                                PortraitPickCard("Daily surprise  ·  "+daily?.first,track.info?.name.orEmpty(),
                                    track.authors?.joinToString(", ") { it.name.orEmpty() }.orEmpty(),
                                    track.thumbnail?.url, Color(winterMoods.first().color),cardWidth,
                                    onClick = { binder?.playSmartQueue(track.asMediaItem,seasonal.map { it.asMediaItem }) })
                            }
                        }
                        item(key = "station", contentType = "portrait-card") {
                            PortraitPickCard("Made for you", stationTitle, "",
                                null, Color(0xFFE52D63), cardWidth, graphic = "station",
                                onClick = {
                                    val seed = recents.firstOrNull() ?: trending
                                    if (seed != null) playLocal(seed, recents.ifEmpty { listOf(seed) })
                                    else relatedSongs.firstOrNull()?.let(::playOnline) ?: onFind()
                                })
                        }
                        relatedArtists.firstOrNull()?.let { artist ->
                            item(key = "featured-artist/${artist.key}", contentType = "portrait-card") {
                                PortraitPickCard("", artist.info?.name.orEmpty(),
                                    artist.subscribersCountText.orEmpty(), artist.thumbnail?.url,
                                    Color(0xFF47434F), cardWidth, onClick = { onArtistClick(artist.key) })
                            }
                        }
                        item(key = "discovery", contentType = "portrait-card") {
                            PortraitPickCard("Made for you", "Discovery Station", "",
                                null, Color(0xFF3730A3), cardWidth, graphic = "discovery",
                                onClick = { relatedSongs.firstOrNull()?.let(::playOnline) ?: onFind() })
                        }
                        item(key = "energy", contentType = "portrait-card") {
                            PortraitPickCard("", "Energy", "",
                                null, Color(0xFF189F42), cardWidth, graphic = "energy", onClick = onEnergy)
                        }
                        relatedAlbums.drop(1).take(2).forEach { album ->
                            item(key = "album/${album.key}", contentType = "portrait-card") {
                                PortraitPickCard("", album.info?.name.orEmpty(),
                                    album.authors?.joinToString(", ") { it.name.orEmpty() }.orEmpty(),
                                    album.thumbnail?.url, Color(0xFF45573A), cardWidth,
                                    onClick = { onAlbumClick(album.key) })
                            }
                        }
                        relatedPlaylists.take(2).forEach { playlist ->
                            item(key = "playlist/${playlist.key}", contentType = "portrait-card") {
                                PortraitPickCard(
                                    eyebrow = "",
                                    title = playlist.info?.name.orEmpty(),
                                    subtitle = playlist.channel?.name.orEmpty(),
                                    artworkUrl = playlist.thumbnail?.url,
                                    color = Color(0xFF634335), width = cardWidth,
                                    onClick = { onPlaylistClick(playlist.key) }
                                )
                            }
                        }
                    }
                }
            }

            if (recents.isNotEmpty()) {
                item(key = "recents-title", contentType = "shelf-title") {
                    HomeShelfTitle(HomeShelfPolicy.RECENTS)
                }
                item(key = "recents", contentType = "song-shelf") { HomeRecentShelf(recents, recentPages, pageWidth) }
            }
            // Subscribes to player events only when its own LazyColumn item is visible.
            // A song/position change no longer recomposes every top-pick and discovery shelf.
            item(key = "continue-listening", contentType = "playing-shelf") { HomeNowPlayingShelf(onOpenPlayer) }

            item(key = "taste-discovery", contentType = "song-shelf") { TasteDiscoverySection(mixedTaste, pageWidth) }
            item(key = "local-intelligence", contentType = "intelligence-shelf") {
                IntelligenceSection(intelligenceFeed.value, pageWidth, rediscover = false)
            }
            item(key = "forgotten-gems", contentType = "intelligence-shelf") {
                IntelligenceSection(intelligenceFeed.value, pageWidth, rediscover = true)
            }
            item(key = "fresh-discoveries", contentType = "song-shelf") { HomeFreshDiscoveries(mixedFresh, pageWidth) }

            item(key = "quick-picks-title", contentType = "shelf-title") {
                HomeShelfTitle(HomeShelfPolicy.QUICK_PICKS)
            }
            item(key = "quick-picks", contentType = "song-shelf") {
                if (relatedSongs.isNotEmpty() || trending != null) {
                    HomeSongPages(quickPages, pageWidth, { it.id }) { row ->
                        when (row) {
                            is HomePickRow.Local -> HomeSongRow(row.song, songArt,
                                modifier = Modifier.combinedClickable(
                                    onClick = { binder?.playSmartQueue(row.song.asMediaItem, quickMedia) },
                                    onLongClick = {
                                        menuState.display {
                                            NonQueuedMediaItemMenu(onDismiss = menuState::hide,
                                                mediaItem = row.song.asMediaItem)
                                        }
                                    }))
                            is HomePickRow.Online -> HomeSongRow(row.song, songArt,
                                modifier = Modifier.combinedClickable(
                                    onClick = { binder?.playSmartQueue(row.song.asMediaItem, quickMedia) },
                                    onLongClick = {
                                        menuState.display {
                                            NonQueuedMediaItemMenu(onDismiss = menuState::hide,
                                                mediaItem = row.song.asMediaItem)
                                        }
                                    }))
                        }
                    }
                } else if (relatedPageResult == null) {
                    // Static placeholders do not run a full-screen shimmer animation
                    // while the nested Home feed is scrolling.
                    Column {
                        repeat(4) { SongItemPlaceholder(thumbnailSizeDp = songArt) }
                    }
                } else {
                    BasicText("Recommendations are unavailable right now.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = typography.xs.secondary)
                    Row { ActionLabel("Retry") { relatedPageResult = null; retry++ }; ActionLabel("Offline music", onOffline) }
                }
            }

            relatedAlbums.takeIf { it.isNotEmpty() }?.let { albums ->
                item(key = "albums-title", contentType = "shelf-title") { HomeShelfTitle("Related Albums") }
                item(key = "albums", contentType = "album-shelf") {
                    HomeHorizontalRow(horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp)) {
                        items(albums, key = { it.key }, contentType = { "albums-card" }) { album ->
                            AlbumItem(album, coverPx, coverDp, alternative = true, boundedArtwork = true,
                                modifier = Modifier.clickable { onAlbumClick(album.key) })
                        }
                    }
                }
            }
            relatedArtists.takeIf { it.isNotEmpty() }?.let { artists ->
                item(key = "artists-title", contentType = "shelf-title") { HomeShelfTitle("Similar Artists") }
                item(key = "artists", contentType = "artist-shelf") {
                    HomeHorizontalRow(horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp)) {
                        items(artists, key = { it.key }, contentType = { "artists-card" }) { artist ->
                            ArtistItem(artist, artistPx, artistDp, alternative = true, boundedArtwork = true,
                                modifier = Modifier.clickable { onArtistClick(artist.key) })
                        }
                    }
                }
            }
            relatedPlaylists.takeIf { it.isNotEmpty() }?.let { playlists ->
                item(key = "playlists-title", contentType = "shelf-title") { HomeShelfTitle("Recommended Playlists") }
                item(key = "playlists", contentType = "playlist-shelf") {
                    HomeHorizontalRow(horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp)) {
                        items(playlists, key = { it.key }, contentType = { "playlists-card" }) { playlist ->
                            PlaylistItem(playlist, coverPx, coverDp, alternative = true, boundedArtwork = true,
                                modifier = Modifier.clickable { onPlaylistClick(playlist.key) })
                        }
                    }
                }
            }

        }
        }
    }
}

private sealed class HomePickRow(val id: String) {
    class Local(val song: Song) : HomePickRow(song.id)
    class Online(val song: Innertube.SongItem) : HomePickRow(song.info?.endpoint?.videoId.orEmpty())
}

@Composable
internal fun HomeShelfTitle(title: String, subtitle: String? = null) {
    val (_, typography) = LocalAppearance.current
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp)) {
        BasicText(title, style = typography.l.semiBold, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        if (!subtitle.isNullOrBlank()) {
            BasicText(subtitle, style = typography.xs.secondary,
                modifier = Modifier.padding(top = 3.dp), maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Portrait sleeve, 3:4 aspect, with cover art and a legible bottom gradient. */
@Composable
private fun PortraitPickCard(
    eyebrow: String,
    title: String,
    subtitle: String,
    artworkUrl: String?,
    color: Color,
    width: Dp,
    graphic: String? = null,
    onClick: () -> Unit,
) {
    val (_, typography) = LocalAppearance.current
    val (pressSource, pressModifier) = rememberPressMotion()
    val gradient = remember<Brush> { Brush.verticalGradient(listOf(
        Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .82f)
    )) }
    Box(Modifier.width(width).then(pressModifier).aspectRatio(3f / 4f)
        .clip(RoundedCornerShape(13.dp)).background(color)
        .clickable(interactionSource = pressSource, indication = null, onClick = onClick)) {
        if (graphic != null) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (graphic == "energy") {
                    val bolt = Path().apply {
                        moveTo(w * .58f, h * .14f)
                        lineTo(w * .23f, h * .43f)
                        lineTo(w * .48f, h * .43f)
                        lineTo(w * .27f, h * .66f)
                        lineTo(w * .80f, h * .33f)
                        lineTo(w * .53f, h * .33f)
                        close()
                    }
                    drawPath(bolt, Color.White.copy(alpha = .8f), style = Stroke(width = 2.dp.toPx()))
                } else {
                    val colors = if (graphic == "station") listOf(
                        Color(0xFFFF9B60), Color(0xFFFF647A), Color(0xFFF13D8B), Color(0xFFDB2672)
                    ) else listOf(
                        Color(0xFF6BC8BD), Color(0xFF4598C9), Color(0xFF575BC1), Color(0xFF452C99)
                    )
                    colors.forEachIndexed { index, tint ->
                        val reach = (1f - index * .22f) * w
                        drawPath(Path().apply {
                            moveTo(0f, -h * .12f)
                            lineTo(reach, h * .43f)
                            lineTo(0f, h * 1.05f)
                            close()
                        }, tint.copy(alpha = .88f))
                    }
                }
            }
            Image(painterResource(R.drawable.west_logo_wordmark_dark), contentDescription = null,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).width(38.dp).height(18.dp),
                contentScale = ContentScale.Fit)
        } else if (!artworkUrl.isNullOrBlank()) {
            SmoothArtwork(url = artworkUrl, targetPixels = 480, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(gradient))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            if (eyebrow.isNotBlank()) BasicText(eyebrow, style = typography.xxs.copy(color = Color.White.copy(alpha = .78f)),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(title, style = typography.l.semiBold.copy(color = Color.White),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) BasicText(subtitle, modifier = Modifier.padding(top = 2.dp),
                style = typography.xs.copy(color = Color.White.copy(alpha = .83f)),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Isolated player-event consumer: does not invalidate the entire Home LazyColumn. */
@Composable
private fun HomeRecentShelf(recents: List<Song>, pages: List<List<Song>>, width: Dp) {
    val (palette, _) = LocalAppearance.current
    val player = LocalPlayerServiceBinder.current?.player
    val binder = LocalPlayerServiceBinder.current
    var playingId by remember(player) { mutableStateOf(player?.currentMediaItem?.mediaId) }
    var playing by remember(player) { mutableStateOf(player?.shouldBePlaying == true) }
    player?.DisposableListener {
        object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                // Distinct UI states: unrelated buffer/position events do not recompose the shelf.
                val id = player.currentMediaItem?.mediaId
                val active = player.shouldBePlaying
                if (playingId != id) playingId = id
                if (playing != active) playing = active
            }
        }
    }
    val art = 44.dp
    val queue = remember<List<androidx.media3.common.MediaItem>>(recents) { recents.map(Song::asMediaItem) }
    HomeSongPages(pages, width, { it.id }) { song ->
        HomeSongRow(song = song, thumbnailSize = art,
            modifier = Modifier.clickable { binder?.playSmartQueue(song.asMediaItem, queue) },
            trailingContent = if (playingId == song.id && playing) ({
                Image(painter = painterResource(R.drawable.musical_notes),
                    contentDescription = "Playing", modifier = Modifier.size(18.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(palette.accent))
            }) else null)
    }
}

/** Only this item reads the player state; the rest of Home stays compose-skippable. */
@Composable
private fun HomeNowPlayingShelf(onOpenPlayer: () -> Unit) {
    val (palette, _) = LocalAppearance.current
    val player = LocalPlayerServiceBinder.current?.player ?: return
    var current by remember(player) { mutableStateOf(player.currentMediaItem) }
    var playing by remember(player) { mutableStateOf(player.shouldBePlaying) }
    player.DisposableListener {
        object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                val newItem = player.currentMediaItem
                val newPlaying = player.shouldBePlaying
                if (current != newItem) current = newItem
                if (playing != newPlaying) playing = newPlaying
            }
        }
    }
    val item = current ?: return
    val art = Dimensions.thumbnails.song
    HomeShelfTitle(if (playing) "Now Playing" else "Continue Listening")
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(palette.glassSurface),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Open Now Playing", onClick = onOpenPlayer)) {
            HomeSongRow(item, art)
        }
        IconButton(
            icon = if (playing) R.drawable.pause else R.drawable.play,
            color = palette.text,
            description = if (playing) "Pause" else "Play",
            modifier = Modifier.padding(12.dp).size(24.dp),
            onClick = {
                if (playing) player.pause() else player.run {
                    if (playbackState == Player.STATE_ENDED) seekToDefaultPosition()
                    if (playbackState == Player.STATE_IDLE) prepare()
                    play()
                }
            }
        )
    }
}

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun WestHomeActions(onSettings: () -> Unit, onInsights: () -> Unit) {
    val (palette, type) = LocalAppearance.current
    val state by AppUpdateManager.state.collectAsState()
    val release by AppUpdateManager.availableRelease.collectAsState()
    if (release != null || state is UpdateUiState.Downloading || state is UpdateUiState.ReadyToInstall) {
        val progress = state as? UpdateUiState.Downloading
        if (progress != null) {
            Box(Modifier.size(48.dp).clickable { AppUpdateManager.showPending() }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(32.dp)) {
                    val stroke = Stroke(width = 2.dp.toPx())
                    drawCircle(color = palette.text.copy(alpha = .15f), radius = size.minDimension / 2f - stroke.width / 2f, style = stroke)
                    drawArc(color = palette.accent, startAngle = -90f,
                        sweepAngle = 360f * progress.progressPercent.coerceIn(0, 100) / 100f,
                        useCenter = false, topLeft = androidx.compose.ui.geometry.Offset(stroke.width / 2f, stroke.width / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke.width, size.height - stroke.width),
                        style = stroke)
                }
                BasicText("${progress.progressPercent}%", style = type.xxs)
            }
        } else IconButton(onClick = { AppUpdateManager.showPending() },
            icon = R.drawable.download, color = palette.accent,
            modifier = Modifier.padding(12.dp).size(22.dp),
            description = if (state is UpdateUiState.ReadyToInstall) "Install update" else "Download update")
    }
    val context = LocalContext.current
    val connected = WestSync.connected
    val profile = if (connected) com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(context) else null
    val name = context.preferences.getString("west.name",null).orEmpty()
        .ifBlank { profile?.displayName ?: "Guest" }
    val login = it.vfsfitvnm.vimusic.ui.screens.settings.rememberWestLogin()
    var open by remember { mutableStateOf(false) }
    Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
        .background(palette.text.copy(alpha=.12f)).clickable(onClickLabel="Open profile") { open=true },
        contentAlignment=Alignment.Center) {
        BasicText(name.take(1).uppercase(),style=type.s.semiBold)
        if (profile?.photoUrl != null) coil.compose.AsyncImage(model=profile.photoUrl,
            contentDescription="Profile", contentScale=ContentScale.Crop,
            modifier=Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape))
    }
    if (open) androidx.compose.ui.window.Dialog(
        onDismissRequest = { open = false },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val panelShape = RoundedCornerShape(24.dp)
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().clickable(onClickLabel = "Close account menu") { open = false })
            Column(Modifier.align(Alignment.TopCenter).padding(top = 25.dp, start = 18.dp, end = 18.dp)
                .widthIn(max = 420.dp).fillMaxWidth().clip(panelShape)
                .background(Brush.verticalGradient(listOf(palette.background1, palette.background2)))
                .border(1.dp, palette.text.copy(alpha = .12f), panelShape).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp)) {
                BasicText("Your account", style = type.l.semiBold, modifier = Modifier.padding(bottom = 8.dp))
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(38.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(palette.accent.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                        BasicText(name.take(1).uppercase(), style = type.s.semiBold)
                        profile?.photoUrl?.let { photo ->
                            coil.compose.AsyncImage(model = photo, contentDescription = null,
                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        BasicText(name, style = type.s.semiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(profile?.email ?: "Listening without an account", style = type.xs.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (connected) Image(painterResource(R.drawable.checkmark), "Active account",
                        Modifier.size(19.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(palette.accent))
                }
                Spacer(Modifier.height(8.dp))
                if (WestSync.available) {
                    AccountMenuRow(if (connected) "Add or switch account" else "Continue with Google", R.drawable.add) {
                        open = false
                        if (connected) WestSync.client(context).signOut().addOnSuccessListener { login() }
                        else login()
                    }
                    BasicText(westSyncNotice, style = type.xs.secondary, modifier = Modifier.padding(vertical = 6.dp))
                }
                if (!WestSync.available) {
                    BasicText("WEST Cloud is not available in this build. Your library stays on this device.", style = type.xs.secondary, modifier = Modifier.padding(vertical = 8.dp))
                }
                AccountMenuRow("Listening Insights", R.drawable.west_insights) { open = false; onInsights() }
                AccountMenuRow("Settings", R.drawable.gear) { open = false; onSettings() }
            }
        }
    }
}

@Composable
private fun AccountMenuRow(label: String, icon: Int, action: () -> Unit) {
    val (palette, type) = LocalAppearance.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .clickable(onClick = action).heightIn(min = 48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(painterResource(icon), null, Modifier.size(21.dp),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(palette.text))
        BasicText(label, style = type.s)
    }
}

@Composable
private fun HomeWordmark(dark: Boolean, player: Player?) {
    var playing by remember(player) { mutableStateOf(player?.isPlaying == true) }
    player?.DisposableListener {
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        }
    }
    val animate = playing && Season.foreground && !LocalReducedMotion.current
    var phase by remember { mutableStateOf(0f) }
    LaunchedEffect(animate) {
        if (animate) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { phase = (it - start) / 1_000_000_000f }
        }
    }
    Image(
        painterResource(if (dark) R.drawable.west_logo_wordmark_dark else R.drawable.west_logo_wordmark_light),
        contentDescription = "WEST logo",
        modifier = Modifier.widthIn(max = 152.dp).fillMaxWidth().height(40.dp).westWaveform(animate) { phase },
        alignment = Alignment.CenterStart,
        contentScale = ContentScale.Fit
    )
}
