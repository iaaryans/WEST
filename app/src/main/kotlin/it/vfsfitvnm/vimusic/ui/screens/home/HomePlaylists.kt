package it.vfsfitvnm.vimusic.ui.screens.home

import it.vfsfitvnm.vimusic.ui.components.themed.browsePageColor
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.remember
import it.vfsfitvnm.vimusic.ui.styling.glassSurface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import it.vfsfitvnm.vimusic.utils.semiBold


import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import it.vfsfitvnm.vimusic.ui.screens.localplaylist.importWestPlaylist
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.compose.persist.persistList
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.enums.BuiltInPlaylist
import it.vfsfitvnm.vimusic.enums.PlaylistSortBy
import it.vfsfitvnm.vimusic.enums.SortOrder
import it.vfsfitvnm.vimusic.models.Playlist
import it.vfsfitvnm.vimusic.models.PlaylistPreview
import it.vfsfitvnm.vimusic.query
import it.vfsfitvnm.vimusic.ui.components.themed.FloatingActionsContainerWithScrollToTop
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.components.themed.HeaderIconButton
import it.vfsfitvnm.vimusic.ui.components.themed.TextFieldDialog
import it.vfsfitvnm.vimusic.ui.items.PlaylistItem
import it.vfsfitvnm.vimusic.ui.styling.Dimensions
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.px
import it.vfsfitvnm.vimusic.utils.playlistSortByKey
import it.vfsfitvnm.vimusic.utils.playlistSortOrderKey
import it.vfsfitvnm.vimusic.utils.rememberPreference

@ExperimentalAnimationApi
@ExperimentalFoundationApi
@Composable
fun HomePlaylists(

    onPlaylistClick: (Playlist) -> Unit,
    onImportFromSpotify: () -> Unit,
    libraryQuery: String = "",

) {
    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current
    val importScope = rememberCoroutineScope()
    val importPlaylist = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importScope.launch {
            try {
                val playlist = importWestPlaylist(context, uri)
                onPlaylistClick(playlist)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { Toast.makeText(context, "Invalid WEST playlist file", Toast.LENGTH_SHORT).show() }
        }
    }

    var isCreatingANewPlaylist by rememberSaveable {
        mutableStateOf(false)
    }
    if (isCreatingANewPlaylist) {
        TextFieldDialog(
            hintText = "Enter the playlist name",
            onDismiss = {
                isCreatingANewPlaylist = false
            },
            onDone = { text ->
                query {
                    Database.insert(Playlist(name = text))
                }
            }
        )
    }

    var sortBy by rememberPreference(playlistSortByKey, PlaylistSortBy.DateAdded)
    var sortOrder by rememberPreference(playlistSortOrderKey, SortOrder.Descending)

    var items by persistList<PlaylistPreview>("home/playlists")

    LaunchedEffect(sortBy, sortOrder) {
        Database.playlistPreviews(sortBy, sortOrder).collect { items = it }
    }

    var grid by rememberSaveable { mutableStateOf(false) }
    val visible = remember(items, libraryQuery) { items.filter { libraryMatches(libraryQuery, it.playlist.name) } }
    val thumbnailSizeDp = if (grid) 108.dp else 64.dp
    val thumbnailSizePx = thumbnailSizeDp.px

    val lazyGridState = rememberLazyGridState()

    Box {
        LazyVerticalGrid(
            state = lazyGridState,
            columns = if (grid) GridCells.Adaptive(144.dp) else GridCells.Fixed(1),
            contentPadding = LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Vertical + WindowInsetsSides.End).asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(
                space = Dimensions.itemsVerticalPadding * 2,
                alignment = Alignment.CenterHorizontally
            ),
            modifier = Modifier
                .fillMaxSize()
                .background(browsePageColor(colorPalette.background0))
        ) {
            item(key = "playlist-actions", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LibraryAction("New playlist", R.drawable.add, { isCreatingANewPlaylist = true }, Modifier.weight(1f))
                    LibraryAction("Import Playlist", R.drawable.download, { importPlaylist.launch(arrayOf("*/*")) }, Modifier.weight(1f))
                }
            }

            item(key = "spotify-import", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colorPalette.glassSurface)
                        .clickable(role = Role.Button, onClick = onImportFromSpotify)
                        .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(painterResource(R.drawable.spotify_logo), null, Modifier.size(34.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BasicText("Import from Spotify", style = typography.xs.semiBold.copy(color = colorPalette.text))
                        BasicText("Import a public playlist", style = typography.xxs.copy(color = colorPalette.textSecondary))
                    }
                    Image(painterResource(R.drawable.chevron_forward), null, Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(colorPalette.textSecondary))
                }
            }

            item(key = "collection", span = { GridItemSpan(maxLineSpan) }) {
                LibraryCollectionControls("Your collection", visible.size,
                    listOf(PlaylistSortBy.DateAdded to "Recently added", PlaylistSortBy.Name to "Alphabetical", PlaylistSortBy.SongCount to "Song count"),
                    sortBy, { sortBy = it }, sortOrder == SortOrder.Ascending, { sortOrder = !sortOrder },
                    grid = grid, onLayout = { grid = !grid })
            }
            if (visible.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                LibraryEmptyState(if (libraryQuery.isBlank()) "No playlists yet" else "No matching playlists",
                    if (libraryQuery.isBlank()) "Create a playlist or import one to get started." else "Try a different search.")
            }
            items(items = visible, key = { it.playlist.id }) { playlistPreview ->
                PlaylistItem(
                    playlist = playlistPreview,
                    thumbnailSizeDp = thumbnailSizeDp,
                    thumbnailSizePx = thumbnailSizePx,
                    alternative = grid,
                    modifier = Modifier
                        .then(if (grid) Modifier else Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)).background(colorPalette.glassSurface))
                        .clickable(onClick = { onPlaylistClick(playlistPreview.playlist) })
                        .animateItemPlacement()
                )
            }
        }

        FloatingActionsContainerWithScrollToTop(
            lazyGridState = lazyGridState,
        )
    }
}
