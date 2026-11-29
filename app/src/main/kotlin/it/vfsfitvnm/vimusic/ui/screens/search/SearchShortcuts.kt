package it.vfsfitvnm.vimusic.ui.screens.search

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.preferences
import it.vfsfitvnm.vimusic.utils.medium

/** One shared action strip; narrow displays scroll instead of squeezing or wrapping labels. */
@Composable
internal fun SearchShortcuts(
    input: String,
    onSearch: (String) -> Unit,
    onHistory: (() -> Unit)? = null,
    historyActive: Boolean = false,
    onClearFilters: (() -> Unit)? = null,
    showPinned: Boolean = true
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val prefs = context.preferences
    val key = "pinnedSearchTerms"
    var pins by remember(prefs) { mutableStateOf(prefs.getStringSet(key, emptySet()).orEmpty().toSet()) }
    val term = input.trim()
    fun toggle(value: String) {
        val current = prefs.getStringSet(key, emptySet()).orEmpty()
        val next = if (value in current) current - value else current + value
        prefs.edit().putStringSet(key, next).apply()
        pins = next
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        onHistory?.let {
            SearchActionChip(if (historyActive) "Results" else "History", historyActive, it)
        }
        if (term.isNotEmpty()) {
            SearchActionChip(if (term in pins) "Unpin" else "Pin search", term in pins) { toggle(term) }
        }
        SearchActionChip("Paste & search") {
            val copied = clipboard.getText()?.text?.trim().orEmpty()
            if (copied.isNotEmpty()) onSearch(copied)
            else Toast.makeText(context, "Copy some text to search", Toast.LENGTH_SHORT).show()
        }
        onClearFilters?.let { SearchActionChip("Clear filters", onClick = it) }
    }
    if (showPinned && term.isEmpty() && pins.isNotEmpty()) {
        BasicText("Pinned searches", modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp),
            style = LocalAppearance.current.typography.xs)
        val sorted = remember(pins) { pins.sortedWith(String.CASE_INSENSITIVE_ORDER.thenBy { it }) }
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sorted, key = { it }) { saved ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchActionChip(saved, onClick = { onSearch(saved) })
                    SearchActionChip("Unpin", onClick = { toggle(saved) })
                }
            }
        }
    }
}

@Composable
private fun SearchActionChip(label: String, active: Boolean = false, onClick: () -> Unit) {
    val (palette, type) = LocalAppearance.current
    Box(
        Modifier.widthIn(max = 220.dp).heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) palette.accent.copy(alpha = .20f) else palette.background1)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(label, style = type.xs.medium.copy(color = if (active) palette.accent else palette.text),
            maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
    }
}
