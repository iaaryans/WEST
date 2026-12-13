package it.vfsfitvnm.vimusic.listening.presentation

import android.annotation.SuppressLint
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import it.vfsfitvnm.vimusic.ui.components.themed.browsePageColor
import it.vfsfitvnm.vimusic.ui.styling.detailSurface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.compose.routing.Route0
import it.vfsfitvnm.compose.routing.RouteHandler
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.LocalPlayerServiceBinder
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.listening.components.ListeningBarChart
import it.vfsfitvnm.vimusic.listening.components.StatsCardData
import it.vfsfitvnm.vimusic.listening.components.StatsCard
import it.vfsfitvnm.vimusic.listening.components.StatsCardRow
import it.vfsfitvnm.vimusic.listening.components.TopTrackItem
import it.vfsfitvnm.vimusic.listening.data.ListeningSettings
import it.vfsfitvnm.vimusic.listening.data.TopSongEntry
import it.vfsfitvnm.vimusic.listening.data.asMediaItem
import it.vfsfitvnm.vimusic.listening.domain.ListeningPeriodType
import it.vfsfitvnm.vimusic.listening.domain.formatCount
import it.vfsfitvnm.vimusic.listening.domain.formatListeningDuration
import it.vfsfitvnm.vimusic.listening.domain.formatPlural
import it.vfsfitvnm.vimusic.ui.components.themed.ConfirmationDialog
import it.vfsfitvnm.vimusic.ui.components.themed.DialogTextButton
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.components.themed.HeaderIconButton
import it.vfsfitvnm.vimusic.ui.components.themed.Scaffold
import it.vfsfitvnm.vimusic.ui.components.themed.ValueSelectorDialog
import it.vfsfitvnm.vimusic.ui.screens.albumRoute
import it.vfsfitvnm.vimusic.ui.screens.artistRoute
import it.vfsfitvnm.vimusic.ui.screens.globalRoutes
import it.vfsfitvnm.vimusic.ui.components.themed.BrowseBackdrop
import it.vfsfitvnm.vimusic.ui.components.themed.LocalBrowseBackdrop
import it.vfsfitvnm.vimusic.ui.styling.Dimensions
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.shimmer
import it.vfsfitvnm.vimusic.ui.styling.px
import it.vfsfitvnm.vimusic.utils.forcePlayAtIndex
import it.vfsfitvnm.vimusic.utils.preferences
import it.vfsfitvnm.vimusic.utils.center
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val listeningStatsRoute = Route0("listeningStatsRoute")
private val insightsWrappedRoute = Route0("insightsWrappedRoute")

private val shortDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/**
 * WEST Listening Insights dashboard.
 *
 * Three primary destinations, with rankings grouped by category and
 * calendar/history combined. Wrapped opens as a separate detail route.
 */
@ExperimentalFoundationApi
@ExperimentalAnimationApi
@Composable
fun ListeningInsightsScreen() {
    val saveableStateHolder = rememberSaveableStateHolder()

    var tabIndex by rememberSaveable("insights-three-tab-layout") { mutableStateOf(0) }
    var chartIndex by rememberSaveable { mutableStateOf(0) }

    RouteHandler(listenToGlobalEmitter = true) {
        globalRoutes()

        insightsWrappedRoute {
            Box(Modifier.fillMaxSize()) {
                BrowseBackdrop(Modifier.matchParentSize())
                CompositionLocalProvider(LocalBrowseBackdrop provides true) {
                    WestWrappedScreen(onBack = pop)
                }
            }
        }

        host {
            Scaffold(
                topIconButtonId = R.drawable.chevron_back,
                onTopIconButtonClick = pop,
                tabIndex = tabIndex,
                onTabChanged = { tabIndex = it },
                glassBackdrop = true,
                dragTabs = true,
                tabColumnContent = { Item ->
                    Item(0, "Overview", R.drawable.west_insights)
                    Item(1, "Top Charts", R.drawable.trending)
                    Item(2, "Activity", R.drawable.calendar)
                }
            ) { currentTabIndex ->
                saveableStateHolder.SaveableStateProvider(currentTabIndex) {
                    when (currentTabIndex) {
                        0 -> ListeningOverviewTab(
                            onOpenChart = { chartIndex = it; tabIndex = 1 },
                            onOpenWrapped = { insightsWrappedRoute() },
                            onArtistClick = { artistRoute(it) }
                        )

                        1 -> {
                            val chartHolder = rememberSaveableStateHolder()
                            val selector: @Composable () -> Unit = {
                                InsightSegments(listOf("Songs", "Artists", "Albums"), chartIndex,
                                    { chartIndex = it }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                            }
                            chartHolder.SaveableStateProvider(chartIndex) {
                                when (chartIndex) {
                                    0 -> TopSongsScreen(categorySelector = selector)
                                    1 -> TopArtistsScreen(onArtistClick = { artistRoute(it) }, categorySelector = selector)
                                    2 -> TopAlbumsScreen(onAlbumClick = { albumRoute(it) }, categorySelector = selector)
                                }
                            }
                        }

                        2 -> ListeningCalendarScreen()
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// Overview tab
// ----------------------------------------------------------------------

@ExperimentalFoundationApi
@ExperimentalAnimationApi
@Composable
private fun ListeningOverviewTab(
    onOpenChart: (Int) -> Unit,
    onOpenWrapped: () -> Unit,
    onArtistClick: (String) -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current
    val binder = LocalPlayerServiceBinder.current
    val viewModel = rememberListeningStatsViewModel()

    var showThresholdDialog by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }

    val thumbnailSizeDp = Dimensions.thumbnails.song
    val thumbnailSizePx = thumbnailSizeDp.px

    if (showThresholdDialog) {
        ValueSelectorDialog(
            onDismiss = { showThresholdDialog = false },
            title = "Count a play after",
            selectedValue = ListeningSettings.playCountThresholdMs(context),
            values = ListeningSettings.PLAY_COUNT_THRESHOLD_CHOICES,
            onValueSelected = { value ->
                context.preferences.edit()
                    .putLong(ListeningSettings.playCountThresholdKey, value)
                    .apply()
            },
            valueText = { formatListeningDuration(it) }
        )
    }

    if (showRangeDialog) {
        DateRangePickerDialog(
            onDismiss = { showRangeDialog = false },
            onConfirm = { start, end ->
                viewModel.setCustomRange(start, end)
                showRangeDialog = false
            },
            initialStart = viewModel.customStart ?: LocalDate.now().minusDays(29),
            initialEnd = viewModel.customEnd ?: LocalDate.now()
        )
    }

    LazyColumn(
        contentPadding = LocalPlayerAwareWindowInsets.current
            .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
            .asPaddingValues(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .background(browsePageColor(colorPalette.background0))
            .fillMaxSize()
    ) {
        item(key = "header", contentType = 0) {
            InsightHeader("Listening Insights") {
                HeaderIconButton(
                    icon = R.drawable.time,
                    color = colorPalette.text,
                    onClick = { showThresholdDialog = true }
                )
            }
        }

        item(key = "winter-memories") { it.vfsfitvnm.vimusic.WinterMemories(colorPalette.text) }
        item(key = "period", contentType = 1) {
            PeriodSelectorRow(
                viewModel = viewModel,
                onCustomClick = { showRangeDialog = true }
            )
        }

        item(key = "overview", contentType = 2) {
            val overview = viewModel.overview
            if (overview == null) {
                LoadingSection()
            } else if (overview.isEmpty) {
                EmptyState(
                    title = "Nothing here yet",
                    text = "Play some music and your listening statistics will appear here."
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(colorPalette.detailSurface).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BasicText("Listening time", style = typography.xs.secondary)
                        BasicText(formatListeningDuration(overview.totalListeningMs), style = typography.xxl.semiBold)
                        ListeningBarChart(points = viewModel.trend)
                    }
                    StatsCardRow(
                        StatsCardData("Songs played", formatCount(overview.totalPlays), iconId = R.drawable.musical_notes),
                        StatsCardData("Unique songs", formatCount(overview.uniqueSongs), iconId = R.drawable.star)
                    )
                    StatsCardRow(
                        StatsCardData("Artists listened", formatCount(overview.uniqueArtists), iconId = R.drawable.person),
                        StatsCardData("Average daily", formatListeningDuration(overview.averageDailyMs), iconId = R.drawable.trending)
                    )
                    if (overview.unmappedArtistPlays > 0) BasicText(
                        formatPlural(overview.unmappedArtistPlays, "play") + " without artist info",
                        style = typography.xxs.secondary)
                    StatsCardRow(
                        StatsCardData("Active days", formatCount(overview.activeDays), iconId = R.drawable.calendar),
                        StatsCardData("Current streak", formatPlural(overview.currentStreakDays.toLong(), "day"), iconId = R.drawable.sparkles)
                    )
                    StatsCard("Longest streak", formatPlural(overview.longestStreakDays.toLong(), "day"),
                        modifier = Modifier.fillMaxWidth(), iconId = R.drawable.star)
                }
            }
        }

        item(key = "wrapped-entry") {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(colorPalette.detailSurface)
                    .clickable(onClickLabel = "Open WEST Wrapped", onClick = onOpenWrapped)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BasicText("WEST WRAPPED", style = typography.xxs.semiBold.copy(color = colorPalette.accent))
                    BasicText("Your year in music", style = typography.l.semiBold)
                    BasicText("Explore your year preview", style = typography.xs.secondary)
                }
                BasicText("›", style = typography.xxl.semiBold.copy(color = colorPalette.accent))
            }
        }

        item(key = "top-songs", contentType = 4) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                SectionTitle("Top songs")
                if (viewModel.topSongs.isEmpty()) {
                    BasicText(
                        text = "No songs counted in this period yet",
                        style = typography.xxs.secondary
                    )
                } else {
                    viewModel.topSongs.forEachIndexed { index, entry ->
                        TopTrackItem(
                            rank = index + 1,
                            entry = entry,
                            thumbnailSizePx = thumbnailSizePx,
                            thumbnailSizeDp = thumbnailSizeDp,
                            onClick = {
                                binder?.stopRadio()
                                binder?.player?.forcePlayAtIndex(
                                    viewModel.topSongs.map(TopSongEntry::asMediaItem),
                                    index
                                )
                            }
                        )
                    }

                    ShowAllButton(onClick = { onOpenChart(0) })
                }
            }
        }

        item(key = "top-artists", contentType = 5) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                SectionTitle("Top artists")
                if (viewModel.topArtists.isEmpty()) {
                    BasicText(
                        text = "No artists counted in this period yet",
                        style = typography.xxs.secondary
                    )
                } else {
                    viewModel.topArtists.forEachIndexed { index, artist ->
                        TopArtistRow(
                            rank = index + 1,
                            name = artist.name ?: artist.artistId,
                            detail = formatListeningDuration(artist.totalPlayedMs) +
                                " · " + formatPlural(artist.playCount, "play"),
                            thumbnailUrl = artist.thumbnailUrl,
                            artistId = artist.artistId,
                            onClick = { onArtistClick(artist.artistId) }
                        )
                    }

                    ShowAllButton(onClick = { onOpenChart(1) })
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// Shared pieces
// ----------------------------------------------------------------------

@Composable
internal fun SectionTitle(text: String) {
    val (_, typography) = LocalAppearance.current
    BasicText(
        text = text,
        style = typography.s.semiBold
    )
}

@Composable
internal fun ShowAllButton(
    onClick: () -> Unit,
    text: String = "Show all ›"
) {
    val (colorPalette, typography) = LocalAppearance.current
    BasicText(
        text = text,
        style = typography.xxs.semiBold.let { it.copy(color = colorPalette.accent) },
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
internal fun EmptyState(title: String, text: String) {
    val (colorPalette, typography) = LocalAppearance.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colorPalette.detailSurface)
            .padding(all = 24.dp)
    ) {
        BasicText(
            text = title,
            style = typography.m.semiBold.center
        )
        BasicText(
            text = text,
            style = typography.xs.secondary.center
        )
    }
}

@Composable
private fun LoadingSection() {
    val (colorPalette) = LocalAppearance.current
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(84.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorPalette.shimmer)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(84.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorPalette.shimmer)
                )
            }
        }
    }
}

@Composable
internal fun PeriodSelectorRow(
    viewModel: ListeningStatsViewModel,
    onCustomClick: () -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        val periods = ListeningPeriodType.values()
        InsightSegments(listOf("Day", "Week", "Month", "Year", "All", "Custom"),
            periods.indexOf(viewModel.periodType), { index ->
                val type = periods[index]
                if (type == ListeningPeriodType.Custom) onCustomClick()
                else viewModel.selectPeriod(type)
            })

        if (viewModel.periodType == ListeningPeriodType.Custom &&
            viewModel.customStart != null && viewModel.customEnd != null
        ) {
            BasicText(
                text = "${viewModel.customStart!!.format(shortDate)} – ${viewModel.customEnd!!.format(shortDate)}",
                style = typography.xxs.secondary
            )
        }
    }
}

@Composable
internal fun TopArtistRow(
    rank: Int,
    name: String,
    detail: String,
    thumbnailUrl: String?,
    artistId: String? = null,
    onClick: (() -> Unit)? = null
) {
    val (colorPalette, typography) = LocalAppearance.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        BasicText(
            text = rank.toString(),
            style = typography.m.semiBold,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.width(28.dp)
        )

        InsightArtwork(artistId, thumbnailUrl, name, Modifier.size(48.dp), artist = true)

        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f)
        ) {
            BasicText(
                text = name,
                style = typography.xs.semiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            BasicText(
                text = detail,
                style = typography.xxs.secondary,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

// ----------------------------------------------------------------------
// Custom date range dialog
// ----------------------------------------------------------------------

/**
 * Minimal date-range picker (the app targets Compose 1.3 without Material3,
 * so there is no ready-made picker): one month grid, tap once for the start
 * day, tap again for the end day; the selection restarts afterwards.
 */
@Composable
fun DateRangePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    initialStart: LocalDate,
    initialEnd: LocalDate
) {
    val (colorPalette, typography) = LocalAppearance.current

    var month by remember { mutableStateOf(initialStart.withDayOfMonth(1)) }
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialEnd) }

    val days = buildList {
        val first = month.withDayOfMonth(1)
        repeat(first.dayOfWeek.value - 1) { add(null) }
        for (day in 1..month.lengthOfMonth()) add(month.withDayOfMonth(day))
        while (size % 7 != 0) add(null)
    }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(all = 24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colorPalette.detailSurface)
                .padding(all = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                HeaderIconButton(
                    icon = R.drawable.chevron_back,
                    color = colorPalette.text,
                    onClick = { month = month.minusMonths(1) }
                )

                BasicText(
                    text = month.month.getDisplayName(
                        java.time.format.TextStyle.FULL,
                        Locale.ENGLISH
                    ) + " " + month.year,
                    style = typography.s.semiBold
                )

                HeaderIconButton(
                    icon = R.drawable.chevron_forward,
                    color = colorPalette.text,
                    onClick = { month = month.plusMonths(1) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            days.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { date ->
                        val selected = date != null && !date.isBefore(start) && !date.isAfter(end)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        selected -> colorPalette.accent
                                        date != null -> colorPalette.background2
                                        else -> colorPalette.background1
                                    }
                                )
                                .clickable(enabled = date != null) {
                                    date ?: return@clickable
                                    if (start == end) {
                                        // second tap: complete the range
                                        if (date < start) {
                                            end = start
                                            start = date
                                        } else {
                                            end = date
                                        }
                                    } else {
                                        // start a new selection
                                        start = date
                                        end = date
                                    }
                                }
                        ) {
                            if (date != null) {
                                BasicText(
                                    text = date.dayOfMonth.toString(),
                                    style = typography.xxs.semiBold.let {
                                        it.copy(
                                            color = if (selected) colorPalette.onAccent else colorPalette.text
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            BasicText(
                text = "${start.format(shortDate)} – ${end.format(shortDate)}",
                style = typography.xs.secondary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                DialogTextButton(
                    text = "Cancel",
                    onClick = onDismiss
                )

                DialogTextButton(
                    text = "Apply",
                    primary = true,
                    onClick = {
                        onConfirm(start, end)
                    }
                )
            }
        }
    }
}
