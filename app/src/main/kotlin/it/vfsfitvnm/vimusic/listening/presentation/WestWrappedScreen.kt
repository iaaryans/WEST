package it.vfsfitvnm.vimusic.listening.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import it.vfsfitvnm.vimusic.ui.components.themed.LocalReducedMotion
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.window.Dialog
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import it.vfsfitvnm.vimusic.ui.components.themed.browsePageColor
import it.vfsfitvnm.vimusic.ui.styling.detailSurface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toArgb
import it.vfsfitvnm.compose.persist.persist
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.listening.data.ListeningStatsRepository
import it.vfsfitvnm.vimusic.listening.domain.WrappedSummary
import it.vfsfitvnm.vimusic.listening.domain.formatListeningDuration
import it.vfsfitvnm.vimusic.listening.domain.formatPlural
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.components.themed.HeaderIconButton
import it.vfsfitvnm.vimusic.ui.components.themed.ValueSelectorDialog
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.shimmer
import it.vfsfitvnm.vimusic.utils.medium
import it.vfsfitvnm.vimusic.utils.center
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import it.vfsfitvnm.vimusic.utils.toast
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * WEST Wrapped: the annual listening summary with a shareable statistics
 * card. The card is themed from the active palette and exported as a PNG
 * entirely on-device (no third-party services).
 */
@ExperimentalFoundationApi
@ExperimentalAnimationApi
@Composable
fun WestWrappedScreen(onBack: (() -> Unit)? = null) {
    val (colorPalette, typography, thumbnailShape) = LocalAppearance.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentYear = LocalDate.now().year
    var selectedYear by rememberSaveable { mutableStateOf(currentYear) }
    var availableYears by rememberSaveable { mutableStateOf(listOf(currentYear)) }
    var showYearDialog by rememberSaveable { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }

    var wrapped by persist<WrappedSummary?>("listening/wrapped")

    LaunchedEffect(Unit) {
        ListeningStatsRepository.availableYears().collect { availableYears = it }
    }

    LaunchedEffect(selectedYear) {
        ListeningStatsRepository.wrapped(selectedYear).collect { wrapped = it }
    }

    val visibleSummary = wrapped?.takeIf { it.year == selectedYear }

    if (showYearDialog) {
        ValueSelectorDialog(
            onDismiss = { showYearDialog = false },
            title = "Wrapped year",
            selectedValue = selectedYear,
            values = availableYears,
            onValueSelected = { selectedYear = it },
            valueText = { it.toString() }
        )
    }

    Box(
        modifier = Modifier
            .background(browsePageColor(colorPalette.background0))
            .fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                .asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "header", contentType = 0) {
                InsightHeader(if (selectedYear == currentYear) "Year Preview" else "Year in Music") {
                    if (onBack != null) HeaderIconButton(icon = R.drawable.chevron_back,
                        color = colorPalette.text, onClick = onBack)
                    HeaderIconButton(
                        icon = R.drawable.calendar,
                        color = colorPalette.text,
                        onClick = { showYearDialog = true }
                    )

                    HeaderIconButton(
                        icon = R.drawable.share_social,
                        color = if (visibleSummary?.totalPlays ?: 0L > 0L && !isSharing) {
                            colorPalette.text
                        } else {
                            colorPalette.textDisabled
                        },
                        enabled = (visibleSummary?.totalPlays ?: 0L) > 0L && !isSharing,
                        onClick = {
                            val summary = visibleSummary ?: return@HeaderIconButton
                            isSharing = true
                            scope.launch {
                                try {
                                    val bitmap = WrappedShareCard.createBitmap(
                                        context = context,
                                        wrapped = summary,
                                        // The share card is a fixed-canvas PNG: its
                                        // text colors must come from the gradient
                                        // that is actually rendered, not from the
                                        // theme text colors (BUG-002).
                                        colors = WrappedCardPalette.cardColors(
                                            accent = colorPalette.accent.toArgb(),
                                            background = colorPalette.background0.toArgb(),
                                            text = colorPalette.text.toArgb(),
                                            textSecondary = colorPalette.textSecondary.toArgb(),
                                            onAccent = colorPalette.onAccent.toArgb()
                                        )
                                    )
                                    WrappedShareCard.share(context, bitmap, summary.year)
                                } catch (_: Exception) {
                                    context.toast("Could not create the share card")
                                } finally {
                                    isSharing = false
                                }
                            }
                        }
                    )
                }
            }

            item(key = "card", contentType = 1) {
                val summary = visibleSummary
                if (summary == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colorPalette.shimmer)
                    )
                } else if (summary.totalPlays == 0L) {
                    EmptyState(
                        title = "Nothing in $selectedYear",
                        text = "Listen to some music and come back for your Wrapped."
                    )
                } else {
                    WrappedCard(summary = summary)
                }
            }
        }
    }
}

// Fixed editorial colors are intentional: Wrapped has its own annual identity,
// while the surrounding page and ranking cards still follow the active theme.
private val WrapInk = Color(0xFF151321)
private val WrapWhite = Color(0xFFFFF8F5)
private val WrapLime = Color(0xFFDDFB91)
private val WrapPink = Color(0xFFFFB4D8)
private val WrapBlue = Color(0xFFB9CDFF)
private val WrapPeach = Color(0xFFFFC59F)

@Composable
private fun WrapLogo(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.west_logo_wordmark_dark), "WEST", modifier)
}

@Composable
private fun WrapGrooves(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val center = Offset(size.width * .96f, size.height * .24f)
        repeat(10) { i ->
            drawCircle(tint.copy(alpha = .17f), size.width * (.48f - i * .038f),
                center = center, style = Stroke(1.4.dp.toPx()))
        }
    }
}

@Composable
private fun WrappedCard(summary: WrappedSummary) {
    val type = LocalAppearance.current.typography
    var storyOpen by rememberSaveable(summary.year) { mutableStateOf(false) }
    if (storyOpen) WrappedStory(summary) { storyOpen = false }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF30236A), Color(0xFF713A69), WrapInk)))) {
            WrapGrooves(WrapPink, Modifier.matchParentSize())
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    WrapLogo(Modifier.width(94.dp).height(30.dp))
                    BasicText("${summary.year} EDITION", style = type.xxs.semiBold.copy(color = WrapWhite))
                }
                BasicText(if (summary.year == LocalDate.now().year) "THE YEAR SO FAR" else "YOUR YEAR IN REVIEW",
                    style = type.xxs.semiBold.copy(color = WrapPink, letterSpacing = 1.2.sp))
                BasicText("Your year.\nYour sound.", style = type.xxl.copy(color = WrapWhite,
                    fontSize = 42.sp, lineHeight = 47.sp, fontWeight = FontWeight.Bold))
                BasicText("Every song tells a story.", style = type.s.copy(color = WrapWhite))
                if (summary.topSongs.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        summary.topSongs.take(3).forEach { song ->
                            InsightArtwork(song.songId, song.thumbnailUrl, song.title ?: song.songId,
                                Modifier.weight(1f).aspectRatio(1f), song = true)
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().clip(CircleShape).background(WrapLime)
                    .clickable(onClickLabel = "Play year in review") { storyOpen = true }
                    .padding(14.dp), contentAlignment = Alignment.Center) {
                    BasicText("▶  Play year in review", style = type.s.semiBold.copy(color = WrapInk))
                }
            }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(WrapLime)
            .padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText("01 / TIME WELL SPENT", style = type.xxs.semiBold.copy(color = WrapInk))
            BasicText(formatListeningDuration(summary.totalListeningMs), style = type.xxl.copy(
                color = WrapInk, fontSize = 46.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold))
            BasicText("Of music in your year", style = type.s.copy(color = WrapInk))
            // Decorative soundwave; not a representation of measured audio.
            Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                val pattern = listOf(.22f, .54f, .36f, .82f, .48f, .96f, .67f, .30f)
                repeat(32) { i ->
                    val x = size.width * (i + .5f) / 32f
                    val half = size.height * pattern[i % pattern.size] / 2f
                    drawLine(WrapInk.copy(alpha = .65f), Offset(x, center.y - half),
                        Offset(x, center.y + half), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WrapMetric(formatPlural(summary.totalPlays, "play"), "On repeat", WrapPink, Modifier.weight(1f))
            WrapMetric(formatPlural(summary.uniqueSongs, "song"), "Unique songs", WrapBlue, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WrapMetric(formatPlural(summary.uniqueArtists, "artist"), "Your rotation", WrapPeach, Modifier.weight(1f))
            WrapMetric(summary.mostActiveMonth?.let { Month.of(it).getDisplayName(TextStyle.SHORT, Locale.ENGLISH) } ?: "—",
                "Peak month", WrapLime, Modifier.weight(1f))
        }
        WrapRhythm(summary)
        if (summary.topSongs.isNotEmpty()) WrapRankings("Top songs", "02 / YOUR SOUNDTRACK") {
            summary.topSongs.forEachIndexed { index, song ->
                WrapRank(index, song.title ?: song.songId, song.artistsText.orEmpty(),
                    formatPlural(song.playCount, "play"), song.songId, song.thumbnailUrl, song = true)
            }
        }
        if (summary.topArtists.isNotEmpty()) WrapRankings("Top artists", "03 / THE VOICES") {
            summary.topArtists.forEachIndexed { index, artist ->
                WrapRank(index, artist.name ?: artist.artistId, "", formatPlural(artist.playCount, "play"),
                    artist.artistId, artist.thumbnailUrl, artist = true)
            }
        }
        if (summary.topAlbums.isNotEmpty()) WrapRankings("Top albums", "04 / YOUR COLLECTION") {
            summary.topAlbums.forEachIndexed { index, album ->
                WrapRank(index, album.title ?: album.albumId, "", formatPlural(album.playCount, "play"),
                    album.albumId, album.thumbnailUrl)
            }
        }
        BasicText("Made from your listening on WEST.", Modifier.padding(vertical = 8.dp), style = type.xxs.secondary)
    }
}

@Composable
private fun WrapMetric(value: String, label: String, tint: Color, modifier: Modifier = Modifier) {
    val type = LocalAppearance.current.typography
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(tint).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        BasicText(label, style = type.xxs.copy(color = WrapInk))
        BasicText(value, style = type.l.copy(color = WrapInk, fontWeight = FontWeight.Bold),
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WrapRhythm(summary: WrappedSummary) {
    val type = LocalAppearance.current.typography
    val values = summary.monthlyPlayedMs.take(12)
    val peak = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF29213E))
        .padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText("Your listening rhythm", style = type.l.semiBold.copy(color = WrapWhite))
        BasicText(summary.mostActiveMonth?.let {
            Month.of(it).getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " · " +
                formatListeningDuration(summary.mostActiveMonthMs)
        } ?: "Monthly listening", style = type.xs.copy(color = WrapWhite.copy(alpha = .82f)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            values.forEachIndexed { i, value ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().height((90f * (value.toDouble() / peak).toFloat()).dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (i + 1 == summary.mostActiveMonth) WrapLime else WrapBlue.copy(alpha = .55f)))
                    }
                    BasicText(Month.of(i + 1).getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                        style = type.xxs.copy(color = WrapWhite, fontSize = 10.sp))
                }
            }
        }
    }
}

@Composable
private fun WrapRankings(title: String, caption: String, rows: @Composable () -> Unit) {
    val (palette, type) = LocalAppearance.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(palette.detailSurface)
        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(caption, style = type.xxs.semiBold.copy(color = palette.textSecondary))
        BasicText(title, style = type.l.semiBold)
        rows()
    }
}

@Composable
private fun WrapRank(index: Int, name: String, subtitle: String, detail: String, id: String,
                     url: String?, artist: Boolean = false, song: Boolean = false) {
    val (palette, type) = LocalAppearance.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        BasicText((index + 1).toString().padStart(2, '0'), Modifier.width(24.dp),
            style = type.xs.semiBold.copy(color = palette.accent))
        InsightArtwork(id, url, name, Modifier.size(if (index == 0) 60.dp else 46.dp), artist, song)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(name, style = type.xs.semiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) BasicText(subtitle, style = type.xxs.secondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(detail, style = type.xxs.secondary)
        }
    }
}

private data class WrapSlide(val title: String, val value: String, val detail: String,
    val accent: Color, val backdrop: Color, val id: String? = null, val artwork: String? = null,
    val artist: Boolean = false, val song: Boolean = false)

private fun buildWrappedStorySlides(summary: WrappedSummary): List<WrapSlide> {
    val slides = mutableListOf<WrapSlide>()
    slides.add(WrapSlide("Time well spent", formatListeningDuration(summary.totalListeningMs),
        "Your listening time this year.", WrapLime, Color(0xFF38265B)))
    slides.add(WrapSlide("On repeat", formatPlural(summary.totalPlays, "play"),
        formatPlural(summary.uniqueSongs, "unique song") + " · " + formatPlural(summary.uniqueArtists, "artist"),
        WrapPink, Color(0xFF622C50)))
    summary.topSongs.firstOrNull()?.let {
        slides.add(WrapSlide("Your top song", it.title ?: it.songId, it.artistsText.orEmpty() + " · " +
            formatPlural(it.playCount, "play"), WrapBlue, Color(0xFF25375C), it.songId, it.thumbnailUrl, song = true))
    }
    summary.topArtists.firstOrNull()?.let {
        slides.add(WrapSlide("Your top artist", it.name ?: it.artistId, formatPlural(it.playCount, "play"),
            WrapPeach, Color(0xFF583529), it.artistId, it.thumbnailUrl, artist = true))
    }
    summary.topAlbums.firstOrNull()?.let {
        slides.add(WrapSlide("Your top album", it.title ?: it.albumId, formatPlural(it.playCount, "play"),
            WrapPink, Color(0xFF4E295B), it.albumId, it.thumbnailUrl))
    }
    summary.mostActiveMonth?.let {
        slides.add(WrapSlide("Your peak month", Month.of(it).getDisplayName(TextStyle.FULL, Locale.ENGLISH),
            formatListeningDuration(summary.mostActiveMonthMs) + " listened", WrapLime, Color(0xFF254A40)))
    }
    slides.add(WrapSlide(if (summary.year == LocalDate.now().year) "The story continues" else "That's a wrap",
        summary.year.toString(), "Every play. Every memory.", WrapBlue, Color(0xFF30275D)))
    return slides
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun WrappedStory(summary: WrappedSummary, close: () -> Unit) {
    val type = LocalAppearance.current.typography
    val reduced = LocalReducedMotion.current
    val slides: List<WrapSlide> = remember(summary) { buildWrappedStorySlides(summary) }
    var index by rememberSaveable(summary.year) { mutableStateOf(0) }
    val page = index.coerceIn(slides.indices)
    val slide = slides[page]
    var paused by rememberSaveable { mutableStateOf(reduced) }
    var elapsed by remember(page) { mutableStateOf(0f) }
    LaunchedEffect(page, paused, slides.size, reduced) {
        if (paused || reduced) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (elapsed < 14_000f) {
            val now = withFrameNanos { it }
            elapsed += ((now - previous) / 1_000_000f).coerceAtMost(100f)
            previous = now
        }
        if (page == slides.lastIndex) close() else index = page + 1
    }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(slide.backdrop, WrapInk)))) {
            WrapGrooves(slide.accent, Modifier.matchParentSize())
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    slides.indices.forEach { slot ->
                        val fraction = when {
                            slot < page -> 1f
                            slot == page -> (elapsed / 14_000f).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape)
                            .background(WrapWhite.copy(alpha = .24f))) {
                            Spacer(Modifier.fillMaxWidth(fraction).height(4.dp).background(slide.accent))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    WrapLogo(Modifier.width(94.dp).height(28.dp))
                    Spacer(Modifier.weight(1f))
                    BasicText("Close ×", Modifier.clickable { close() }.padding(12.dp),
                        style = type.xs.semiBold.copy(color = WrapWhite))
                }
                val body: @Composable (WrapSlide) -> Unit = { current ->
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        BasicText("YEAR IN MUSIC / ${summary.year}", style = type.xxs.semiBold.copy(
                            color = current.accent, letterSpacing = 1.sp))
                        if (current.id != null) InsightArtwork(current.id, current.artwork, current.value,
                            Modifier.fillMaxWidth(.72f).aspectRatio(1f), current.artist, current.song)
                        BasicText(current.title, style = type.s.semiBold.copy(color = current.accent))
                        BasicText(current.value, style = type.xxl.copy(color = WrapWhite, fontWeight = FontWeight.Bold,
                            fontSize = if (current.id == null) 46.sp else 34.sp,
                            lineHeight = if (current.id == null) 50.sp else 39.sp))
                        BasicText(current.detail, style = type.s.copy(color = WrapWhite.copy(alpha = .85f)))
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (reduced) body(slide) else Crossfade(targetState = slide) { body(it) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Back", Modifier.clickable(enabled = page > 0) { index = page - 1 }.padding(12.dp),
                        style = type.xs.copy(color = WrapWhite.copy(alpha = if (page > 0) 1f else .4f)))
                    if (!reduced) BasicText(if (paused) "Resume" else "Pause",
                        Modifier.clickable { paused = !paused }.padding(12.dp), style = type.xs.copy(color = WrapWhite))
                    Spacer(Modifier.weight(1f))
                    BasicText(if (page == slides.lastIndex) "Done" else "Next →",
                        Modifier.clip(CircleShape).background(slide.accent).clickable {
                            if (page == slides.lastIndex) close() else index = page + 1
                        }.padding(horizontal = 18.dp, vertical = 12.dp), style = type.xs.semiBold.copy(color = WrapInk))
                }
            }
        }
    }
}
