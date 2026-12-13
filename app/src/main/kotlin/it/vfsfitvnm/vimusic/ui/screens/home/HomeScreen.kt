package it.vfsfitvnm.vimusic.ui.screens.home
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import it.vfsfitvnm.compose.routing.Route
import it.vfsfitvnm.vimusic.ui.screens.search.searchTermForSubmission
import it.vfsfitvnm.vimusic.enums.BuiltInPlaylist
import it.vfsfitvnm.vimusic.ui.components.themed.BrowseShell


import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.vimusic.utils.isLandscape
import it.vfsfitvnm.vimusic.ui.components.themed.BrowseDockBottomGap
import it.vfsfitvnm.vimusic.ui.components.themed.BrowseDockPlayerLiftExtra
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalContext
import it.vfsfitvnm.compose.persist.PersistMapCleanup
import it.vfsfitvnm.compose.routing.RouteHandler
import it.vfsfitvnm.compose.routing.defaultStacking
import it.vfsfitvnm.compose.routing.defaultStill
import it.vfsfitvnm.compose.routing.defaultUnstacking
import it.vfsfitvnm.compose.routing.isStacking
import it.vfsfitvnm.compose.routing.isUnknown
import it.vfsfitvnm.compose.routing.isUnstacking
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.models.SearchQuery
import it.vfsfitvnm.vimusic.query
import it.vfsfitvnm.vimusic.ui.components.themed.Scaffold
import it.vfsfitvnm.vimusic.ui.screens.albumRoute
import it.vfsfitvnm.vimusic.ui.screens.artistRoute
import it.vfsfitvnm.vimusic.ui.screens.builtInPlaylistRoute
import it.vfsfitvnm.vimusic.ui.screens.builtinplaylist.BuiltInPlaylistScreen
import it.vfsfitvnm.vimusic.ui.screens.globalRoutes
import it.vfsfitvnm.vimusic.ui.screens.localPlaylistRoute
import it.vfsfitvnm.vimusic.listening.presentation.ListeningInsightsScreen
import it.vfsfitvnm.vimusic.listening.presentation.listeningStatsRoute
import it.vfsfitvnm.vimusic.ui.screens.localplaylist.LocalPlaylistScreen
import it.vfsfitvnm.vimusic.ui.screens.playlistRoute
import it.vfsfitvnm.vimusic.ui.screens.search.SearchFlow
import it.vfsfitvnm.vimusic.ui.screens.searchResultRoute
import it.vfsfitvnm.vimusic.ui.screens.searchRoute
import it.vfsfitvnm.vimusic.ui.screens.searchresult.SearchResultScreen
import it.vfsfitvnm.vimusic.ui.screens.settings.SettingsScreen
import it.vfsfitvnm.vimusic.ui.screens.settingsRoute
import it.vfsfitvnm.vimusic.ui.screens.spotify.SpotifyImportScreen
import it.vfsfitvnm.vimusic.ui.screens.spotify.spotifyImportRoute
import it.vfsfitvnm.vimusic.utils.pauseSearchHistoryKey
import it.vfsfitvnm.vimusic.utils.preferences

@ExperimentalFoundationApi
@ExperimentalAnimationApi
@Composable
fun HomeScreen(onPlaylistUrl: (String) -> Unit, onOpenPlayer: () -> Unit = {},
               onBrowseDockLift: (Dp) -> Unit = {}) {
    val saveableStateHolder = rememberSaveableStateHolder()

    // Navigation is session-only: a new browsing session always starts at Home.
    val (index, select) = rememberSaveable { mutableStateOf(0) }
    var route by remember { mutableStateOf<Route?>(null) }
    var dockHeight by remember { mutableStateOf(60.dp) }
    val showBottomDock = route == null && !isLandscape
    SideEffect {
        onBrowseDockLift(if (showBottomDock) dockHeight + BrowseDockBottomGap + BrowseDockPlayerLiftExtra else 0.dp)
    }
    var settingsSection by rememberSaveable { mutableStateOf(0) }
    PersistMapCleanup("home/")

    RouteHandler(
        route = route,
        onRouteChanged = { route = it },
        listenToGlobalEmitter = true,
        transitionSpec = {
            when {
                isStacking -> defaultStacking
                isUnstacking -> defaultUnstacking
                isUnknown -> when {
                    initialState.route == searchRoute && targetState.route == searchResultRoute -> defaultStacking
                    initialState.route == searchResultRoute && targetState.route == searchRoute -> defaultUnstacking
                    else -> defaultStill
                }

                else -> defaultStill
            }
        }
    ) {
        globalRoutes()

        settingsRoute {
            SettingsScreen(settingsSection, onSpotify = { spotifyImportRoute() })
        }

        mixRoute { MixScreen(onBack = pop) }

        moodspaceRoute { MoodspaceScreen(onBack = pop, onBrowseClick = { browseId ->
            when (MoodspaceSafety.browseTarget(browseId)) {
                MoodspaceSafety.BrowseTarget.ALBUM -> albumRoute(browseId)
                MoodspaceSafety.BrowseTarget.ARTIST -> artistRoute(browseId)
                MoodspaceSafety.BrowseTarget.PLAYLIST -> playlistRoute(browseId)
                null -> Unit // Skip unsupported holiday/seasonal navigation endpoints.
            }
        }) }

        spotifyImportRoute {
            SpotifyImportScreen(
                onViewPlaylist = { playlistId ->
                    localPlaylistRoute(playlistId)
                }
            )
        }

        listeningStatsRoute {
            ListeningInsightsScreen()
        }

        localPlaylistRoute { playlistId ->
            LocalPlaylistScreen(
                playlistId = playlistId ?: error("playlistId cannot be null")
            )
        }

        builtInPlaylistRoute { builtInPlaylist ->
            BuiltInPlaylistScreen(
                builtInPlaylist = builtInPlaylist
            )
        }

        searchRoute { input ->
            SearchFlow(initialInput = input, onViewPlaylist = onPlaylistUrl)
        }

        host {
            BrowseShell(index, select, onDockHeight = { dockHeight = it }) { tab ->
                saveableStateHolder.SaveableStateProvider(tab) {
                    when (tab) {
                        0 -> QuickPicks(onMix = { mixRoute() }, onFind = { select(2) }, onImport = { spotifyImportRoute() },
                            onAlbumClick = { albumRoute(it) }, onArtistClick = { artistRoute(it) },
                            onPlaylistClick = { playlistRoute(it) }, onInsights = { listeningStatsRoute() },
                            onSettings = { settingsSection = 0; settingsRoute() }, onAppearance = { settingsSection = 2; settingsRoute() }, onAbout = { settingsSection = 6; settingsRoute() }, onOffline = { builtInPlaylistRoute(BuiltInPlaylist.Offline) }, onEnergy = { searchRoute("High energy workout songs") }, onOpenPlayer = onOpenPlayer)
                        1 -> MoodspaceScreen(onBrowseClick = { browseId ->
                            when (MoodspaceSafety.browseTarget(browseId)) {
                                MoodspaceSafety.BrowseTarget.ALBUM -> albumRoute(browseId)
                                MoodspaceSafety.BrowseTarget.ARTIST -> artistRoute(browseId)
                                MoodspaceSafety.BrowseTarget.PLAYLIST -> playlistRoute(browseId)
                                null -> Unit
                            }
                        })
                        2 -> SearchFlow(initialInput = "", onViewPlaylist = onPlaylistUrl)
                        3 -> {
                            val (filter, choose) = rememberSaveable { mutableStateOf(0) }
                            val lists = rememberSaveableStateHolder()
                            var libraryQuery by rememberSaveable { mutableStateOf("") }
                            LibraryPage(filter, choose, libraryQuery, { libraryQuery = it },
                                favorites = { builtInPlaylistRoute(BuiltInPlaylist.Favorites) },
                                offline = { builtInPlaylistRoute(BuiltInPlaylist.Offline) }) {
                                lists.SaveableStateProvider(filter) {
                                    when (filter) {
                                        0 -> HomePlaylists(onPlaylistClick = { localPlaylistRoute(it.id) },
                                            onImportFromSpotify = { spotifyImportRoute() }, libraryQuery = libraryQuery)
                                        1 -> HomeSongs(libraryQuery)
                                        2 -> HomeArtistList(onArtistClick = { artistRoute(it.id) }, libraryQuery = libraryQuery)
                                        3 -> HomeAlbums(onAlbumClick = { albumRoute(it.id) }, libraryQuery = libraryQuery)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
