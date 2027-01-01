package it.vfsfitvnm.vimusic.service

import android.os.Binder as AndroidBinder
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import android.content.SharedPreferences
import android.content.res.Configuration
import android.database.SQLException
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaDescription
import android.media.MediaMetadata
import android.os.Bundle
import android.media.audiofx.AudioEffect
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.PowerManager
import android.text.format.DateUtils
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat.startForegroundService
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.core.text.isDigitsOnly
import androidx.media3.common.AudioAttributes
import androidx.media3.exoplayer.audio.AudioCapabilities
import it.vfsfitvnm.vimusic.audio.ImmersiveAudioMode
import it.vfsfitvnm.vimusic.audio.StudioAudioProcessor
import it.vfsfitvnm.vimusic.audio.StudioDspConfig
import it.vfsfitvnm.vimusic.audio.studioDspConfig
import it.vfsfitvnm.vimusic.audio.studioDspKeys
import it.vfsfitvnm.vimusic.audio.normalizationGain
import it.vfsfitvnm.vimusic.audio.westAudioAttributes
import it.vfsfitvnm.vimusic.utils.immersiveAudioModeKey
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink.DefaultAudioProcessorChain
import it.vfsfitvnm.vimusic.utils.WestAnalytics
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.audio.SonicAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import it.vfsfitvnm.innertube.Innertube
import it.vfsfitvnm.innertube.models.NavigationEndpoint
import it.vfsfitvnm.innertube.models.bodies.PlayerBody
import it.vfsfitvnm.innertube.requests.player
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.intelligence.IntelligencePreferences
import it.vfsfitvnm.vimusic.intelligence.SmartQueueRanker
import it.vfsfitvnm.vimusic.listening.data.listeningHistory
import it.vfsfitvnm.vimusic.personalization.TasteProfileStore
import it.vfsfitvnm.vimusic.MainActivity
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.enums.ExoPlayerDiskCacheMaxSize
import it.vfsfitvnm.vimusic.listening.tracker.ListeningTracker
import it.vfsfitvnm.vimusic.models.Event
import it.vfsfitvnm.vimusic.models.QueuedMediaItem
import it.vfsfitvnm.vimusic.models.Song
import it.vfsfitvnm.vimusic.query
import it.vfsfitvnm.vimusic.utils.InvincibleService
import it.vfsfitvnm.vimusic.utils.RingBuffer
import it.vfsfitvnm.vimusic.utils.TimerJob
import it.vfsfitvnm.vimusic.utils.YouTubeRadio
import it.vfsfitvnm.vimusic.utils.activityPendingIntent
import it.vfsfitvnm.vimusic.utils.asMediaItem
import it.vfsfitvnm.vimusic.utils.broadCastPendingIntent
import it.vfsfitvnm.vimusic.utils.exoPlayerDiskCacheMaxSizeKey
import it.vfsfitvnm.vimusic.utils.findNextMediaItemById
import it.vfsfitvnm.vimusic.utils.forceSeekToNext
import it.vfsfitvnm.vimusic.utils.forceSeekToPrevious
import it.vfsfitvnm.vimusic.utils.getEnum
import it.vfsfitvnm.vimusic.utils.intent
import it.vfsfitvnm.vimusic.utils.isAtLeastAndroid13
import it.vfsfitvnm.vimusic.utils.isAtLeastAndroid6
import it.vfsfitvnm.vimusic.utils.isAtLeastAndroid8
import it.vfsfitvnm.vimusic.utils.isInvincibilityEnabledKey
import it.vfsfitvnm.vimusic.utils.isShowingThumbnailInLockscreenKey
import it.vfsfitvnm.vimusic.utils.mediaItems
import it.vfsfitvnm.vimusic.utils.persistentQueueKey
import it.vfsfitvnm.vimusic.utils.preferences
import it.vfsfitvnm.vimusic.utils.queueLoopEnabledKey
import it.vfsfitvnm.vimusic.utils.smartContinueEnabledKey
import it.vfsfitvnm.vimusic.utils.forcePlayFromBeginning
import it.vfsfitvnm.vimusic.utils.resumePlaybackWhenDeviceConnectedKey
import it.vfsfitvnm.vimusic.utils.shouldBePlaying
import it.vfsfitvnm.vimusic.utils.skipSilenceKey
import it.vfsfitvnm.vimusic.utils.timer
import it.vfsfitvnm.vimusic.utils.trackLoopEnabledKey
import it.vfsfitvnm.vimusic.utils.volumeNormalizationKey
import kotlin.math.roundToInt
import kotlin.system.exitProcess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

@Suppress("DEPRECATION")
class PlayerService : InvincibleService(), Player.Listener, PlaybackStatsListener.Callback,
    SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var mediaSession: MediaSession
    private lateinit var cache: SimpleCache
    private lateinit var player: ExoPlayer
    private lateinit var listeningTracker: ListeningTracker

    private val stateBuilder = PlaybackState.Builder()
        .setActions(
            PlaybackState.ACTION_PLAY
                    or PlaybackState.ACTION_PAUSE
                    or PlaybackState.ACTION_PLAY_PAUSE
                    or PlaybackState.ACTION_STOP
                    or PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    or PlaybackState.ACTION_SKIP_TO_NEXT
                    or PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM
                    or PlaybackState.ACTION_SEEK_TO
                    or PlaybackState.ACTION_REWIND
        )

    private val metadataBuilder = MediaMetadata.Builder()

    private var notificationManager: NotificationManager? = null

    private var timerJob: TimerJob? = null

    private var radio: YouTubeRadio? = null
    private var radioGeneration = 0L
    private val earlySkipIds = LinkedHashSet<String>()
    private var pendingSmartSkipGeneration: Long? = null
    private var radioRefillJob: Job? = null

    private lateinit var bitmapProvider: BitmapProvider

    private val coroutineScope = CoroutineScope(Dispatchers.IO) + Job()

    private var volumeNormalizationJob: Job? = null

    private var queueReady = false
    private var destroyed = false
    private var isPersistentQueueEnabled = false
    private var isShowingThumbnailInLockscreen = true
    override var isInvincibilityEnabled = false

    private var audioManager: AudioManager? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null

    private val studioProcessor = StudioAudioProcessor()

    private fun refreshStudioDsp(inParty: Boolean = it.vfsfitvnm.vimusic.together.WestTogether.active) {
        studioProcessor.config = if (inParty || preferences.getEnum(immersiveAudioModeKey, ImmersiveAudioMode.Automatic) == ImmersiveAudioMode.Original) StudioDspConfig() else studioDspConfig(preferences)
    }

    private val binder = Binder()

    private var isNotificationStarted = false
    private var partyWakeLock: PowerManager.WakeLock? = null

    private fun updatePartyWakeLock(connected: Boolean) {
        if (connected) {
            if (partyWakeLock?.isHeld != true) {
                val manager = getSystemService<PowerManager>() ?: return
                partyWakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WEST:Together")
                    .apply { setReferenceCounted(false); acquire(120_000L) }
            }
        } else {
            partyWakeLock?.let { if (it.isHeld) it.release() }
            partyWakeLock = null
        }
    }

    override val notificationId: Int
        get() = NotificationId

    private lateinit var notificationActionReceiver: NotificationActionReceiver

    override fun onBind(intent: Intent?): AndroidBinder {
        super.onBind(intent)
        return binder
    }

    override fun onCreate() {
        super.onCreate()

        bitmapProvider = BitmapProvider(
            bitmapSize = (256 * resources.displayMetrics.density).roundToInt(),
            colorProvider = { isSystemInDarkMode ->
                if (isSystemInDarkMode) Color.BLACK else Color.WHITE
            }
        )

        createNotificationChannel()

        preferences.registerOnSharedPreferenceChangeListener(this)

        val preferences = preferences
        isPersistentQueueEnabled = preferences.getBoolean(persistentQueueKey, true)
        isInvincibilityEnabled = preferences.getBoolean(isInvincibilityEnabledKey, false)
        isShowingThumbnailInLockscreen =
            preferences.getBoolean(isShowingThumbnailInLockscreenKey, false)

        val cacheEvictor = when (val size =
            preferences.getEnum(exoPlayerDiskCacheMaxSizeKey, ExoPlayerDiskCacheMaxSize.`512MB`)) {
            ExoPlayerDiskCacheMaxSize.Unlimited -> NoOpCacheEvictor()
            else -> LeastRecentlyUsedCacheEvictor(size.bytes)
        }

        // TODO: Remove in a future release
        val directory = cacheDir.resolve("exoplayer").also { directory ->
            if (directory.exists()) return@also

            directory.mkdir()

            cacheDir.listFiles()?.forEach { file ->
                if (file.isDirectory && file.name.length == 1 && file.name.isDigitsOnly() || file.extension == "uid") {
                    if (!file.renameTo(directory.resolve(file.name))) {
                        file.deleteRecursively()
                    }
                }
            }

            filesDir.resolve("coil").deleteRecursively()
        }
        cache = SimpleCache(directory, cacheEvictor, StandaloneDatabaseProvider(this))

        refreshStudioDsp()
        player = ExoPlayer.Builder(this, createRendersFactory(), createMediaSourceFactory())
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setAudioAttributes(
                westAudioAttributes(preferences.getEnum(immersiveAudioModeKey, ImmersiveAudioMode.Automatic)),
                true
            )
            .setUsePlatformDiagnostics(false)
            .build()

        player.repeatMode = when {
            preferences.getBoolean(trackLoopEnabledKey, false) -> Player.REPEAT_MODE_ONE
            preferences.getBoolean(queueLoopEnabledKey, true) -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }

        player.skipSilenceEnabled = preferences.getBoolean(skipSilenceKey, false)
        player.addListener(this)
        it.vfsfitvnm.vimusic.together.WestTogether.attach(player, ::warmPartyNext) { id ->
            rankedRadioMedia(YouTubeRadio(id, null, null, null).process())
        }
        player.addAnalyticsListener(PlaybackStatsListener(false, this))

        // Listening statistics: an isolated Player.Listener that records
        // real playback sessions (see listening/tracker/ListeningTracker.kt)
        listeningTracker = ListeningTracker(this, player)
        player.addListener(listeningTracker)

        mediaSession = MediaSession(baseContext, "PlayerService")
        mediaSession.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
        mediaSession.setCallback(SessionCallback(player, coroutineScope, binder::skipToNextOrDiscover))
        mediaSession.setPlaybackState(stateBuilder.build())
        mediaSession.isActive = true

        notificationActionReceiver = NotificationActionReceiver(player, binder::skipToNextOrDiscover)

        val filter = IntentFilter().apply {
            addAction(Action.play.value)
            addAction(Action.pause.value)
            addAction(Action.next.value)
            addAction(Action.previous.value)
        }

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(notificationActionReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(notificationActionReceiver, filter)
        }

        maybeRestorePlayerQueue()
        maybeResumePlaybackWhenDeviceConnected()

        // Signed-in playback fallback: YouTube increasingly answers anonymous
        // player requests with LOGIN_REQUIRED ("confirm you're not a bot").
        // When every anonymous client fails, the stream resolver retries with
        // an OAuth token from the account signed in under Settings > WEST
        // account. Guests keep the anonymous chain only.
        Innertube.authTokenProvider = provider@{
            val account = GoogleSignIn.getLastSignedInAccount(this) ?: return@provider null
            val googleAccount = account.account ?: return@provider null
            withContext(Dispatchers.IO) {
                try {
                    GoogleAuthUtil.getToken(
                        this@PlayerService,
                        googleAccount,
                        "oauth2:https://www.googleapis.com/auth/youtube"
                    )
                } catch (e: UserRecoverableAuthException) {
                    notifyConsentRequired(e.intent)
                    null
                } catch (e: Exception) {
                    println("[PlayerService] Auth token unavailable: $e")
                    null
                }
            }
        }
        coroutineScope.launch(Dispatchers.Main) {
            it.vfsfitvnm.vimusic.together.WestTogether.room
                .map { it.code.isNotBlank() }.distinctUntilChanged().collectLatest { inParty ->
                if (destroyed) return@collectLatest
                updatePartyWakeLock(inParty)
                refreshStudioDsp(inParty)
                maybeNormalizeVolume()
                player.skipSilenceEnabled = !inParty && preferences.getBoolean(skipSilenceKey, false)
                if (inParty) {
                    val notice = notification()
                    if (notice != null && !isNotificationStarted) {
                        try {
                            startForeground(NotificationId, notice)
                            isNotificationStarted = true
                            makeInvincible(false)
                        } catch (_: IllegalStateException) {
                            // Android can restrict foreground promotion when the
                            // service was started from the background.
                        }
                    }
                } else if (!player.shouldBePlaying && isNotificationStarted) {
                    isNotificationStarted = false
                    stopForeground(false)
                }
                // Renew only while a user-created party remains active.
                if (inParty) {
                    while (true) {
                        kotlinx.coroutines.delay(60_000L)
                        if (destroyed) break
                        // Non-reference-counted acquire renews the timeout without a CPU-sleep gap.
                        val lock = partyWakeLock
                        if (lock != null) lock.acquire(120_000L) else updatePartyWakeLock(true)
                    }
                }
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        checkpointPersonalQueue()
        if (!player.shouldBePlaying && !it.vfsfitvnm.vimusic.together.WestTogether.active) {
            broadCastPendingIntent<NotificationDismissReceiver>().send()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        destroyed = true
        updatePartyWakeLock(false)
        it.vfsfitvnm.vimusic.together.WestTogether.detach()
        // Restore/save only the personal queue, not the party queue.
        // The existing save guard checks destroyed, so permit this final save.
        destroyed = false
        maybeSavePlayerQueue()
        destroyed = true

        listeningTracker.shutdown()
        binder.stopRadio()
        radioRefillJob?.cancel()
        coroutineScope.coroutineContext[Job]?.cancel()

        preferences.unregisterOnSharedPreferenceChangeListener(this)

        player.removeListener(this)
        player.stop()
        player.release()

        unregisterReceiver(notificationActionReceiver)

        mediaSession.isActive = false
        mediaSession.release()
        cache.release()


        super.onDestroy()
    }

    override fun shouldBeInvincible(): Boolean {
        return !player.shouldBePlaying
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        if (bitmapProvider.setDefaultBitmap() && player.currentMediaItem != null) {
            notificationManager?.notify(NotificationId, notification())
        }
        super.onConfigurationChanged(newConfig)
    }

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats
    ) {
        val mediaItem =
            eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem

        val totalPlayTimeMs = playbackStats.totalPlayTimeMs

        if (totalPlayTimeMs > 5000) {
            query {
                Database.incrementTotalPlayTimeMs(mediaItem.mediaId, totalPlayTimeMs)
            }
        }

        if (totalPlayTimeMs > 30000) {
            query {
                try {
                    Database.insert(
                        Event(
                            songId = mediaItem.mediaId,
                            timestamp = System.currentTimeMillis(),
                            playTime = totalPlayTimeMs
                        )
                    )
                } catch (_: SQLException) {
                }
            }
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        maybeRecoverPlaybackError()
        maybeNormalizeVolume()
        maybeProcessRadio()

        if (mediaItem == null) {
            bitmapProvider.listener?.invoke(null)
        } else {
            WestAnalytics.trackEvent("song_played")
            if (mediaItem.mediaMetadata.artworkUri == bitmapProvider.lastUri) {
                bitmapProvider.listener?.invoke(bitmapProvider.lastBitmap)
            }
        }

        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
            updateMediaSessionQueue(player.currentTimeline)
        }
    }

    // One automatic re-prepare per song within this window; prevents retry
    // loops for songs that are genuinely unavailable while still recovering
    // from expired stream URLs and transient resolver failures.
    private val recoveryAttempts = HashMap<String, Long>()

    override fun onPlayerError(error: PlaybackException) {
        val mediaId = player.currentMediaItem?.mediaId ?: return
        // Party playback has its own recovery path in WestTogether.
        if (it.vfsfitvnm.vimusic.together.WestTogether.active) return

        val now = System.currentTimeMillis()
        recoveryAttempts[mediaId]?.let { last ->
            if (now - last < 30_000L) return
        }
        if (recoveryAttempts.size > 16) recoveryAttempts.clear()
        recoveryAttempts[mediaId] = now

        // Most common cause: an expired or invalid stream URL, or a resolver
        // hiccup. A re-prepare re-runs stream resolution, which now walks the
        // full client chain (and the signed-in fallback) for a fresh URL.
        android.util.Log.i("PlayerService", "Attempting playback recovery for $mediaId after ${error.errorCodeName}")
        coroutineScope.launch(Dispatchers.Main) {
            if (destroyed || player.currentMediaItem?.mediaId != mediaId) return@launch
            player.prepare()
            if (player.playWhenReady) player.play()
        }
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
            updateMediaSessionQueue(timeline)
        }
    }

    private fun updateMediaSessionQueue(timeline: Timeline) {
        if (timeline.windowCount == 0) {
            mediaSession.setQueue(emptyList())
            return
        }
        val builder = MediaDescription.Builder()

        val currentMediaItemIndex = player.currentMediaItemIndex
        val lastIndex = timeline.windowCount - 1
        var startIndex = currentMediaItemIndex - 7
        var endIndex = currentMediaItemIndex + 7

        if (startIndex < 0) {
            endIndex -= startIndex
        }

        if (endIndex > lastIndex) {
            startIndex -= (endIndex - lastIndex)
            endIndex = lastIndex
        }

        startIndex = startIndex.coerceAtLeast(0)

        mediaSession.setQueue(
            List(endIndex - startIndex + 1) { index ->
                val mediaItem = timeline.getWindow(index + startIndex, Timeline.Window()).mediaItem
                MediaSession.QueueItem(
                    builder
                        .setMediaId(mediaItem.mediaId)
                        .setTitle(mediaItem.mediaMetadata.title)
                        .setSubtitle(mediaItem.mediaMetadata.artist)
                        .setIconUri(mediaItem.mediaMetadata.artworkUri)
                        .build(),
                    (index + startIndex).toLong()
                )
            }
        )
    }

    private fun maybeRecoverPlaybackError() {
        if (player.playerError != null) {
            player.prepare()
        }
    }

    /** Refill only once per generation, never from two concurrent transition callbacks. */
    private fun maybeProcessRadio() {
        if (it.vfsfitvnm.vimusic.together.WestTogether.active) return
        val source = radio ?: return
        if (!preferences.getBoolean(smartContinueEnabledKey, true)) return
        if (binder.isLoadingRadio || radioRefillJob?.isActive == true) return
        if (player.mediaItemCount - player.currentMediaItemIndex > 3) return
        val generation = radioGeneration
        radioRefillJob = coroutineScope.launch(Dispatchers.Main) {
            binder.isLoadingRadio = true
            try {
                val page = source.process()
                if (generation != radioGeneration) return@launch
                val ranked = rankedRadioMedia(page)
                if (generation != radioGeneration) return@launch
                if (ranked.isEmpty()) radio = null // no valid continuation, do not retry forever
                else {
                    player.addMediaItems(ranked)
                    maybeConsumePendingSmartSkip(generation)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (generation == radioGeneration) radio = null // offline/provider failure
            } finally {
                if (generation == radioGeneration) binder.isLoadingRadio = false
            }
        }
    }

    /** A Next tap made during a one-song radio load is honored when songs arrive. */
    private fun maybeConsumePendingSmartSkip(generation: Long) {
        if (pendingSmartSkipGeneration != generation || generation != radioGeneration) return
        pendingSmartSkipGeneration = null
        if (player.mediaItemCount > 1 && player.hasNextMediaItem()) player.forceSeekToNext()
    }

    /** All database lookups are asynchronous; first playback is never blocked by ranking. */
    private suspend fun rankedRadioMedia(items: List<MediaItem>): List<MediaItem> {
        if (items.isEmpty()) return emptyList()
        val inQueue = player.currentTimeline.mediaItems.mapTo(HashSet()) { it.mediaId }
        val available = items.filter { it.mediaId.isNotBlank() && it.mediaId !in inQueue }
            .distinctBy { it.mediaId }
        if (available.isEmpty()) return emptyList()
        if (!IntelligencePreferences.enabled(preferences)) return available.take(16)

        return try {
            val profile = TasteProfileStore.load(preferences)
            val library = withContext(Dispatchers.IO) { Database.intelligenceLibrary().first() }
            val sessions = withContext(Dispatchers.IO) { Database.listeningHistory.recentForIntelligence(250).first() }
            val byId = library.associateBy { it.id }
            val artistAffinity = HashMap<String, Int>()
            for (session in sessions) {
                if (!session.counted) continue
                val artist = byId[session.songId]?.artistsText.orEmpty()
                if (artist.isNotBlank()) artistAffinity[artist] = (artistAffinity[artist] ?: 0) + 1
            }
            val signals = SmartQueueRanker.Signals(
                preferredArtists = profile.artists.mapTo(HashSet()) { it.name },
                preferredSongs = profile.songs.mapTo(HashSet()) { it.id },
                favoriteSongs = library.filter { it.likedAt != null }.mapTo(HashSet()) { it.id },
                recentlyPlayed = sessions.take(40).mapTo(HashSet()) { it.songId },
                artistAffinity = artistAffinity,
                mutedSongs = IntelligencePreferences.less(preferences),
                boostedSongs = IntelligencePreferences.more(preferences),
                discoveryPercent = IntelligencePreferences.discovery(preferences),
                style = preferences.getString(SmartQueueRanker.STYLE_KEY, SmartQueueRanker.DEFAULT_STYLE)
                    ?: SmartQueueRanker.DEFAULT_STYLE,
                skippedSongs = earlySkipIds.toSet()
            )
            fun MediaItem.track() = SmartQueueRanker.Track(
                id = mediaId,
                title = mediaMetadata.title?.toString().orEmpty(),
                artist = mediaMetadata.artist?.toString().orEmpty()
            )
            val ranked = SmartQueueRanker.radioQueue(
                candidates = available.map { it.track() },
                current = player.currentMediaItem?.track(),
                existingIds = inQueue,
                signals = signals
            )
            val byMediaId = available.associateBy { it.mediaId }
            ranked.mapNotNull { byMediaId[it.id] }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Library/history might be temporarily unavailable; provider order
            // remains a valid, non-blocking fallback for continuous playback.
            available.take(16)
        }
    }

    private var queueCheckpointJob: Job? = null

    private fun checkpointPersonalQueue() {
        if (!isPersistentQueueEnabled || !queueReady || destroyed ||
            it.vfsfitvnm.vimusic.together.WestTogether.active) return
        val item = player.currentMediaItem
        preferences.edit()
            .putString("queueCheckpointTrack", item?.mediaId)
            .putInt("queueCheckpointIndex", player.currentMediaItemIndex)
            .putLong("queueCheckpointPosition", player.currentPosition.coerceAtLeast(0))
            .putBoolean("queueCheckpointShuffle", player.shuffleModeEnabled)
            .apply()
    }

    private fun updateQueueCheckpointTimer() {
        if (!player.isPlaying || !isPersistentQueueEnabled ||
            it.vfsfitvnm.vimusic.together.WestTogether.active) {
            queueCheckpointJob?.cancel()
            queueCheckpointJob = null
            return
        }
        if (queueCheckpointJob?.isActive == true) return
        queueCheckpointJob = coroutineScope.launch(Dispatchers.Main) {
            while (player.isPlaying && isPersistentQueueEnabled &&
                !it.vfsfitvnm.vimusic.together.WestTogether.active) {
                kotlinx.coroutines.delay(15_000)
                checkpointPersonalQueue()
            }
        }
    }

    private fun maybeSavePlayerQueue() {
        if (!isPersistentQueueEnabled || !queueReady || destroyed || it.vfsfitvnm.vimusic.together.WestTogether.active) return

        checkpointPersonalQueue()
        val mediaItems = player.currentTimeline.mediaItems
        val mediaItemIndex = player.currentMediaItemIndex
        val mediaItemPosition = player.currentPosition

        mediaItems.mapIndexed { index, mediaItem ->
            QueuedMediaItem(
                mediaItem = mediaItem,
                position = if (index == mediaItemIndex) mediaItemPosition else null
            )
        }.let { queuedMediaItems ->
            it.vfsfitvnm.vimusic.transaction {
                Database.clearQueue()
                Database.insert(queuedMediaItems)
            }
        }
    }

    private fun maybeRestorePlayerQueue() {
        if (!isPersistentQueueEnabled) {
            queueReady = true
            it.vfsfitvnm.vimusic.together.WestTogether.recover(this)
            return
        }

        query {
            val queuedSong = Database.queue()



            val index = queuedSong.indexOfFirst { it.position != null }.coerceAtLeast(0)

            runBlocking(Dispatchers.Main) {
                if (destroyed) return@runBlocking
                queueReady = true
                coroutineScope.launch(Dispatchers.Main) {
                    it.vfsfitvnm.vimusic.together.WestTogether.recover(this@PlayerService)
                }
                if (player.mediaItemCount != 0) {
                    maybeSavePlayerQueue()
                    return@runBlocking
                }
                if (!isPersistentQueueEnabled || queuedSong.isEmpty()) return@runBlocking
                val savedIndex = preferences.getInt("queueCheckpointIndex", -1)
                val savedTrack = preferences.getString("queueCheckpointTrack", null)
                val restoreIndex = savedIndex.takeIf {
                    it in queuedSong.indices && queuedSong[it].mediaItem.mediaId == savedTrack
                } ?: index
                val restorePosition = if (savedIndex == restoreIndex && savedTrack != null &&
                    queuedSong[restoreIndex].mediaItem.mediaId == savedTrack
                ) preferences.getLong("queueCheckpointPosition", 0L)
                else queuedSong[restoreIndex].position ?: C.TIME_UNSET
                player.shuffleModeEnabled = preferences.getBoolean("queueCheckpointShuffle", false)
                player.setMediaItems(
                    queuedSong.map { mediaItem ->
                        mediaItem.mediaItem.buildUpon()
                            .setUri(mediaItem.mediaItem.mediaId)
                            .setCustomCacheKey(mediaItem.mediaItem.mediaId)
                            .build().apply {
                                mediaMetadata.extras?.putBoolean("isFromPersistentQueue", true)
                            }
                    },
                    restoreIndex,
                    restorePosition
                )
                player.prepare()

                isNotificationStarted = true
                startForegroundService(this@PlayerService, intent<PlayerService>())
                startForeground(NotificationId, notification())
            }
        }
    }

    private fun maybeNormalizeVolume() {
        volumeNormalizationJob?.cancel()
        studioProcessor.normalization = 1.0
        if (!preferences.getBoolean(volumeNormalizationKey, false) ||
            it.vfsfitvnm.vimusic.together.WestTogether.active ||
            preferences.getEnum(immersiveAudioModeKey, ImmersiveAudioMode.Automatic) == ImmersiveAudioMode.Original) return
        val songId = player.currentMediaItem?.mediaId ?: return
        volumeNormalizationJob = coroutineScope.launch(Dispatchers.Main) {
            Database.loudnessDb(songId).cancellable().collectLatest { loudnessDb ->
                if (player.currentMediaItem?.mediaId == songId &&
                    !it.vfsfitvnm.vimusic.together.WestTogether.active &&
                    preferences.getBoolean(volumeNormalizationKey, false)) {
                    studioProcessor.normalization = normalizationGain(loudnessDb)
                }
            }
        }
    }

    private fun maybeShowSongCoverInLockScreen() {
        val bitmap =
            if (isAtLeastAndroid13 || isShowingThumbnailInLockscreen) bitmapProvider.bitmap else null

        metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, bitmap)

        if (isAtLeastAndroid13 && player.currentMediaItemIndex == 0) {
            metadataBuilder.putText(
                MediaMetadata.METADATA_KEY_TITLE,
                "${player.mediaMetadata.title} "
            )
        }

        mediaSession.setMetadata(metadataBuilder.build())
    }

    @SuppressLint("NewApi")
    private fun maybeResumePlaybackWhenDeviceConnected() {
        if (!isAtLeastAndroid6) return

        if (preferences.getBoolean(resumePlaybackWhenDeviceConnectedKey, false)) {
            if (audioManager == null) {
                audioManager = getSystemService(AUDIO_SERVICE) as AudioManager?
            }

            audioDeviceCallback = object : AudioDeviceCallback() {
                private fun canPlayMusic(audioDeviceInfo: AudioDeviceInfo): Boolean {
                    if (!audioDeviceInfo.isSink) return false

                    return audioDeviceInfo.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            audioDeviceInfo.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            audioDeviceInfo.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            audioDeviceInfo.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }

                override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
                    if (!player.isPlaying && addedDevices.any(::canPlayMusic)) {
                        player.play()
                    }
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) = Unit
            }

            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, handler)

        } else {
            audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
            audioDeviceCallback = null
        }
    }

    private fun sendOpenEqualizerIntent() {
        sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            }
        )
    }

    private fun sendCloseEqualizerIntent() {
        sendBroadcast(
            Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
            }
        )
    }

    private val Player.androidPlaybackState: Int
        get() = when (playbackState) {
            Player.STATE_BUFFERING -> if (playWhenReady) PlaybackState.STATE_BUFFERING else PlaybackState.STATE_PAUSED
            Player.STATE_READY -> if (playWhenReady) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            Player.STATE_ENDED -> PlaybackState.STATE_STOPPED
            Player.STATE_IDLE -> PlaybackState.STATE_NONE
            else -> PlaybackState.STATE_NONE
        }

    private var pendingSearch: MediaItem? = null
    override fun onEvents(player: Player, events: Player.Events) {
        pendingSearch?.let { selected ->
            if(player.currentMediaItem?.mediaId != selected.mediaId || player.playerError!=null) pendingSearch=null
            else if(player.isPlaying) {
                pendingSearch=null
                it.vfsfitvnm.vimusic.ui.screens.search.SearchPlays.record(preferences,selected)
            }
        }
        if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_PLAY_WHEN_READY_CHANGED)) maybeSavePlayerQueue()
        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
            checkpointPersonalQueue()
            updateQueueCheckpointTimer()
        }
        if (player.duration != C.TIME_UNSET) {
            mediaSession.setMetadata(
                metadataBuilder
                    .putText(MediaMetadata.METADATA_KEY_TITLE, player.mediaMetadata.title)
                    .putText(MediaMetadata.METADATA_KEY_ARTIST, player.mediaMetadata.artist)
                    .putText(MediaMetadata.METADATA_KEY_ALBUM, player.mediaMetadata.albumTitle)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, player.duration)
                    .build()
            )
        }

        stateBuilder
            .setState(player.androidPlaybackState, player.currentPosition, 1f)
            .setBufferedPosition(player.bufferedPosition)

        mediaSession.setPlaybackState(stateBuilder.build())

        if (events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY
            )
        ) {
            val notification = notification()

            if (notification == null) {
                isNotificationStarted = false
                makeInvincible(false)
                stopForeground(false)
                sendCloseEqualizerIntent()
                notificationManager?.cancel(NotificationId)
                return
            }

            val keepPartyActive = it.vfsfitvnm.vimusic.together.WestTogether.active
            if ((player.shouldBePlaying || keepPartyActive) && !isNotificationStarted) {
                try {
                    startForegroundService(this@PlayerService, intent<PlayerService>())
                    startForeground(NotificationId, notification)
                    isNotificationStarted = true
                } catch (_: IllegalStateException) {
                    // Background foreground-service restrictions vary by Android version.
                    notificationManager?.notify(NotificationId, notification)
                    return
                }
                makeInvincible(false)
                sendOpenEqualizerIntent()
            } else {
                if (!player.shouldBePlaying && !keepPartyActive) {
                    isNotificationStarted = false
                    stopForeground(false)
                    makeInvincible(true)
                    sendCloseEqualizerIntent()
                }
                notificationManager?.notify(NotificationId, notification)
            }
        }
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if(key=="pauseSearchHistory" || (key=="search.plays.v2" && !sharedPreferences.contains(key))) pendingSearch=null
        if (key in studioDspKeys) { refreshStudioDsp(); return }
        when (key) {
            persistentQueueKey -> {
                isPersistentQueueEnabled = sharedPreferences.getBoolean(key, true)
                if (isPersistentQueueEnabled) maybeSavePlayerQueue()
                else {
                    preferences.edit().remove("queueCheckpointTrack").remove("queueCheckpointIndex")
                        .remove("queueCheckpointPosition").remove("queueCheckpointShuffle").apply()
                    it.vfsfitvnm.vimusic.transaction { Database.clearQueue() }
                }
                updateQueueCheckpointTimer()
            }

            immersiveAudioModeKey -> if (::player.isInitialized) {
                player.setAudioAttributes(westAudioAttributes(sharedPreferences.getEnum(immersiveAudioModeKey, ImmersiveAudioMode.Automatic)), true)
                refreshStudioDsp()
                maybeNormalizeVolume()
            }

            volumeNormalizationKey -> maybeNormalizeVolume()

            resumePlaybackWhenDeviceConnectedKey -> maybeResumePlaybackWhenDeviceConnected()

            isInvincibilityEnabledKey -> isInvincibilityEnabled =
                sharedPreferences.getBoolean(key, isInvincibilityEnabled)

            skipSilenceKey -> player.skipSilenceEnabled = !it.vfsfitvnm.vimusic.together.WestTogether.active && sharedPreferences.getBoolean(key, false)
            isShowingThumbnailInLockscreenKey -> {
                isShowingThumbnailInLockscreen = sharedPreferences.getBoolean(key, true)
                maybeShowSongCoverInLockScreen()
            }

            smartContinueEnabledKey -> {
                if (sharedPreferences.getBoolean(smartContinueEnabledKey, true)) {
                    player.currentMediaItem?.mediaId?.let { id ->
                        binder.setupRadio(NavigationEndpoint.Endpoint.Watch(videoId = id))
                    }
                } else binder.stopRadio()
            }

            trackLoopEnabledKey, queueLoopEnabledKey -> {
                player.repeatMode = when {
                    preferences.getBoolean(trackLoopEnabledKey, false) -> Player.REPEAT_MODE_ONE
                    preferences.getBoolean(queueLoopEnabledKey, true) -> Player.REPEAT_MODE_ALL
                    else -> Player.REPEAT_MODE_OFF
                }
            }
        }
    }

    override fun notification(): Notification? {
        val inParty = it.vfsfitvnm.vimusic.together.WestTogether.active
        if (player.currentMediaItem == null && !inParty) return null

        val playIntent = Action.play.pendingIntent
        val pauseIntent = Action.pause.pendingIntent
        val nextIntent = Action.next.pendingIntent
        val prevIntent = Action.previous.pendingIntent

        val mediaMetadata = player.mediaMetadata

        val builder = if (isAtLeastAndroid8) {
            Notification.Builder(applicationContext, NotificationChannelId)
        } else {
            Notification.Builder(applicationContext)
        }
            .setContentTitle(mediaMetadata.title ?: "WEST Together")
            .setContentText(if (inParty) "Listening together" else mediaMetadata.artist)
            .setSubText(player.playerError?.message)
            .setLargeIcon(bitmapProvider.bitmap)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSmallIcon(player.playerError?.let { R.drawable.alert_circle }
                ?: R.drawable.app_icon)
            .setOngoing(inParty)
            .setContentIntent(activityPendingIntent<MainActivity>(
                flags = PendingIntent.FLAG_UPDATE_CURRENT
            ) {
                putExtra("expandPlayerBottomSheet", true)
            })
            .setDeleteIntent(broadCastPendingIntent<NotificationDismissReceiver>())
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setStyle(
                Notification.MediaStyle()
                    .setShowActionsInCompactView(0, 1, 2)
                    .setMediaSession(mediaSession.sessionToken)
            )
            .addAction(R.drawable.play_skip_back, "Skip back", prevIntent)
            .addAction(
                if (player.shouldBePlaying) R.drawable.pause else R.drawable.play,
                if (player.shouldBePlaying) "Pause" else "Play",
                if (player.shouldBePlaying) pauseIntent else playIntent
            )
            .addAction(R.drawable.play_skip_forward, "Skip forward", nextIntent)

        bitmapProvider.load(mediaMetadata.artworkUri) { bitmap ->
            maybeShowSongCoverInLockScreen()
            notificationManager?.notify(NotificationId, builder.setLargeIcon(bitmap).build())
        }

        return builder.build()
    }

    /**
     * First-time YouTube playback consent needs one user tap. Surface the
     * Google consent screen as a notification instead of failing silently.
     */
    private fun notifyConsentRequired(intent: Intent?) {
        if (intent == null || destroyed) return
        val pendingIntent = PendingIntent.getActivity(
            this,
            AuthNotificationId,
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        // The channel-based builder needs Android 8; mirror notification().
        val builder = if (isAtLeastAndroid8) {
            Notification.Builder(applicationContext, NotificationChannelId)
        } else {
            Notification.Builder(applicationContext)
        }
        val notice = builder
            .setContentTitle("Finish Google sign-in")
            .setContentText("Tap once so WEST can play restricted songs with your account")
            .setSmallIcon(R.drawable.alert_circle)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        notificationManager?.notify(AuthNotificationId, notice)
    }

    private fun createNotificationChannel() {
        notificationManager = getSystemService()

        if (!isAtLeastAndroid8) return

        notificationManager?.run {
            if (getNotificationChannel(NotificationChannelId) == null) {
                createNotificationChannel(
                    NotificationChannel(
                        NotificationChannelId,
                        "Now playing",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setSound(null, null)
                        enableLights(false)
                        enableVibration(false)
                    }
                )
            }

            if (getNotificationChannel(SleepTimerNotificationChannelId) == null) {
                createNotificationChannel(
                    NotificationChannel(
                        SleepTimerNotificationChannelId,
                        "Sleep timer",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setSound(null, null)
                        enableLights(false)
                        enableVibration(false)
                    }
                )
            }
        }
    }

    private fun createCacheDataSource(): DataSource.Factory {
        return CacheDataSource.Factory().setCache(cache).apply {
            setUpstreamDataSourceFactory(
                DefaultHttpDataSource.Factory()
                    .setConnectTimeoutMs(30000)
                    .setReadTimeoutMs(16000)
                    .setUserAgent("Mozilla/5.0 (Windows NT 10.0; rv:91.0) Gecko/20100101 Firefox/91.0")
            )
        }
    }

    // Read at most one existing cache chunk via the normal audio resolver.
    // No extra player/audio output, and no speculative playlist downloads.
    private suspend fun warmPartyNext(id: String) = withContext(Dispatchers.IO) {
        val limit = 2L * 1024 * 1024
        if (destroyed || cache.getCachedLength(id, 0L, limit) >= limit) return@withContext
        val source = createDataSourceFactory().createDataSource()
        try {
            source.open(DataSpec.Builder().setUri(id).setKey(id).setLength(limit).build())
            val buffer = ByteArray(32 * 1024)
            var remaining = limit
            while (remaining > 0 && !destroyed) {
                currentCoroutineContext().ensureActive()
                val read = source.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (read <= 0) break
                remaining -= read
            }
        } finally { runCatching { source.close() } }
    }

    private fun createDataSourceFactory(): DataSource.Factory {
        val chunkLength = 512 * 1024L * 4
        val ringBuffer = RingBuffer<Triple<String, Uri, Long>?>(2) { null }

        // googlevideo URLs embed their own expiry (expire=<unix seconds>).
        // Handing an expired URL back from the ring buffer would fail every
        // retry of the same song, so only serve entries that are still valid
        // with a five minute safety margin.
        fun cachedStreamUrl(videoId: String): Uri? {
            for (index in 0 until ringBuffer.size) {
                val entry = ringBuffer.getOrNull(index) ?: continue
                if (entry.first == videoId && entry.third > System.currentTimeMillis() + 300_000L) {
                    return entry.second
                }
            }
            return null
        }

        fun streamUrlExpiry(url: String): Long =
            Regex("[?&]expire=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()?.times(1000L) ?: 0L

        return ResolvingDataSource.Factory(createCacheDataSource()) { dataSpec ->
            val videoId = dataSpec.key ?: error("A key must be set")

            // The final cached segment can be shorter than the normal network chunk.
            val cachedBytes = cache.getCachedLength(videoId, dataSpec.position, Long.MAX_VALUE - dataSpec.position)
            val remaining = if (cachedBytes > 0) Database.knownContentLength(videoId)?.minus(dataSpec.position) else null
            if (remaining != null && remaining > 0 && cachedBytes >= remaining) {
                val length = if (dataSpec.length > 0) minOf(remaining, dataSpec.length) else remaining
                dataSpec.subrange(0, length)
            } else if (cachedBytes >= chunkLength) {
                dataSpec
            } else {
                val cachedUrl = cachedStreamUrl(videoId)
                if (cachedUrl != null) {
                    dataSpec.withUri(cachedUrl)
                } else {
                        val urlResult = runBlocking(Dispatchers.IO) {
                            Innertube.player(PlayerBody(videoId = videoId))
                        }?.mapCatching { body ->
                            val responseVideoId = body.videoDetails?.videoId
                            if (responseVideoId != null && responseVideoId != videoId) {
                                throw VideoIdMismatchException()
                            }

                            when (val status = body.playabilityStatus?.status) {
                                "OK" -> body.streamingData?.highestQualityFormat?.let { format ->
                                    val mediaItem = runBlocking(Dispatchers.Main) {
                                        player.findNextMediaItemById(videoId)
                                    }

                                    if (mediaItem?.mediaMetadata?.extras?.getString("durationText") == null) {
                                        format.approxDurationMs?.div(1000)
                                            ?.let(DateUtils::formatElapsedTime)?.removePrefix("0")
                                            ?.let { durationText ->
                                                mediaItem?.mediaMetadata?.extras?.putString(
                                                    "durationText",
                                                    durationText
                                                )
                                                Database.updateDurationText(videoId, durationText)
                                            }
                                    }

                                    query {
                                        mediaItem?.let(Database::insert)

                                        Database.insert(
                                            it.vfsfitvnm.vimusic.models.Format(
                                                songId = videoId,
                                                itag = format.itag,
                                                mimeType = format.mimeType,
                                                bitrate = format.bitrate,
                                                loudnessDb = body.playerConfig?.audioConfig?.normalizedLoudnessDb,
                                                contentLength = format.contentLength,
                                                lastModified = format.lastModified
                                            )
                                        )
                                    }

                                    android.util.Log.i("PlayerService", "Resolved playable stream for videoId=$videoId itag=${format.itag} mimeType=${format.mimeType} url=${format.url?.take(60)}")
                                    format.url
                                } ?: throw PlayableFormatNotFoundException()

                                "UNPLAYABLE" -> {
                                    android.util.Log.e("PlayerService", "Video $videoId is UNPLAYABLE")
                                    throw UnplayableException()
                                }
                                "LOGIN_REQUIRED" -> {
                                    android.util.Log.e("PlayerService", "Video $videoId returned LOGIN_REQUIRED")
                                    throw LoginRequiredException()
                                }
                                else -> {
                                    android.util.Log.e("PlayerService", "Video $videoId playability status: $status")
                                    throw PlaybackException(
                                        status,
                                        null,
                                        PlaybackException.ERROR_CODE_REMOTE_ERROR
                                    )
                                }
                            }
                        }

                        urlResult?.getOrThrow()?.let { url ->
                            ringBuffer.append(Triple(videoId, url.toUri(), streamUrlExpiry(url)))
                            dataSpec.withUri(url.toUri())
                                .subrange(dataSpec.uriPositionOffset, chunkLength)
                        } ?: throw PlaybackException(
                            null,
                            urlResult?.exceptionOrNull(),
                            PlaybackException.ERROR_CODE_REMOTE_ERROR
                        )
                }
            }
        }
    }

    private fun createMediaSourceFactory(): MediaSource.Factory {
        return DefaultMediaSourceFactory(createDataSourceFactory(), createExtractorsFactory())
    }

    private fun createExtractorsFactory(): ExtractorsFactory {
        return ExtractorsFactory {
            arrayOf(MatroskaExtractor(), FragmentedMp4Extractor())
        }
    }

    private fun createRendersFactory(): RenderersFactory {
        val audioSink = DefaultAudioSink.Builder()
            .setAudioCapabilities(AudioCapabilities.getCapabilities(this))
            .setEnableFloatOutput(false)
            .setEnableAudioTrackPlaybackParams(false)
            .setOffloadMode(DefaultAudioSink.OFFLOAD_MODE_DISABLED)
            .setAudioProcessorChain(
                DefaultAudioProcessorChain(
                    arrayOf(studioProcessor),
                    SilenceSkippingAudioProcessor(2_000_000L, 20_000L, 256),
                    SonicAudioProcessor()
                )
            )
            .build()

        return RenderersFactory { handler: Handler?, _, audioListener: AudioRendererEventListener?, _, _ ->
            arrayOf(
                MediaCodecAudioRenderer(
                    this,
                    MediaCodecSelector.DEFAULT,
                    handler,
                    audioListener,
                    audioSink
                )
            )
        }
    }

    inner class Binder : AndroidBinder() {
        internal fun subscribeStudioMeter() = studioProcessor.subscribeMeter()
        internal fun unsubscribeStudioMeter() = studioProcessor.unsubscribeMeter()
        internal fun studioMeterSnapshot(): FloatArray? = studioProcessor.meterSnapshot()

        val player: ExoPlayer
            get() = this@PlayerService.player

        val cache: Cache
            get() = this@PlayerService.cache

        val mediaSession
            get() = this@PlayerService.mediaSession

        val sleepTimerMillisLeft: StateFlow<Long?>?
            get() = timerJob?.millisLeft

        private var radioJob: Job? = null

        var isLoadingRadio by mutableStateOf(false)
            internal set

        /**
         * A single song starts immediately. Only seed-related tracks or an
         * explicit collection are preloaded ahead of radio recommendations.
         */
        fun skipToNextOrDiscover() {
            if (it.vfsfitvnm.vimusic.together.WestTogether.active) {
                it.vfsfitvnm.vimusic.together.WestTogether.control("next")
                return
            }
            if (player.mediaItemCount > 1 && player.hasNextMediaItem()) {
                // Record explicit early Next actions, not pauses or buffering.
                if (player.currentPosition in 0L..15_000L && player.duration > 30_000L) {
                    player.currentMediaItem?.mediaId?.let { id ->
                        earlySkipIds.remove(id)
                        earlySkipIds.add(id)
                        if (earlySkipIds.size > 80) earlySkipIds.remove(earlySkipIds.first())
                    }
                }
                pendingSmartSkipGeneration = null
                player.forceSeekToNext()
                return
            }
            if (player.currentMediaItem == null ||
                !preferences.getBoolean(smartContinueEnabledKey, true)) return
            // The user wants to skip now: if a network request is already running,
            // keep exactly one pending skip instead of launching duplicate requests.
            if (isLoadingRadio || radioRefillJob?.isActive == true) {
                pendingSmartSkipGeneration = radioGeneration
                return
            }
            if (radio != null) {
                pendingSmartSkipGeneration = radioGeneration
                maybeProcessRadio()
                return
            }
            val currentId = player.currentMediaItem?.mediaId ?: return
            setupRadio(NavigationEndpoint.Endpoint.Watch(videoId = currentId))
            pendingSmartSkipGeneration = radioGeneration
        }

        fun playSearchResult(selected:MediaItem,results:List<MediaItem>) {
            playSmartQueue(selected,results)
            if(player.currentMediaItem?.mediaId==selected.mediaId &&
                !preferences.getBoolean(it.vfsfitvnm.vimusic.utils.pauseSearchHistoryKey,false)) {
                if(player.isPlaying) it.vfsfitvnm.vimusic.ui.screens.search.SearchPlays.record(preferences,selected)
                else pendingSearch=selected
            }
        }

        fun playSmartQueue(selected: MediaItem, results: List<MediaItem> = emptyList(), preserveOrder: Boolean = false) {
            pendingSearch=null
            stopRadio()
            val smartContinue = preferences.getBoolean(smartContinueEnabledKey, true)
            fun MediaItem.queueTrack() = SmartQueueRanker.Track(
                mediaId, mediaMetadata.title?.toString().orEmpty(), mediaMetadata.artist?.toString().orEmpty()
            )
            val seed = selected.queueTrack()
            val visible = results.map { it.queueTrack() }
            val options = if (preserveOrder || !smartContinue) SmartQueueRanker.searchQueue(seed, visible)
                else SmartQueueRanker.seedQueue(seed, visible)
            val byId = (results + selected).associateBy { it.mediaId }
            val media = options.mapNotNull { byId[it.id] }
            if (media.isEmpty()) return
            player.forcePlayFromBeginning(media)
            if (preferences.getBoolean(smartContinueEnabledKey, true)) {
                setupRadio(NavigationEndpoint.Endpoint.Watch(videoId = selected.mediaId))
            }
        }

        fun setBitmapListener(listener: ((Bitmap?) -> Unit)?) {
            bitmapProvider.listener = listener
        }

        fun startSleepTimer(delayMillis: Long) {
            timerJob?.cancel()

            timerJob = coroutineScope.timer(delayMillis) {
                val notification = NotificationCompat
                    .Builder(this@PlayerService, SleepTimerNotificationChannelId)
                    .setContentTitle("Sleep timer ended")
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(true)
                    .setSmallIcon(R.drawable.app_icon)
                    .build()

                notificationManager?.notify(SleepTimerNotificationId, notification)

                stopSelf()
                exitProcess(0)
            }
        }

        fun cancelSleepTimer() {
            timerJob?.cancel()
            timerJob = null
        }

        fun setupRadio(endpoint: NavigationEndpoint.Endpoint.Watch?) =
            startRadio(endpoint = endpoint, justAdd = true)

        fun playRadio(endpoint: NavigationEndpoint.Endpoint.Watch?) =
            startRadio(endpoint = endpoint, justAdd = false)

        private fun startRadio(endpoint: NavigationEndpoint.Endpoint.Watch?, justAdd: Boolean) {
            stopRadio()
            if (endpoint == null || (endpoint.videoId == null && endpoint.playlistId == null && endpoint.playlistSetVideoId == null)) return
            if (justAdd && !preferences.getBoolean(smartContinueEnabledKey, true)) return
            val source = YouTubeRadio(
                endpoint.videoId, endpoint.playlistId, endpoint.playlistSetVideoId, endpoint.params
            )
            val generation = radioGeneration
            isLoadingRadio = true
            radioJob = coroutineScope.launch(Dispatchers.Main) {
                try {
                    val page = source.process()
                    if (generation != radioGeneration) return@launch
                    val items = if (justAdd) rankedRadioMedia(page) else {
                        page.filter { it.mediaId.isNotBlank() }.distinctBy { it.mediaId }
                    }
                    if (generation != radioGeneration) return@launch
                    if (justAdd) {
                        if (items.isNotEmpty()) player.addMediaItems(items)
                    } else if (items.isNotEmpty()) {
                        player.forcePlayFromBeginning(items)
                    }
                    radio = source.takeIf { items.isNotEmpty() }
                    maybeConsumePendingSmartSkip(generation)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (generation == radioGeneration) radio = null
                } finally {
                    if (generation == radioGeneration) isLoadingRadio = false
                }
            }
        }

        fun stopRadio() {
            radioGeneration++
            pendingSmartSkipGeneration = null
            isLoadingRadio = false
            radioJob?.cancel()
            radioRefillJob?.cancel()
            radio = null
        }
    }

    private class SessionCallback(
        private val player: Player,
        private val coroutineScope: CoroutineScope,
        private val onNext: () -> Unit
    ) : MediaSession.Callback() {
        override fun onPlay() = player.play()
        override fun onPause() = player.pause()
        override fun onSkipToPrevious() = runCatching(player::forceSeekToPrevious).let { }
        override fun onSkipToNext() = runCatching(onNext).let { }
        override fun onSeekTo(pos: Long) = player.seekTo(pos)
        override fun onStop() = player.pause()
        override fun onRewind() = player.seekToDefaultPosition()
        override fun onSkipToQueueItem(id: Long) = runCatching { player.seekToDefaultPosition(id.toInt()) }.let { }

        // Voice search ("play ... on WEST", MissingOnPlayFromSearch): play the
        // best library match for the query; a blank query resumes playback or
        // starts the most-played songs. Results come from the local library
        // only, exactly like the in-app search.
        override fun onPlayFromSearch(query: String?, extras: Bundle?) {
            val search = query?.trim().orEmpty()

            coroutineScope.launch {
                val songs = if (search.isEmpty()) {
                    Database.songsByPlayTimeDesc().first().take(50)
                } else {
                    Database.search("%$search%").first().take(50)
                }

                withContext(Dispatchers.Main) {
                    if (songs.isEmpty()) {
                        player.play()
                    } else {
                        player.forcePlayFromBeginning(songs.map(Song::asMediaItem))
                    }
                }
            }
        }
    }

    private class NotificationActionReceiver(
        private val player: Player,
        private val onNext: () -> Unit
    ) : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Action.pause.value -> player.pause()
                Action.play.value -> player.play()
                Action.next.value -> onNext()
                Action.previous.value -> player.forceSeekToPrevious()
            }
        }
    }

    class NotificationDismissReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!it.vfsfitvnm.vimusic.together.WestTogether.active) context.stopService(context.intent<PlayerService>())
        }
    }

    @JvmInline
    private value class Action(val value: String) {
        context(Context)
        val pendingIntent: PendingIntent
            get() = PendingIntent.getBroadcast(
                this@Context,
                100,
                Intent(value).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT.or(if (isAtLeastAndroid6) PendingIntent.FLAG_IMMUTABLE else 0)
            )

        companion object {
            val pause = Action("it.vfsfitvnm.vimusic.pause")
            val play = Action("it.vfsfitvnm.vimusic.play")
            val next = Action("it.vfsfitvnm.vimusic.next")
            val previous = Action("it.vfsfitvnm.vimusic.previous")
        }
    }

    private companion object {
        const val NotificationId = 1001
        const val NotificationChannelId = "default_channel_id"

        const val SleepTimerNotificationId = 1002
        const val SleepTimerNotificationChannelId = "sleep_timer_channel_id"

        const val AuthNotificationId = 1003
    }
}
