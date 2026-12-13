package it.vfsfitvnm.vimusic.ui.screens.spotify

import it.vfsfitvnm.vimusic.spotify.SpotifyMatch
import it.vfsfitvnm.vimusic.spotify.SpotifyAccount
import it.vfsfitvnm.vimusic.spotify.SpotifyCollection
import it.vfsfitvnm.compose.persist.persist
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import it.vfsfitvnm.vimusic.ui.components.themed.BrowseBackdrop
import it.vfsfitvnm.vimusic.ui.components.themed.DetailAction
import it.vfsfitvnm.vimusic.ui.styling.detailSurface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import it.vfsfitvnm.vimusic.ui.components.themed.HeaderIconButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.vfsfitvnm.compose.routing.Route0
import it.vfsfitvnm.compose.routing.RouteHandler
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.internal
import it.vfsfitvnm.vimusic.models.Playlist
import it.vfsfitvnm.vimusic.models.SongPlaylistMap
import it.vfsfitvnm.vimusic.spotify.SpotifyImportTrack
import it.vfsfitvnm.vimusic.spotify.SpotifyImporter
import it.vfsfitvnm.vimusic.ui.components.themed.SecondaryTextButton
import it.vfsfitvnm.vimusic.ui.screens.globalRoutes
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.asMediaItem
import it.vfsfitvnm.vimusic.utils.medium
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import java.util.concurrent.Callable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val spotifyImportRoute = Route0("spotifyImportRoute")

/** Public links and read-only account imports share the same matching pipeline.
 * Account imports always stop for review before saving to the active library. */
@ExperimentalFoundationApi
@ExperimentalAnimationApi
@Composable
fun SpotifyImportScreen(
    onViewPlaylist: (Long) -> Unit,
) {
    val (colorPalette, typography) = LocalAppearance.current
    val scope = rememberCoroutineScope()
    val preferences = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("spotify_versions" + it.vfsfitvnm.vimusic.LibraryProfile.suffix, 0)
    fun versionKey(track: SpotifyImportTrack, language: String?): String =
        org.json.JSONArray(listOf(track.artist.trim().lowercase(java.util.Locale.ROOT),
            track.title.trim().lowercase(java.util.Locale.ROOT), language.orEmpty().trim().lowercase(java.util.Locale.ROOT))).toString()
    var rememberVersion by rememberSaveable { mutableStateOf(true) }

    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var likedImport by persist("spotify/liked", false)
    var collectionPage by rememberSaveable { mutableStateOf(0) }

    var link by rememberSaveable { mutableStateOf("") }
    var selectedLanguage by rememberSaveable { mutableStateOf("No Preference") }
    var customLanguageInput by rememberSaveable { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var failed by rememberSaveable { mutableStateOf(false) }
    var progressDone by rememberSaveable { mutableStateOf(0) }
    var progressTotal by rememberSaveable { mutableStateOf(0) }
    var result by persist<ImportResult?>("spotify/result")
    var draft by persist<List<SpotifyMatch>?>("spotify/review")
    var draftName by persist("spotify/name", "")
    var draftLanguage by persist<String?>("spotify/language")
    var importJob by remember { mutableStateOf<Job?>(null) }

    suspend fun finish(rows: List<SpotifyMatch>) {
        val songs = rows.mapNotNull { it.selected }.distinctBy { it.key }
        require(songs.isNotEmpty()) { "Select at least one track to import" }
        withContext(kotlinx.coroutines.NonCancellable) {
            val playlistId = withContext(Dispatchers.IO) {
                Database.internal.runInTransaction(
                    Callable {
                        val id1 = Database.insert(Playlist(name = draftName))
                        if (likedImport) {
                            val now = System.currentTimeMillis()
                            songs.forEachIndexed { index, song ->
                                Database.insert(song.asMediaItem)
                                Database.internal.openHelper.writableDatabase.execSQL(
                                    "UPDATE Song SET likedAt=? WHERE id=? AND likedAt IS NULL",
                                    arrayOf<Any>(now - index, song.key))
                            }
                        }
                        songs
                            .map { it.asMediaItem }
                            .onEach(Database::insert)
                            .mapIndexed { index, mediaItem ->
                                SongPlaylistMap(
                                    songId = mediaItem.mediaId,
                                    playlistId = id1,
                                    position = index
                                )
                            }
                            .let(Database::insertSongPlaylistMaps)
                        id1
                    }
                )
            }
            result = ImportResult(
                playlistId = playlistId,
                playlistName = draftName,
                totalTracks = rows.size,
                matchedCount = songs.size,
                unmatched = rows.filter { it.selected == null }.map { it.track },
            )
            draft = null
            status = null
        }
    }

    fun reviewAction(retry: Boolean) {
        val rows = draft ?: return
        working = true
        importJob = scope.launch {
            try {
                if (retry) {
                    val pending = rows.indices.filter { rows[it].selected == null && !rows[it].skipped }
                    val matches = SpotifyImporter.resolveToSongs(pending.map { rows[it].track }, draftLanguage, { preferences.getString(versionKey(it, draftLanguage), null) }) { _, _ -> }
                    draft = rows.toMutableList().apply { pending.forEachIndexed { i, index -> this[index] = matches[i] } }
                } else finish(rows)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = e.message ?: "Import failed" }
            finally { working = false }
        }
    }

    fun start(source: SpotifyCollection? = null) {
        val id = SpotifyImporter.extractPlaylistId(link)
        if (source == null && id == null) {
            status = "Not a valid Spotify playlist link"
            failed = true
            return
        }
        val effectiveLanguage = if (selectedLanguage == "Manual / Other") {
            customLanguageInput.trim().ifBlank { null }
        } else {
            selectedLanguage
        }
        importJob = scope.launch {
            working = true
            failed = false
            progressDone = 0
            progressTotal = 0
            status = "Fetching playlist…"
            try {
                val (name, tracks) = if (source == null) SpotifyImporter.fetchPlaylistTracks(requireNotNull(id))
                    else source.name to SpotifyAccount.tracks(source)
                likedImport = source?.liked == true
                require(tracks.isNotEmpty()) { "No importable songs in this selection." }
                draftName = name
                draftLanguage = effectiveLanguage
                val rows = SpotifyImporter.resolveToSongs(tracks, effectiveLanguage, { preferences.getString(versionKey(it, effectiveLanguage), null) }) { done, total ->
                    progressDone = done
                    progressTotal = total
                    status = "Matching tracks ($done/$total)…"
                }
                require(rows.isNotEmpty()) { "This playlist has no readable tracks" }
                draft = rows
                status = null
                if (source == null && rows.all { it.selected != null }) finish(rows)
            } catch (e: CancellationException) {
                status = null
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Import failed"
                failed = true
            } finally {
                working = false
            }
        }
    }

    RouteHandler(listenToGlobalEmitter = true) {
        globalRoutes()

        host {
            Box(Modifier.fillMaxSize()) {
                BrowseBackdrop(Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(colorPalette.background0.copy(alpha = .34f)))
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            LocalPlayerAwareWindowInsets.current
                                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical)
                                .asPaddingValues()
                        )
                        .clip(RoundedCornerShape(0.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailAction("Back", R.drawable.chevron_back, onClick = pop)
                        BasicText("Import from Spotify", style = typography.l.semiBold, modifier = Modifier.weight(1f))
                    }
                    if (result == null && draft == null) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .background(colorPalette.detailSurface)
                            .border(1.dp, colorPalette.text.copy(alpha = .10f), RoundedCornerShape(20.dp)).padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Image(painterResource(R.drawable.spotify_logo), "Spotify", Modifier.size(44.dp))
                                Image(painterResource(R.drawable.chevron_forward), null, Modifier.size(20.dp),
                                    colorFilter = ColorFilter.tint(colorPalette.textSecondary))
                                Image(painterResource(if (colorPalette.isDark) R.drawable.west_logo_wordmark_dark else R.drawable.west_logo_wordmark_light),
                                    "WEST", Modifier.width(110.dp).height(44.dp), contentScale = ContentScale.Fit)
                            }
                            BasicText("Bring your playlists over", style = typography.m.semiBold)
                            BasicText("Choose your music to find matching tracks in WEST.",
                                style = typography.xs.secondary.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                        }
                    }

                    val outcome = result
                    if (outcome != null) {
                        ImportSummary(
                            result = outcome,
                            onViewPlaylist = { onViewPlaylist(outcome.playlistId) },
                            onImportAnother = {
                                result = null
                                link = ""
                                status = null
                                failed = false
                                progressDone = 0
                                progressTotal = 0
                            }
                        )
                    } else if (draft != null) {
                        val rows = draft.orEmpty()
                        val pending = rows.indices.filter { rows[it].selected == null && !rows[it].skipped }
                        BasicText(draftName, style = typography.s.semiBold)
                        if (likedImport) BasicText("Selected songs will be added to Favourites and a Liked Songs playlist.", style = typography.xs.secondary)
                        BasicText("Review matches", style = typography.m.semiBold)
                        BasicText("${rows.count { it.selected != null }} of ${rows.size} selected", style = typography.xs.secondary)
                        val index = pending.firstOrNull()
                        if (index != null) {
                            val row = rows[index]
                            BasicText("${row.track.title} · ${row.track.artist}", style = typography.s.semiBold)
                            if (row.candidates.isEmpty()) BasicText("No candidates found", style = typography.xs.secondary)
                            if (row.candidates.isNotEmpty()) SecondaryTextButton(
                                if (rememberVersion) "Remember choice: on" else "Remember choice: off",
                                onClick = { rememberVersion = !rememberVersion })
                            row.candidates.forEach { candidate ->
                                val label = listOfNotNull(candidate.info?.name,
                                    candidate.authors?.joinToString(", ") { it.name.orEmpty() }, candidate.durationText).joinToString(" · ")
                                SecondaryTextButton(label, enabled = !working, onClick = {
                                    val key = versionKey(row.track, draftLanguage)
                                    preferences.edit().apply {
                                        if (rememberVersion) putString(key, candidate.key) else remove(key)
                                    }.apply()
                                    draft = rows.toMutableList().apply { this[index] = row.copy(selected = candidate) }
                                })
                            }
                            SecondaryTextButton("Skip this track", enabled = !working, onClick = {
                                draft = rows.toMutableList().apply { this[index] = row.copy(skipped = true) }
                            })
                            SecondaryTextButton(if (working) "Working…" else "Retry pending (${pending.size})",
                                enabled = !working, onClick = { reviewAction(true) })
                        }
                        SecondaryTextButton("Import selected tracks", enabled = !working && rows.any { it.selected != null },
                            onClick = { reviewAction(false) })
                        SecondaryTextButton("Start over", enabled = !working, onClick = { draft = null; status = null })
                        status?.let { BasicText(it, style = typography.xs.secondary) }
                    } else {
                        var resetChoices by remember { mutableStateOf(false) }
                        if (preferences.all.isNotEmpty()) SecondaryTextButton("Reset remembered versions", onClick = { resetChoices = true })
                        if (resetChoices) it.vfsfitvnm.vimusic.ui.components.themed.ConfirmationDialog(
                            text = "Forget all saved song versions?", confirmText = "Reset",
                            onDismiss = { resetChoices = false }, onConfirm = { preferences.edit().clear().apply(); resetChoices = false })
                        if (SpotifyAccount.configured) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                .background(colorPalette.detailSurface).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val choices = SpotifyAccount.collections
                                BasicText("Spotify account", style = typography.s.semiBold)
                                if (choices.isEmpty()) {
                                    BasicText("Read your own playlists and Liked Songs for this session. Only selected track searches go to the music catalogue.", style = typography.xs.secondary)
                                    SecondaryTextButton(if (SpotifyAccount.busy) "Connecting…" else "Connect Spotify",
                                        enabled = !working && !SpotifyAccount.busy, onClick = {
                                            collectionPage = 0
                                            SpotifyAccount.connect(context)
                                        })
                                    SpotifyAccount.message?.let { BasicText(it, style = typography.xs.secondary) }
                                } else {
                                    BasicText("Choose a collection to match. Local files and podcasts are excluded.", style = typography.xs.secondary)
                                    val page = collectionPage.coerceIn(0, choices.lastIndex / 6)
                                    choices.drop(page * 6).take(6).forEach { source ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            BasicText(source.name, style = typography.s.semiBold, maxLines = 2,
                                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                                    .clickable(enabled = !working) { start(source) }.padding(vertical = 14.dp))
                                            SecondaryTextButton("Open", onClick = {
                                                runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(source.url))) }
                                            })
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (page > 0) SecondaryTextButton("Previous", onClick = { collectionPage = page - 1 })
                                        if ((page + 1) * 6 < choices.size) SecondaryTextButton("Next", onClick = { collectionPage = page + 1 })
                                    }
                                    SecondaryTextButton("Disconnect Spotify", enabled = !working, onClick = { SpotifyAccount.disconnect() })
                                }
                            }
                        }
                        BasicText("01 · Playlist link", style = typography.s.semiBold)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) {
                        BasicTextField(
                            value = link,
                            onValueChange = {
                                link = it
                                if (failed) {
                                    status = null
                                    failed = false
                                }
                            },
                            textStyle = typography.xs.semiBold.copy(color = colorPalette.text),
                            singleLine = true,
                            enabled = !working,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { if (SpotifyImporter.extractPlaylistId(link) != null && !working) start() }
                            ),
                            cursorBrush = SolidColor(colorPalette.text),
                            decorationBox = { innerTextField ->
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colorPalette.detailSurface)
                                        .padding(all = 16.dp)
                                ) {
                                    if (link.isEmpty()) {
                                        BasicText(
                                            text = "Spotify playlist link",
                                            style = typography.xs.semiBold.secondary,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )

                            }
                            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(colorPalette.detailSurface)
                                .clickable(enabled = !working) {
                                    clipboard.getText()?.text?.trim()?.let { link = it; failed = false; status = null }
                                }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center) {
                                BasicText("Paste", style = typography.xs.semiBold.copy(color = colorPalette.accent))
                            }
                            if (link.isNotBlank()) HeaderIconButton(icon = R.drawable.close, color = colorPalette.textSecondary,
                                enabled = !working, onClick = { link = ""; status = null; failed = false })
                        }

                        var languageExpanded by rememberSaveable { mutableStateOf(false) }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(colorPalette.detailSurface).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth().clickable(enabled = !working) { languageExpanded = !languageExpanded }
                                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    BasicText("02 · Language preference", style = typography.xs.secondary)
                                    BasicText(selectedLanguage, style = typography.s.semiBold)
                                }
                                Image(painterResource(if (languageExpanded) R.drawable.chevron_up else R.drawable.chevron_down),
                                    contentDescription = if (languageExpanded) "Collapse languages" else "Choose language",
                                    modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colorPalette.textSecondary))
                            }
                            if (languageExpanded) SpotifyImporter.IMPORT_LANGUAGES.chunked(3).forEach { rowLanguages ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    rowLanguages.forEach { language ->
                                        val selected = language == selectedLanguage
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) colorPalette.accent else colorPalette.background2)
                                            .clickable(enabled = !working) { selectedLanguage = language; languageExpanded = false }
                                            .heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center) {
                                            BasicText(language, style = typography.xxs.semiBold.copy(
                                                color = if (selected) colorPalette.onAccent else colorPalette.text),
                                                maxLines = 2)
                                        }
                                    }
                                    repeat(3 - rowLanguages.size) { Box(Modifier.weight(1f)) }
                                }
                            }
                        }

                        if (selectedLanguage == "Manual / Other") {
                            BasicTextField(
                                value = customLanguageInput,
                                onValueChange = { customLanguageInput = it },
                                textStyle = typography.xs.semiBold.copy(color = colorPalette.text),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                cursorBrush = SolidColor(colorPalette.text),
                                decorationBox = { innerTextField ->
                                    Box(
                                        contentAlignment = Alignment.CenterStart,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colorPalette.detailSurface)
                                            .padding(all = 16.dp)
                                    ) {
                                        if (customLanguageInput.isEmpty()) {
                                            BasicText(
                                                text = "Type a language",
                                                style = typography.xs.semiBold.secondary
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }

                        val currentStatus = status
                        if (currentStatus != null || working) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(colorPalette.detailSurface).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                BasicText(currentStatus ?: "Importing playlist…",
                                    style = typography.xs.semiBold.copy(color = if (failed) colorPalette.red else colorPalette.text))
                                if (working && progressTotal > 0) {
                                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                        .background(colorPalette.background2)) {
                                        Box(Modifier.fillMaxWidth((progressDone.toFloat() / progressTotal).coerceIn(0f, 1f))
                                            .height(6.dp).background(colorPalette.accent))
                                    }
                                    BasicText("$progressDone of $progressTotal tracks", style = typography.xxs.secondary)
                                }
                            }
                        }

                        val canImport = working || SpotifyImporter.extractPlaylistId(link) != null
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (canImport) colorPalette.accent else colorPalette.background2)
                            .clickable(enabled = canImport) { if (working) importJob?.cancel() else start() }
                            .heightIn(min = 52.dp).padding(12.dp), contentAlignment = Alignment.Center) {
                            BasicText(if (working) "Cancel import" else "Import playlist",
                                style = typography.s.semiBold.copy(
                                    color = if (canImport) colorPalette.onAccent else colorPalette.textDisabled))
                        }
                        if (link.isNotBlank() && !canImport && !working) BasicText(
                            "Enter a public Spotify playlist link", style = typography.xxs.secondary)
                        BasicText("Public links work without Spotify login", style = typography.xxs.secondary,
                            modifier = Modifier.align(Alignment.CenterHorizontally))

                    }
                }
            }
        }
    }
}

/** What a finished import produced, shown in place of the form. */
private data class ImportResult(
    val playlistId: Long,
    val playlistName: String,
    val totalTracks: Int,
    val matchedCount: Int,
    val unmatched: List<SpotifyImportTrack>,
)

@Composable
private fun ImportSummary(
    result: ImportResult,
    onViewPlaylist: () -> Unit,
    onImportAnother: () -> Unit,
) {
    val (colorPalette, typography) = LocalAppearance.current

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(colorPalette.detailSurface).padding(16.dp)
    ) {
        Image(painterResource(R.drawable.checkmark), "Import complete", Modifier.size(30.dp),
            colorFilter = ColorFilter.tint(colorPalette.accent))
        BasicText(
            text = "Imported \"${result.playlistName}\"",
            style = typography.s.semiBold.copy(color = colorPalette.text)
        )

        BasicText(
            text = "${result.matchedCount} of ${result.totalTracks} tracks matched and imported",
            style = typography.xxs.medium.copy(color = colorPalette.textSecondary)
        )

        if (result.unmatched.isNotEmpty()) {
            BasicText(
                text = "Left out of this import: ${result.unmatched.size} " +
                    if (result.unmatched.size == 1) "track" else "tracks",
                style = typography.xxs.medium.copy(color = colorPalette.textSecondary)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colorPalette.detailSurface)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                result.unmatched.forEach { track ->
                    BasicText(
                        text = if (track.artist.isBlank()) track.title else "${track.title} · ${track.artist}",
                        style = typography.xxs.secondary
                    )
                }
            }
        } else {
            BasicText(
                text = "All tracks matched.",
                style = typography.xxs.medium.copy(color = colorPalette.textSecondary)
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            SecondaryTextButton(
                text = "View playlist",
                onClick = onViewPlaylist,
                modifier = Modifier.weight(1f)
            )
            SecondaryTextButton(
                text = "Import another",
                onClick = onImportAnother,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
