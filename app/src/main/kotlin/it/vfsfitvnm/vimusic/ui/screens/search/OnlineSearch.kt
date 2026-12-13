@file:OptIn(ExperimentalComposeUiApi::class)

package it.vfsfitvnm.vimusic.ui.screens.search

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import it.vfsfitvnm.innertube.utils.from
import it.vfsfitvnm.innertube.models.bodies.SearchBody
import it.vfsfitvnm.innertube.requests.searchPage
import it.vfsfitvnm.vimusic.LocalPlayerServiceBinder
import it.vfsfitvnm.vimusic.ui.items.SongItem
import it.vfsfitvnm.vimusic.ui.styling.Dimensions
import it.vfsfitvnm.vimusic.ui.styling.px
import it.vfsfitvnm.vimusic.utils.asMediaItem
import it.vfsfitvnm.vimusic.utils.forcePlay
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import it.vfsfitvnm.compose.persist.persist
import it.vfsfitvnm.compose.persist.persistList
import it.vfsfitvnm.innertube.Innertube
import it.vfsfitvnm.innertube.models.bodies.SearchSuggestionsBody
import it.vfsfitvnm.innertube.requests.searchSuggestions
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.models.SearchQuery
import it.vfsfitvnm.vimusic.query
import it.vfsfitvnm.vimusic.ui.components.themed.FloatingActionsContainerWithScrollToTop
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.components.themed.SecondaryTextButton
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.align
import it.vfsfitvnm.vimusic.utils.center
import it.vfsfitvnm.vimusic.utils.medium
import it.vfsfitvnm.vimusic.utils.pauseSearchHistoryKey
import it.vfsfitvnm.vimusic.utils.preferences
import it.vfsfitvnm.vimusic.utils.secondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

@ExperimentalAnimationApi
@Composable
fun OnlineSearch(
    textFieldValue: TextFieldValue,
    onTextFieldValueChanged: (TextFieldValue) -> Unit,
    onSearch: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onViewPlaylist: (String) -> Unit,
    decorationBox: @Composable (@Composable () -> Unit) -> Unit,
    showHeader: Boolean = true
) {
    val context = LocalContext.current

    val (colorPalette, typography) = LocalAppearance.current

    var history by persistList<SearchQuery>("search/online/history")

    LaunchedEffect(textFieldValue.text) {
        if (!context.preferences.getBoolean(pauseSearchHistoryKey, false)) {
            Database.queries("%${textFieldValue.text}%")
                .distinctUntilChanged()
                .collect { history = it }
        }
    }

    var suggestionsResult by remember(textFieldValue.text) { mutableStateOf<Result<List<String>?>?>(null) }

    LaunchedEffect(textFieldValue.text) {
        if (textFieldValue.text.isNotEmpty()) {
            delay(200)
            suggestionsResult =
                Innertube.searchSuggestions(SearchSuggestionsBody(input = textFieldValue.text))
        }
    }

    val playlistId = remember(textFieldValue.text) {
        val isPlaylistUrl = listOf(
            "https://www.youtube.com/playlist?",
            "https://youtube.com/playlist?",
            "https://music.youtube.com/playlist?",
            "https://m.youtube.com/playlist?"
        ).any(textFieldValue.text::startsWith)

        if (isPlaylistUrl) textFieldValue.text.toUri().getQueryParameter("list") else null
    }

    val played = SearchPlays.rows(context.preferences)
    val term = textFieldValue.text.trim()
    val preview = term.isNotBlank() && playlistId == null
    val binder = LocalPlayerServiceBinder.current
    val local = if (preview) androidx.compose.runtime.key(term) {
        remember(term) { Database.searchPreview("%$term%") }.collectAsState(emptyList()).value
    } else emptyList()
    var remote by remember(term) { mutableStateOf(emptyList<Innertube.SongItem>()) }
    LaunchedEffect(term, preview) {
        if (preview) {
            delay(350)
            remote = Innertube.searchPage(SearchBody(query = term, params = Innertube.SearchFilter.Song.value),
                Innertube.SongItem.Companion::from)?.getOrNull()?.items.orEmpty().distinctBy { it.key }.take(6)
        }
    }
    val thumb = Dimensions.thumbnails.song
    val rippleIndication = rememberRipple(bounded = false)
    val timeIconPainter = painterResource(R.drawable.time)
    val closeIconPainter = painterResource(R.drawable.close)
    val arrowForwardIconPainter = painterResource(R.drawable.arrow_forward)

    val focusRequester = remember {
        FocusRequester()
    }

    val lazyListState = rememberLazyListState()

    Column(Modifier.fillMaxSize()) {
        if (showHeader) Header(
            titleContent = {
                BasicTextField(
                    value = textFieldValue,
                    onValueChange = onTextFieldValueChanged,
                    textStyle = typography.xxl.medium.align(TextAlign.End),
                    singleLine = true,
                    maxLines = 1,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (term.isNotEmpty()) {
                                onSearch(term)
                            }
                        }
                    ),
                    cursorBrush = SolidColor(colorPalette.text),
                    decorationBox = decorationBox,
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        // Hardware keyboards (Chromebooks, physical keys,
                        // adb) send KEYCODE_ENTER as a key event instead
                        // of an IME "Search" action; intercept it before
                        // the text field turns it into a newline and run
                        // the same submission logic as the soft keyboard
                        // (BUG-004). KeyDown-only handling means the
                        // event is consumed once, so no duplicate
                        // submission and no newline insertion; key
                        // auto-repeat is ignored via repeatCount.
                        .onPreviewKeyEvent { event: KeyEvent ->
                            val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                            val isSinglePress = event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.repeatCount == 0

                            if (isEnter && isSinglePress && term.isNotEmpty()) onSearch(term)
                            isEnter
                        }
                )
            },
            actionsContent = {
                if (playlistId != null) {
                    val isAlbum = playlistId.startsWith("OLAK5uy_")

                    SecondaryTextButton(
                        text = "View ${if (isAlbum) "album" else "playlist"}",
                        onClick = { onViewPlaylist(textFieldValue.text) }
                    )
                }

                Spacer(
                    modifier = Modifier
                        .weight(1f)
                )

                SecondaryTextButton(text = "Mic", onClick = onVoiceSearch)
                if (textFieldValue.text.isNotEmpty()) {
                    SecondaryTextButton(
                        text = "Clear",
                        onClick = { onTextFieldValueChanged(TextFieldValue()) }
                    )
                }
            }
        )
        if (!showHeader && playlistId != null) {
            SecondaryTextButton(text = "View playlist or album", onClick = { onViewPlaylist(textFieldValue.text) })
        }
        if (showHeader) SearchShortcuts(textFieldValue.text, onSearch)
        if (showHeader) LaunchedEffect(focusRequester) {
            focusRequester.requestFocus()
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = lazyListState,
                contentPadding = LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Vertical + WindowInsetsSides.End).asPaddingValues(),
                modifier = Modifier
                    .fillMaxSize()
            ) {
                if(term.isEmpty() && played.isNotEmpty()) {
                    items(played,key={ "played/"+it.id }) { song ->
                        SongItem(song,thumb.px,thumb,Modifier.clickable {
                            binder?.playSearchResult(song.asMediaItem,played.map { it.asMediaItem })
                        },trailingContent={
                            Image(painter=closeIconPainter,contentDescription="Remove from search history",
                                colorFilter=ColorFilter.tint(colorPalette.textSecondary),
                                modifier=Modifier.clickable { SearchPlays.remove(context.preferences,song.id) }.padding(12.dp).size(20.dp))
                        })
                    }
                }
                items(local, key = { "saved/" + it.song.id }) { row ->
                    SongItem(row.song, thumb.px, thumb, Modifier.clickable {
                        binder?.playSearchResult(
                            row.song.asMediaItem,
                            local.map { it.song.asMediaItem } + remote.map { it.asMediaItem }
                        )
                    }, trailingContent = {
                        val offline = row.contentLength?.let { it > 0 && binder?.cache?.isCached(row.song.id, 0, it) == true } == true
                        BasicText(if (offline) "Offline" else "Saved", style = typography.xxs.secondary)
                    })
                }
                items(remote.filter { song -> local.none { it.song.id == song.key } }, key = { "online/" + it.key }) { song ->
                    SongItem(song, thumb.px, thumb, Modifier.clickable {
                        binder?.playSearchResult(
                            song.asMediaItem,
                            local.map { it.song.asMediaItem } + remote.map { it.asMediaItem }
                        )
                    })
                }
                items(
                    items = if(context.preferences.getBoolean(pauseSearchHistoryKey,false)) emptyList() else history,
                    key = SearchQuery::id
                ) { searchQuery ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable(onClick = { onSearch(searchQuery.query) })
                            .fillMaxWidth()
                            .padding(all = 16.dp)
                    ) {
                        Spacer(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .size(20.dp)
                                .paint(
                                    painter = timeIconPainter,
                                    colorFilter = ColorFilter.tint(colorPalette.textDisabled)
                                )
                        )

                        BasicText(
                            text = searchQuery.query,
                            style = typography.s.secondary,
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .weight(1f)
                        )

                        Image(
                            painter = closeIconPainter,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(colorPalette.textDisabled),
                            modifier = Modifier
                                .clickable(
                                    indication = rippleIndication,
                                    interactionSource = remember { MutableInteractionSource() },
                                    onClick = {
                                        query {
                                            Database.delete(searchQuery)
                                        }
                                    }
                                )
                                .padding(horizontal = 8.dp)
                                .size(20.dp)
                        )

                        Image(
                            painter = arrowForwardIconPainter,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(colorPalette.textDisabled),
                            modifier = Modifier
                                .clickable(
                                    indication = rippleIndication,
                                    interactionSource = remember { MutableInteractionSource() },
                                    onClick = {
                                        onTextFieldValueChanged(
                                            TextFieldValue(
                                                text = searchQuery.query,
                                                selection = TextRange(searchQuery.query.length)
                                            )
                                        )
                                    }
                                )
                                .rotate(225f)
                                .padding(horizontal = 8.dp)
                                .size(22.dp)
                        )
                    }
                }

                suggestionsResult?.getOrNull()?.let { suggestions ->
                    items(items = suggestions) { suggestion ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(onClick = { onSearch(suggestion) })
                                .fillMaxWidth()
                                .padding(all = 16.dp)
                        ) {
                            Spacer(
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .size(20.dp)
                            )

                            BasicText(
                                text = suggestion,
                                style = typography.s.secondary,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .weight(1f)
                            )

                            Image(
                                painter = arrowForwardIconPainter,
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(colorPalette.textDisabled),
                                modifier = Modifier
                                    .clickable(
                                        indication = rippleIndication,
                                        interactionSource = remember { MutableInteractionSource() },
                                        onClick = {
                                            onTextFieldValueChanged(
                                                TextFieldValue(
                                                    text = suggestion,
                                                    selection = TextRange(suggestion.length)
                                                )
                                            )
                                        }
                                    )
                                    .rotate(225f)
                                    .padding(horizontal = 8.dp)
                                    .size(22.dp)
                            )
                        }
                    }
                } ?: suggestionsResult?.exceptionOrNull()?.let {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                        ) {
                            BasicText(
                                text = "An error has occurred.",
                                style = typography.s.secondary.center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                            )
                        }
                    }
                }
            }

            FloatingActionsContainerWithScrollToTop(lazyListState = lazyListState)
        }
    }
}
