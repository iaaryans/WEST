@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package it.vfsfitvnm.vimusic.personalization

import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import it.vfsfitvnm.vimusic.ui.screens.settings.westSyncNotice
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.ui.performance.SmoothArtwork
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.compositeOver
import coil.compose.AsyncImage
import it.vfsfitvnm.innertube.Innertube
import it.vfsfitvnm.innertube.models.bodies.SearchBody
import it.vfsfitvnm.innertube.requests.searchPage
import it.vfsfitvnm.innertube.utils.from
import it.vfsfitvnm.vimusic.ui.components.themed.SecondaryTextButton
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.preferences
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope

private val languages = listOf("Hindi", "English", "Punjabi", "Bengali", "Tamil", "Telugu", "Malayalam", "Marathi", "Gujarati", "Kannada", "Japanese", "Korean", "Spanish", "Arabic", "Other")
private val moods = listOf("Happy", "Sad", "Chill", "Focus", "Workout", "Relax", "Sleep", "Night Drive", "Travel", "Energetic", "Melancholy", "Custom")

/** Full-screen first-run experience. Skipping is supported and does not block playback. */
@Composable
internal fun PersonalizationOnboardingScreen(onFinished: () -> Unit) {
    val prefs = LocalContext.current.preferences
    val initial = remember(prefs) { TasteProfileStore.load(prefs) }
    val (palette, typography) = LocalAppearance.current
    var stage by rememberSaveable { mutableStateOf(0) }
    var selectedLanguages by rememberSaveable { mutableStateOf(initial.languages) }
    var selectedMoods by rememberSaveable { mutableStateOf(initial.moods) }
    // The selection is represented by stable names/IDs; no image bytes are stored in prefs.
    var selectedArtists by remember { mutableStateOf(initial.artists) }
    var selectedSongs by remember { mutableStateOf(initial.songs) }
    val currentStage = stage.coerceIn(0, 3)
    var showSongs by rememberSaveable { mutableStateOf(false) }
    val stageTitle = listOf("", "Pick your languages", "Artists you love", "Set the mood")
    val stageHint = listOf("", "Pick any languages you listen to.", "Choose from suggestions or search for an artist.", "Choose moods for your mixes, or add favourite songs.")
    val finish: (Boolean) -> Unit = { save ->
        if (save) TasteProfileStore.save(prefs, TasteProfile(selectedLanguages, selectedArtists, selectedSongs, selectedMoods))
        else TasteProfileStore.dismiss(prefs)
        onFinished()
    }

    if (currentStage == 0) {
        var name by rememberSaveable { mutableStateOf(prefs.getString("west.name",null).orEmpty()) }
        var signIn by rememberSaveable { mutableStateOf(false) }
        val login = it.vfsfitvnm.vimusic.ui.screens.settings.rememberWestLogin { finish(false) }
        val heading = typography.xxl.semiBold.copy(color=Color.White,fontSize=34.sp,lineHeight=39.sp)
        BoxWithConstraints(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(
            Color(0xFF90243E), Color(0xFF411B3B), Color(0xFF171325), Color(0xFF0B0B13))))
            .windowInsetsPadding(WindowInsets.systemBars).imePadding().padding(24.dp)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
                    verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.west_logo_wordmark_dark),"WEST",
                        Modifier.width(116.dp).height(48.dp))
                    BasicText("Skip",style=typography.s.copy(color=Color.White),
                        modifier=Modifier.clickable { finish(false) }.padding(12.dp))
                }
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(22.dp))
                    BasicText(if (signIn) "Take your music with you" else "Welcome to WEST",style=heading)
                    Spacer(Modifier.height(12.dp))
                    if (signIn) {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = .09f)).padding(15.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Image(painterResource(R.drawable.sync), null, Modifier.size(23.dp),
                                colorFilter = ColorFilter.tint(Color.White))
                            BasicText("Sync your library across phones", style = typography.s.semiBold.copy(color = Color.White))
                        }
                    } else {
                        BasicText("Choose a name for your station and listening sessions.",
                            style=typography.s.copy(color=Color.White.copy(alpha=.82f)))
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!signIn) {
                    BasicText("What should we call you?",style=typography.s.copy(color=Color.White))
                    Spacer(Modifier.height(10.dp))
                    BasicTextField(value=name,onValueChange={ name=it.take(40) },singleLine=true,
                        textStyle=typography.s.copy(color=Color.White),cursorBrush=SolidColor(Color.White),
                        modifier=Modifier.fillMaxWidth().background(Color.White.copy(alpha=.13f),CircleShape).padding(18.dp),
                        decorationBox={ input ->
                            Box {
                                if (name.isEmpty()) BasicText("Your name",style=typography.s.copy(color=Color.LightGray))
                                input()
                            }
                        })
                }
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().clip(CircleShape).background(Color.White).clickable {
                    if (signIn) login() else {
                        prefs.edit().putString("west.name",name.trim()).apply()
                        if (!TasteProfileStore.editRequested(prefs) && it.vfsfitvnm.vimusic.WestSync.available &&
                            !it.vfsfitvnm.vimusic.WestSync.connected) signIn=true else stage=1
                    }
                }.padding(17.dp),contentAlignment=Alignment.Center) {
                    BasicText(if (signIn) "Continue with Google" else "Next",style=typography.s.semiBold.copy(color=Color.Black))
                }
                if (signIn) {
                    BasicText(westSyncNotice, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        style = typography.xs.copy(color = Color.White.copy(alpha = .8f), textAlign = TextAlign.Center, lineHeight = 17.sp))
                    BasicText("Continue as guest",style=typography.s.copy(color=Color.White),
                        modifier=Modifier.align(Alignment.CenterHorizontally).clickable { finish(false) }.padding(16.dp))
                }
            }
        }
        return
    }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            palette.accent.copy(alpha = .20f).compositeOver(palette.background0),
            palette.background0, palette.background0)))
            .windowInsetsPadding(WindowInsets.systemBars).imePadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            if (currentStage > 0) OnboardingLogo(Modifier.width(86.dp).height(32.dp))
            else Spacer(Modifier.width(86.dp))
            SecondaryTextButton("Skip", onClick = { finish(false) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index ->
                Spacer(Modifier.weight(1f).height(4.dp)
                    .background(if (index < currentStage) palette.accent else palette.text.copy(alpha = .14f), CircleShape))
            }
        }
        BasicText(stageTitle[currentStage], style = typography.xxl.semiBold)
        BasicText(stageHint[currentStage], style = typography.s.secondary)
        when (currentStage) {
            1 -> {
                BasicText("${selectedLanguages.size} selected", style = typography.xs.secondary)
                ChoiceGrid(languages, selectedLanguages, { item ->
                    selectedLanguages = if (item in selectedLanguages) selectedLanguages - item else selectedLanguages + item
                }, Modifier.weight(1f))
            }
            2 -> ArtistSelection(selectedArtists, { choice ->
                selectedArtists = if (selectedArtists.any { it.name.equals(choice.name, true) })
                    selectedArtists.filterNot { it.name.equals(choice.name, true) }
                else selectedArtists + choice
            }, selectedLanguages, Modifier.weight(1f))
            else -> Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().background(palette.background1, RoundedCornerShape(24.dp)).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Moods", "Songs (optional)").forEachIndexed { index, label ->
                        val active = showSongs == (index == 1)
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                            .background(if (active) palette.accent else palette.background1)
                            .clickable { showSongs = index == 1 }.heightIn(min = 44.dp).padding(6.dp),
                            contentAlignment = Alignment.Center) {
                            BasicText(label, style = typography.xs.semiBold.copy(
                                color = if (active) palette.onAccent else palette.textSecondary))
                        }
                    }
                }
                if (showSongs) SongSelection(selectedSongs, { song ->
                    selectedSongs = if (selectedSongs.any { it.id == song.id })
                        selectedSongs.filterNot { it.id == song.id }
                    else selectedSongs + song
                }, selectedArtists, Modifier.weight(1f))
                else {
                    BasicText("${selectedMoods.size} selected", style = typography.xs.secondary)
                    ChoiceGrid(moods, selectedMoods, { item ->
                        selectedMoods = if (item in selectedMoods) selectedMoods - item else selectedMoods + item
                    }, Modifier.weight(1f))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (currentStage > 0) SecondaryTextButton("Back", onClick = { stage = currentStage - 1 })
            Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(palette.accent)
                .clickable {
                    if (currentStage == 3) finish(true) else stage = currentStage + 1
                }.heightIn(min = 52.dp).padding(12.dp), contentAlignment = Alignment.Center) {
                BasicText(when (currentStage) { 0 -> "Get started"; 3 -> "Start listening"; else -> "Continue" },
                    style = typography.s.semiBold.copy(color = palette.onAccent))
            }
        }
    }
}

@Composable
private fun OnboardingLogo(modifier: Modifier = Modifier) {
    val palette = LocalAppearance.current.colorPalette
    Image(painterResource(if (palette.isDark) R.drawable.west_logo_wordmark_dark else R.drawable.west_logo_wordmark_light),
        contentDescription = "WEST", modifier = modifier, contentScale = ContentScale.Fit)
}

@Composable
private fun ChoiceGrid(options: List<String>, selected: List<String>, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val (palette, typography) = LocalAppearance.current
    LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(options) { item ->
            val isSelected = item in selected
            Row(Modifier.clip(RoundedCornerShape(16.dp))
                .background(if (isSelected) palette.accent.copy(alpha = .18f) else palette.background1)
                .border(1.dp, if (isSelected) palette.accent else palette.text.copy(alpha = .10f), RoundedCornerShape(16.dp))
                .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onPick(item) })
                .heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(item, style = typography.xs.semiBold.copy(color = if (isSelected) palette.accent else palette.text),
                    modifier = Modifier.weight(1f), maxLines = 2)
                if (isSelected) Image(painterResource(R.drawable.checkmark), "Selected",
                    Modifier.size(16.dp), colorFilter = ColorFilter.tint(palette.accent))
            }
        }
    }
}

@Composable
private fun ArtistSelection(
    selected: List<ArtistChoice>, onPick: (ArtistChoice) -> Unit,
    preferredLanguages: List<String>, modifier: Modifier = Modifier
) {
    val (palette, typography) = LocalAppearance.current
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<ArtistChoice>()) }
    var photoLookup by remember { mutableStateOf(emptyMap<String, ArtistChoice>()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // Seed cards are visible immediately; asynchronously resolve their actual catalog photos and IDs.
    val suggested = remember(preferredLanguages) {
        val names = when {
            "Punjabi" in preferredLanguages -> listOf("Diljit Dosanjh", "Karan Aujla", "Arijit Singh", "Shreya Ghoshal")
            "English" in preferredLanguages && "Hindi" !in preferredLanguages -> listOf("The Weeknd", "Taylor Swift", "Billie Eilish", "Ed Sheeran")
            else -> listOf("Arijit Singh", "Shreya Ghoshal", "Diljit Dosanjh", "Atif Aslam")
        }
        (names + ArtistCatalog.popular).distinct().take(12)
    }
    LaunchedEffect(suggested) {
        // Resolve a bounded set of 12 popular profiles in batches of four.
        supervisorScope {
            fun normalized(value: String) = value.lowercase().filter(Char::isLetterOrDigit)
            suggested.chunked(4).forEach { batch ->
                batch.map { name -> async {
                    try { name to ArtistCatalog.search(name).firstOrNull { normalized(it.name) == normalized(name) } }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { name to null }
                } }.awaitAll().forEach { (name, found) ->
                    if (found != null) photoLookup = photoLookup + (name to found)
                }
            }
        }
    }
    LaunchedEffect(query) {
        results = emptyList()
        failed = false
        if (query.trim().length < 2) { loading = false; return@LaunchedEffect }
        delay(320)
        loading = true
        try { results = ArtistCatalog.search(query.trim()); failed = results.isEmpty() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
        finally { loading = false }
    }
    SearchInput(query, onChange = { query = it }, placeholder = "Search any singer or artist...")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        BasicText(if (query.length < 2) "Popular artists" else "Search results", style = typography.s.semiBold)
        BasicText("${selected.size} selected", style = typography.xs.secondary)
    }
    if (loading) BasicText("Searching artists...", style = typography.xs.secondary)
    if (failed && results.isEmpty()) BasicText("No catalog results. Check your connection or try another name.", style = typography.xs.secondary)
    val choices = if (query.trim().length >= 2) results else suggested.map { name ->
        photoLookup[name] ?: selected.firstOrNull { it.name == name } ?: ArtistChoice(name)
    }
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(choices, key = { it.id ?: it.name }) { artist ->
            val chosen = selected.any { it.name.equals(artist.name, true) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
                .background(if (chosen) palette.accent.copy(alpha = .16f) else palette.background1)
                .toggleable(value = chosen, role = Role.Checkbox, onValueChange = { onPick(artist) })
                .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                    .background(palette.accent.copy(alpha = .13f)), contentAlignment = Alignment.Center) {
                    BasicText(artist.name.take(1).uppercase(), style = typography.l.semiBold.copy(color = palette.accent))
                    if (!artist.photoUrl.isNullOrBlank()) SmoothArtwork(artist.photoUrl, 128, Modifier.fillMaxSize())
                }
                BasicText(artist.name, modifier = Modifier.weight(1f), style = typography.s.semiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Image(painterResource(if (chosen) R.drawable.checkmark else R.drawable.add), null,
                    Modifier.size(20.dp), colorFilter = ColorFilter.tint(if (chosen) palette.accent else palette.textSecondary))
            }
        }
    }
}

@Composable
private fun SongSelection(selected: List<SongChoice>, onPick: (SongChoice) -> Unit,
    selectedArtists: List<ArtistChoice>, modifier: Modifier = Modifier
) {
    val (palette, typography) = LocalAppearance.current
    var thumbnails by remember { mutableStateOf(emptyMap<String, String>()) }
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf(emptyList<SongChoice>()) }
    var loading by remember { mutableStateOf(false) }
    val lookup = query.trim().ifEmpty { selectedArtists.firstOrNull()?.name.orEmpty() }
    LaunchedEffect(lookup) {
        result = emptyList()
        if (lookup.isBlank()) return@LaunchedEffect
        delay(320)
        loading = true
        try {
            result = Innertube.searchPage(SearchBody(query = lookup, params = Innertube.SearchFilter.Song.value),
                Innertube.SongItem.Companion::from)?.getOrNull()?.items.orEmpty().mapNotNull {
                val id = it.info?.endpoint?.videoId ?: return@mapNotNull null
                it.thumbnail?.url?.let { url -> thumbnails = thumbnails + (id to url) }
                SongChoice(id, it.info?.name ?: "Untitled")
            }.distinctBy { it.id }.take(24)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { result = emptyList() }
        finally { loading = false }
    }
    SearchInput(query, onChange = { query = it }, placeholder = "Find favorite songs...")
    BasicText("${selected.size} songs selected", style = typography.xs.secondary)
    if (loading) BasicText("Finding songs...", style = typography.xs.secondary)
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(result, key = { it.id }) { song ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.background1)
                .clickable { onPick(song) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(palette.background2), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.musical_notes), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(palette.textSecondary))
                    thumbnails[song.id]?.let { SmoothArtwork(it, 160, Modifier.fillMaxSize()) }
                }
                BasicText(song.title, modifier = Modifier.weight(1f), style = typography.s, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                BasicText(if (selected.any { it.id == song.id }) "✓" else "+", style = typography.s.semiBold.copy(color = palette.accent))
            }
        }
        if (!loading && result.isEmpty()) item { BasicText("Search a song or choose artists in the previous step.", style = typography.xs.secondary) }
    }
}

@Composable
private fun SearchInput(value: String, onChange: (String) -> Unit, placeholder: String) {
    val (palette, typography) = LocalAppearance.current
    BasicTextField(value = value, onValueChange = onChange, singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        textStyle = typography.s.copy(color = palette.text), cursorBrush = SolidColor(palette.accent),
        modifier = Modifier.fillMaxWidth().background(palette.background1, RoundedCornerShape(16.dp))
            .padding(16.dp), decorationBox = { inner ->
            Box {
                if (value.isEmpty()) BasicText("⌕  $placeholder", style = typography.s.secondary)
                inner()
            }
        })
}
