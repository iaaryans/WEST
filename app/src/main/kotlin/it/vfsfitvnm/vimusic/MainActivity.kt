@file:OptIn(ExperimentalComposeUiApi::class)

package it.vfsfitvnm.vimusic

import it.vfsfitvnm.vimusic.ui.components.themed.LocalReducedMotion
import it.vfsfitvnm.vimusic.updater.AppUpdateManager
import it.vfsfitvnm.vimusic.updater.UpdatePromptSheet
import it.vfsfitvnm.vimusic.updater.IntelligenceUpdateBridge

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.ripple.LocalRippleTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.RippleTheme
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.valentinilk.shimmer.LocalShimmerTheme
import com.valentinilk.shimmer.defaultShimmerTheme
import it.vfsfitvnm.compose.persist.PersistMap
import it.vfsfitvnm.compose.persist.PersistMapOwner
import it.vfsfitvnm.innertube.Innertube
import it.vfsfitvnm.innertube.models.bodies.BrowseBody
import it.vfsfitvnm.innertube.requests.playlistPage
import it.vfsfitvnm.innertube.requests.song
import it.vfsfitvnm.vimusic.enums.ColorPaletteMode
import it.vfsfitvnm.vimusic.enums.ColorPaletteName
import it.vfsfitvnm.vimusic.enums.ThumbnailRoundness
import it.vfsfitvnm.vimusic.personalization.PersonalizationOnboardingScreen
import it.vfsfitvnm.vimusic.personalization.TasteProfileStore
import it.vfsfitvnm.vimusic.service.PlayerService
import it.vfsfitvnm.vimusic.ui.components.BottomSheetMenu
import it.vfsfitvnm.vimusic.ui.components.LocalMenuState
import it.vfsfitvnm.vimusic.ui.components.rememberBottomSheetState
import it.vfsfitvnm.vimusic.ui.screens.albumRoute
import it.vfsfitvnm.vimusic.ui.screens.artistRoute
import it.vfsfitvnm.vimusic.ui.screens.home.HomeScreen
import it.vfsfitvnm.vimusic.ui.screens.player.Player
import it.vfsfitvnm.vimusic.ui.screens.playlistRoute
import it.vfsfitvnm.vimusic.ui.screens.localPlaylistRoute
import it.vfsfitvnm.vimusic.sharing.westSongId
import it.vfsfitvnm.vimusic.ui.screens.localplaylist.decodePlaylistLink
import it.vfsfitvnm.vimusic.ui.screens.localplaylist.fetchSharedPlaylist
import it.vfsfitvnm.vimusic.ui.screens.localplaylist.sharedPlaylistId
import it.vfsfitvnm.vimusic.ui.screens.localplaylist.savePortablePlaylist
import kotlinx.coroutines.CancellationException
import it.vfsfitvnm.vimusic.ui.styling.Appearance
import it.vfsfitvnm.vimusic.ui.styling.Dimensions
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.colorPaletteOf
import it.vfsfitvnm.vimusic.ui.styling.dynamicColorPaletteOf
import it.vfsfitvnm.vimusic.ui.styling.typographyOf
import it.vfsfitvnm.vimusic.utils.applyFontPaddingKey
import it.vfsfitvnm.vimusic.utils.asMediaItem
import it.vfsfitvnm.vimusic.utils.colorPaletteModeKey
import it.vfsfitvnm.vimusic.utils.colorPaletteNameKey
import it.vfsfitvnm.vimusic.utils.forcePlay
import it.vfsfitvnm.vimusic.utils.getEnum
import it.vfsfitvnm.vimusic.utils.intent
import it.vfsfitvnm.vimusic.utils.isAtLeastAndroid6
import it.vfsfitvnm.vimusic.utils.isAtLeastAndroid8
import it.vfsfitvnm.vimusic.utils.preferences
import it.vfsfitvnm.vimusic.utils.thumbnailRoundnessKey
import it.vfsfitvnm.vimusic.utils.useSystemFontKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity(), PersistMapOwner {
    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is PlayerService.Binder) {
                this@MainActivity.binder = service
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder = null
        }
    }

    private var binder by mutableStateOf<PlayerService.Binder?>(null)
    private var togetherInvite by mutableStateOf<Pair<String, String>?>(null)

    override lateinit var persistMap: PersistMap
    private var updatePollJob: Job? = null

    override fun onStart() {
        super.onStart()
        bindService(intent<PlayerService>(), serviceConnection, Context.BIND_AUTO_CREATE)
    }

    @OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep upgraded installs and explicit choices unchanged. Only a fresh
        // installation without a saved theme starts with Dynamic + Dark.
        initializeSignatureAppearance()

        @Suppress("DEPRECATION", "UNCHECKED_CAST")
        persistMap = lastCustomNonConfigurationInstance as? PersistMap ?: PersistMap()

        WindowCompat.setDecorFitsSystemWindows(window, false)

        val launchedFromNotification = intent?.extras?.getBoolean("expandPlayerBottomSheet") == true

        lifecycleScope.launch {
            val upgrade = IntelligenceUpdateBridge.applyPostUpdateSync(this@MainActivity)
            if (upgrade != null) {
                Toast.makeText(
                    this@MainActivity,
                    "Updated to v${upgrade.newVersion} - WEST Intelligence synced",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        setContent {
            val lowRamDevice = remember {
                (getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice
            }
            var reducedMotion by remember { mutableStateOf(preferences.getBoolean("reduceMotion", false)) }
            DisposableEffect(Unit) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
                    if (key == "reduceMotion") reducedMotion = prefs.getBoolean(key, false)
                }
                preferences.registerOnSharedPreferenceChangeListener(listener)
                onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            var showPersonalization by remember { mutableStateOf(
                !TasteProfileStore.completed(preferences) || TasteProfileStore.editRequested(preferences)
            ) }
            DisposableEffect(Unit) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
                    if (key == TasteProfileStore.EDIT_REQUESTED || key == TasteProfileStore.COMPLETED) {
                        showPersonalization = !TasteProfileStore.completed(prefs) || TasteProfileStore.editRequested(prefs)
                    }
                }
                preferences.registerOnSharedPreferenceChangeListener(listener)
                onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            val coroutineScope = rememberCoroutineScope()
            val isSystemInDarkTheme = isSystemInDarkTheme()

            var appearance by rememberSaveable(
                isSystemInDarkTheme,
                stateSaver = Appearance.Companion
            ) {
                with(preferences) {
                    val colorPaletteName = getEnum(colorPaletteNameKey, ColorPaletteName.Dynamic)
                    val colorPaletteMode = getEnum(colorPaletteModeKey, ColorPaletteMode.System)
                    val thumbnailRoundness =
                        getEnum(thumbnailRoundnessKey, ThumbnailRoundness.Light)

                    val useSystemFont = getBoolean(useSystemFontKey, false)
                    val applyFontPadding = getBoolean(applyFontPaddingKey, false)

                    val colorPalette =
                        colorPaletteOf(colorPaletteName, colorPaletteMode, isSystemInDarkTheme)

                    setSystemBarAppearance(colorPalette.isDark)

                    mutableStateOf(
                        Appearance(
                            colorPalette = colorPalette,
                            typography = typographyOf(colorPalette.text, useSystemFont, applyFontPadding),
                            thumbnailShape = thumbnailRoundness.shape()
                        )
                    )
                }
            }

            DisposableEffect(binder, isSystemInDarkTheme) {
                var bitmapListenerJob: Job? = null

                fun setDynamicPalette(colorPaletteMode: ColorPaletteMode) {
                    bitmapListenerJob?.cancel()
                    val isDark =
                        colorPaletteMode == ColorPaletteMode.Dark || (colorPaletteMode == ColorPaletteMode.System && isSystemInDarkTheme)

                    if (binder == null) {
                        val palette = colorPaletteOf(ColorPaletteName.Dynamic, colorPaletteMode, isSystemInDarkTheme)
                        setSystemBarAppearance(palette.isDark)
                        appearance = appearance.copy(colorPalette = palette, typography = appearance.typography.copy(palette.text))
                    }
                    binder?.setBitmapListener { bitmap: Bitmap? ->
                        bitmapListenerJob?.cancel()
                        if (bitmap == null) {
                            val colorPalette =
                                colorPaletteOf(
                                    ColorPaletteName.Dynamic,
                                    colorPaletteMode,
                                    isSystemInDarkTheme
                                )

                            setSystemBarAppearance(colorPalette.isDark)

                            appearance = appearance.copy(
                                colorPalette = colorPalette,
                                typography = appearance.typography.copy(colorPalette.text)
                            )

                            return@setBitmapListener
                        }

                        bitmapListenerJob = coroutineScope.launch(Dispatchers.IO) {
                            dynamicColorPaletteOf(bitmap, isDark)?.let {
                                withContext(Dispatchers.Main) {
                                    setSystemBarAppearance(it.isDark)
                                }
                                appearance = appearance.copy(
                                    colorPalette = it,
                                    typography = appearance.typography.copy(it.text)
                                )
                            }
                        }
                    }
                }

                val listener =
                    SharedPreferences.OnSharedPreferenceChangeListener { sharedPreferences, key ->
                        when (key) {
                            colorPaletteNameKey, colorPaletteModeKey -> {
                                val colorPaletteName =
                                    sharedPreferences.getEnum(
                                        colorPaletteNameKey,
                                        ColorPaletteName.Dynamic
                                    )

                                val colorPaletteMode =
                                    sharedPreferences.getEnum(
                                        colorPaletteModeKey,
                                        ColorPaletteMode.System
                                    )

                                if (colorPaletteName == ColorPaletteName.Dynamic) {
                                    setDynamicPalette(colorPaletteMode)
                                } else {
                                    bitmapListenerJob?.cancel()
                                    binder?.setBitmapListener(null)

                                    val colorPalette = colorPaletteOf(
                                        colorPaletteName,
                                        colorPaletteMode,
                                        isSystemInDarkTheme
                                    )

                                    setSystemBarAppearance(colorPalette.isDark)

                                    appearance = appearance.copy(
                                        colorPalette = colorPalette,
                                        typography = appearance.typography.copy(colorPalette.text),
                                    )
                                }
                            }

                            thumbnailRoundnessKey -> {
                                val thumbnailRoundness =
                                    sharedPreferences.getEnum(key, ThumbnailRoundness.Light)

                                appearance = appearance.copy(
                                    thumbnailShape = thumbnailRoundness.shape()
                                )
                            }

                            useSystemFontKey, applyFontPaddingKey -> {
                                val useSystemFont = sharedPreferences.getBoolean(useSystemFontKey, false)
                                val applyFontPadding = sharedPreferences.getBoolean(applyFontPaddingKey, false)

                                appearance = appearance.copy(
                                    typography = typographyOf(appearance.colorPalette.text, useSystemFont, applyFontPadding),
                                )
                            }
                        }
                    }

                with(preferences) {
                    registerOnSharedPreferenceChangeListener(listener)

                    val colorPaletteName = getEnum(colorPaletteNameKey, ColorPaletteName.Dynamic)
                    if (colorPaletteName == ColorPaletteName.Dynamic) {
                        setDynamicPalette(getEnum(colorPaletteModeKey, ColorPaletteMode.System))
                    }

                    onDispose {
                        bitmapListenerJob?.cancel()
                        binder?.setBitmapListener(null)
                        unregisterOnSharedPreferenceChangeListener(listener)
                    }
                }
            }

            val rippleTheme =
                remember(appearance.colorPalette.text, appearance.colorPalette.isDark) {
                    object : RippleTheme {
                        @Composable
                        override fun defaultColor(): Color = RippleTheme.defaultRippleColor(
                            contentColor = appearance.colorPalette.text,
                            lightTheme = !appearance.colorPalette.isDark
                        )

                        @Composable
                        override fun rippleAlpha(): RippleAlpha = RippleTheme.defaultRippleAlpha(
                            contentColor = appearance.colorPalette.text,
                            lightTheme = !appearance.colorPalette.isDark
                        )
                    }
                }

            val shimmerTheme = remember {
                defaultShimmerTheme.copy(
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = 1400,
                            easing = LinearEasing,
                            delayMillis = 0,
                        ),
                        repeatMode = RepeatMode.Restart
                    ),
                    shaderColors = listOf(
                        Color.Unspecified.copy(alpha = 0.25f),
                        Color.White.copy(alpha = 0.50f),
                        Color.Unspecified.copy(alpha = 0.25f),
                    ),
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(appearance.colorPalette.background0)
            ) {
                val density = LocalDensity.current
                val windowsInsets = WindowInsets.systemBars
                val bottomDp = with(density) { windowsInsets.getBottom(density).toDp() }

                var browseDockLift by remember { mutableStateOf(0.dp) }
                val playerBottomSheetState = rememberBottomSheetState(
                    dismissedBound = 0.dp,
                    collapsedBound = Dimensions.collapsedPlayer + bottomDp,
                    expandedBound = maxHeight,
                )

                val playerAwareWindowInsets by remember(bottomDp, playerBottomSheetState, windowsInsets) {
                    derivedStateOf {
                        val bottom = playerBottomSheetState.value.coerceIn(bottomDp, playerBottomSheetState.collapsedBound)

                        windowsInsets
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                            .add(WindowInsets(bottom = bottom))
                    }
                }

                CompositionLocalProvider(
                    LocalReducedMotion provides (reducedMotion || lowRamDevice),
                    LocalAppearance provides appearance,
                    LocalIndication provides rememberRipple(bounded = true),
                    LocalRippleTheme provides rippleTheme,
                    LocalShimmerTheme provides shimmerTheme,
                    LocalPlayerServiceBinder provides binder,
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    togetherInvite?.let { (server, code) ->
                        it.vfsfitvnm.vimusic.together.WestTogetherDialog(server, code) { togetherInvite = null }
                    }
                    val showUpdatePrompt by AppUpdateManager.promptVisible.collectAsState()
                    if (showUpdatePrompt && !showPersonalization) {
                        UpdatePromptSheet(onDismiss = AppUpdateManager::dismissPrompt)
                    }
                    if (showPersonalization) {
                        PersonalizationOnboardingScreen(onFinished = { showPersonalization = false })
                    } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (playerBottomSheetState.isExpanded) {
                                    Modifier.semantics { invisibleToUser() }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        HomeScreen(
                            onPlaylistUrl = { url ->
                                onNewIntent(Intent.parseUri(url, 0))
                            },
                            onOpenPlayer = playerBottomSheetState::expandSoft,
                            onBrowseDockLift = { browseDockLift = it }
                        )
                    }

                    Player(
                        layoutState = playerBottomSheetState,
                        dockLift = browseDockLift,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                    )

                    WinterLayer(this@MainActivity, binder?.player, bottomDp, browseDockLift, playerBottomSheetState.value,
                        playerBottomSheetState.isExpanded, reducedMotion, lowRamDevice, appearance.colorPalette.isDark)
                    BottomSheetMenu(
                        state = LocalMenuState.current,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                    )
                    }
                }

                DisposableEffect(binder?.player) {
                    val player = binder?.player ?: return@DisposableEffect onDispose { }

                    if (player.currentMediaItem == null) {
                        if (!playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.dismiss()
                        }
                    } else {
                        if (launchedFromNotification && playerBottomSheetState.isDismissed) {
                            intent.replaceExtras(Bundle())
                            playerBottomSheetState.expand(tween(700))
                        } else if (!playerBottomSheetState.isDismissed && !playerBottomSheetState.isCollapsed && !launchedFromNotification) {
                            playerBottomSheetState.collapse(tween(700))
                        } else if (playerBottomSheetState.isDismissed && !launchedFromNotification) {
                            playerBottomSheetState.collapse(tween(700))
                        }
                    }

                    val listener = object : Player.Listener {
                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem != null) {
                                if (mediaItem.mediaMetadata.extras?.getBoolean("isFromPersistentQueue") != true) {
                                    playerBottomSheetState.expand(tween(500))
                                } else {
                                    playerBottomSheetState.collapse(tween(700))
                                }
                            }
                        }
                    }

                    player.addListener(listener)

                    onDispose { player.removeListener(listener) }
                }
            }
        }

        onNewIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        it.vfsfitvnm.vimusic.ui.screens.search.SearchPlays.prune(preferences)
        Season.foreground=true
        if (BuildConfig.APPLICATION_ID.endsWith(".winter2026")) WestSync.resume(this)
        AppUpdateManager.maybeResumeInstall(this)
        updatePollJob?.cancel()
        updatePollJob = lifecycleScope.launch {
            while (isActive) {
                AppUpdateManager.maybeAutoCheck(this@MainActivity)
                delay(AppUpdateManager.FOREGROUND_POLL_MS)
            }
        }
    }

    override fun onPause() {
        updatePollJob?.cancel()
        updatePollJob = null
        WestSync.pause()
        Season.foreground=false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)

        val uri = intent?.data ?: return

        intent.data = null
        this.intent = null
        if (uri.scheme == "https" && uri.host == "westapp.netlify.app" && uri.pathSegments.firstOrNull() == "join") {
            val segments = uri.pathSegments
            val legacy = segments.size == 3 && segments[1] == "legacy"
            val code = segments.lastOrNull().orEmpty().uppercase(java.util.Locale.ROOT)
            val server = if (legacy) it.vfsfitvnm.vimusic.together.WestTogether.DEFAULT_SERVER else it.vfsfitvnm.vimusic.together.WestTogether.v2Origin
            if ((segments.size == 2 || legacy) && server.isNotEmpty() &&
                code.matches(if (legacy) Regex("[A-Z0-9]{6}") else Regex("[A-HJ-NP-Z2-9]{6}"))) {
                togetherInvite = server to code
            }
            return
        }
        if (uri.scheme == "west" && uri.host == "party") {
            val code = uri.lastPathSegment.orEmpty()
            val server = uri.getQueryParameter("server").orEmpty()
            if (code.matches(Regex("[A-Za-z0-9]{6}")) && server.startsWith("https://")) {
                togetherInvite = server to code
            }
            return
        }

        if ((uri.scheme == "https" && uri.host == "westapp.netlify.app" && (uri.path.orEmpty() in listOf("", "/") || uri.path.orEmpty().startsWith("/p/"))) ||
            (uri.scheme == "west" && uri.host == "share")) {
            val songId = westSongId(uri.getQueryParameter("song"))
            val payload = uri.fragment?.takeIf { it.startsWith("playlist=") }?.removePrefix("playlist=")
            val shortId = sharedPlaylistId(uri)
            lifecycleScope.launch {
                try {
                    if (songId != null && payload == null && shortId == null) {
                        val song = withContext(Dispatchers.IO) { Innertube.song(songId)?.getOrNull() }
                            ?: error("Song unavailable")
                        val service = snapshotFlow { binder }.filterNotNull().first()
                        service.player.forcePlay(song.asMediaItem)
                    } else if (songId == null && (payload != null || shortId != null)) {
                        val playlist = withContext(Dispatchers.IO) {
                            if (shortId != null) fetchSharedPlaylist(shortId) else decodePlaylistLink(requireNotNull(payload))
                        }
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle(playlist.name)
                            .setMessage("Import ${playlist.songs.size} songs into your WEST library?")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Import") { _, _ ->
                                lifecycleScope.launch {
                                    try {
                                        val saved = savePortablePlaylist(playlist)
                                        Toast.makeText(this@MainActivity, "Playlist imported", Toast.LENGTH_SHORT).show()
                                        localPlaylistRoute.ensureGlobal(saved.id)
                                    } catch (e: CancellationException) { throw e }
                                    catch (e: Exception) {
                                        Toast.makeText(this@MainActivity, "Couldn't import playlist", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }.show()
                    } else error("Invalid WEST share link")
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Couldn't open WEST share link", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }

        Toast.makeText(this, "Opening url...", Toast.LENGTH_SHORT).show()

        lifecycleScope.launch(Dispatchers.IO) {
            when (val path = uri.pathSegments.firstOrNull()) {
                "playlist" -> uri.getQueryParameter("list")?.let { playlistId ->
                    val browseId = "VL$playlistId"

                    if (playlistId.startsWith("OLAK5uy_")) {
                        Innertube.playlistPage(BrowseBody(browseId = browseId))?.getOrNull()?.let {
                            it.songsPage?.items?.firstOrNull()?.album?.endpoint?.browseId?.let { browseId ->
                                albumRoute.ensureGlobal(browseId)
                            }
                        }
                    } else {
                        playlistRoute.ensureGlobal(browseId)
                    }
                }

                "channel", "c" -> uri.lastPathSegment?.let { channelId ->
                    artistRoute.ensureGlobal(channelId)
                }

                else -> when {
                    path == "watch" -> uri.getQueryParameter("v")
                    uri.host == "youtu.be" -> path
                    else -> null
                }?.let { videoId ->
                    Innertube.song(videoId)?.getOrNull()?.let { song ->
                        val binder = snapshotFlow { binder }.filterNotNull().first()
                        withContext(Dispatchers.Main) {
                         binder.player.forcePlay(song.asMediaItem)
                        }
                    }
                }
            }
        }
    }

    override fun onRetainCustomNonConfigurationInstance() = persistMap

    override fun onStop() {
        unbindService(serviceConnection)
        super.onStop()
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            persistMap.clear()
        }

        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun initializeSignatureAppearance() {
        val prefs = preferences
        if (prefs.contains(colorPaletteNameKey) || prefs.contains(colorPaletteModeKey)) return
        val freshInstall = runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            info.firstInstallTime == info.lastUpdateTime && !TasteProfileStore.completed(prefs)
        }.getOrDefault(false)
        if (freshInstall) {
            prefs.edit().putString(colorPaletteNameKey, ColorPaletteName.Dynamic.name)
                .putString(colorPaletteModeKey, ColorPaletteMode.Dark.name).apply()
        }
    }

    private fun setSystemBarAppearance(isDark: Boolean) {
        with(WindowCompat.getInsetsController(window, window.decorView.rootView)) {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }

        if (!isAtLeastAndroid6) {
            window.statusBarColor =
                (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }

        if (!isAtLeastAndroid8) {
            window.navigationBarColor =
                (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
    }
}

val LocalPlayerServiceBinder = staticCompositionLocalOf<PlayerService.Binder?> { null }

val LocalPlayerAwareWindowInsets = staticCompositionLocalOf<WindowInsets> { TODO() }
