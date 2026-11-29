@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package it.vfsfitvnm.vimusic.ui.screens.search

import it.vfsfitvnm.vimusic.ui.styling.glassSurface

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.compose.persist.PersistMapCleanup
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.ui.components.themed.IconButton
import it.vfsfitvnm.vimusic.ui.components.themed.SecondaryTextButton
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.voice.VoiceSearchDialog

@ExperimentalFoundationApi
@ExperimentalAnimationApi
@Composable
fun SearchScreen(initialTextInput: String, onSearch: (String) -> Unit, onViewPlaylist: (String) -> Unit) {
    val holder = rememberSaveableStateHolder()
    val context = LocalContext.current
    val (palette, type) = LocalAppearance.current
    val insets = LocalPlayerAwareWindowInsets.current
    var voiceVisible by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf(0) }
    var value by rememberSaveable(initialTextInput, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialTextInput, TextRange(initialTextInput.length)))
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) voiceVisible = true
    }
    val voice: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            voiceVisible = true
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    if (voiceVisible) VoiceSearchDialog(onDismiss = { voiceVisible = false }, onSearch = {
        voiceVisible = false
        value = TextFieldValue(it, TextRange(it.length))
        if (mode != 1) onSearch(it)
    })
    val submit: () -> Unit = {
        if (value.text.isNotBlank() && mode != 1) onSearch(value.text.trim())
    }
    PersistMapCleanup(tagPrefix = "search/")
    Column(Modifier.fillMaxSize().padding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal).asPaddingValues())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .background(palette.glassSurface, CircleShape).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = submit, icon = R.drawable.search, color = palette.textSecondary,
                modifier = Modifier.padding(12.dp).size(20.dp), description = "Search")
            BasicTextField(value = value, onValueChange = { value = it; if (mode == 2) mode = 0 },
                modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
                    val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
                    if (enter && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) submit()
                    enter
                }, singleLine = true, textStyle = type.s.copy(color = palette.text),
                cursorBrush = SolidColor(palette.text), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                decorationBox = { field ->
                    Box { if (value.text.isEmpty()) BasicText("Search music", style = type.s.secondary, maxLines = 1); field() }
                })
            if (value.text.isNotEmpty()) IconButton(onClick = { value = TextFieldValue() },
                icon = R.drawable.close, color = palette.textSecondary, modifier = Modifier.padding(10.dp).size(18.dp), description = "Clear search")
            IconButton(onClick = voice, icon = R.drawable.west_mic, color = palette.text,
                modifier = Modifier.padding(12.dp).size(20.dp), description = "Voice search")
            IconButton(onClick = { mode = if (mode == 1) 0 else 1 }, icon = R.drawable.equalizer,
                color = if (mode == 1) palette.accent else palette.textSecondary,
                modifier = Modifier.padding(12.dp).size(20.dp), description = "Advanced filters")
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SecondaryTextButton(text = if (mode == 2) "Back to results" else "Listening history",
                onClick = { mode = if (mode == 2) 0 else 2 })
            if (mode == 1) SecondaryTextButton(text = "Clear filters", onClick = { holder.removeState(1); mode = 0 })
        }
        Box(Modifier.weight(1f)) {
            CompositionLocalProvider(LocalPlayerAwareWindowInsets provides insets.only(WindowInsetsSides.Bottom)) {
                holder.SaveableStateProvider(mode) {
                    when (mode) {
                        1 -> IntelligentSearch(onSearch, sharedInput = value.text,
                            onSharedInput = { value = TextFieldValue(it, TextRange(it.length)) }, showField = false)
                        2 -> HeardHistory()
                        else -> OnlineSearch(value, { value = it }, onSearch, voice, onViewPlaylist,
                            decorationBox = { it() }, showHeader = false)
                    }
                }
            }
        }
    }
}
