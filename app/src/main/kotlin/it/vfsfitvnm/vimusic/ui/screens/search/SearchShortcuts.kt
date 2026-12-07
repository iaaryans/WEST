package it.vfsfitvnm.vimusic.ui.screens.search

import android.content.ClipboardManager
import android.content.Context
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.platform.LocalView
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
    onClearFilters: (() -> Unit)? = null,
    showPinned: Boolean = true
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val view = LocalView.current
    val systemClipboard = remember(context) { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    var hasCopiedText by remember(systemClipboard) { mutableStateOf(false) }
    DisposableEffect(systemClipboard, view) {
        fun refresh() {
            // Check metadata only; read clipboard contents after an explicit Paste tap.
            hasCopiedText = view.hasWindowFocus() && runCatching {
                systemClipboard.hasPrimaryClip() && systemClipboard.primaryClipDescription?.hasMimeType("text/*") == true
            }.getOrDefault(false)
        }
        val clipListener = ClipboardManager.OnPrimaryClipChangedListener { refresh() }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { refresh() }
        val observer = view.viewTreeObserver
        systemClipboard.addPrimaryClipChangedListener(clipListener)
        observer.addOnWindowFocusChangeListener(focusListener)
        refresh()
        onDispose {
            systemClipboard.removePrimaryClipChangedListener(clipListener)
            if (observer.isAlive) observer.removeOnWindowFocusChangeListener(focusListener)
            else if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        }
    }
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
    if (term.isNotEmpty() || hasCopiedText) Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (term.isNotEmpty()) {
            SearchActionChip(if (term in pins) "Unpin" else "Pin", term in pins,
                modifier = Modifier.weight(1f), icon = "pin") { toggle(term) }
        }
        if (hasCopiedText) SearchActionChip("Paste", modifier = Modifier.weight(1f), icon = "paste") {
            val copied = runCatching { clipboard.getText()?.text?.trim().orEmpty() }.getOrDefault("")
            if (copied.isNotEmpty()) onSearch(copied)
            else {
                hasCopiedText = false
                Toast.makeText(context, "No searchable text in clipboard", Toast.LENGTH_SHORT).show()
            }
        }
    }
    onClearFilters?.let {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), contentAlignment = Alignment.CenterEnd) {
            SearchActionChip("Clear filters", onClick = it)
        }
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
private fun SearchActionChip(
    label: String,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    icon: String? = null,
    onClick: () -> Unit
) {
    val (palette, type) = LocalAppearance.current
    val color = if (active) palette.accent else palette.text
    Row(
        modifier.widthIn(max = 220.dp).heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) palette.accent.copy(alpha = .20f) else palette.background1.copy(alpha = .92f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            SearchActionIcon(icon, color)
            Spacer(Modifier.width(5.dp))
        }
        BasicText(label, style = type.xs.medium.copy(color = color),
            maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
    }
}

@Composable
private fun SearchActionIcon(icon: String, color: Color) {
    Canvas(Modifier.size(16.dp)) {
        val u = size.width / 24f
        val stroke = 1.8f * u
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), stroke)
        when (icon) {
            "history" -> {
                drawArc(color, 205f, 295f, false, Offset(3f*u, 3f*u),
                    Size(18f*u, 18f*u), style = Stroke(stroke))
                line(3f, 4f, 3f, 10f); line(3f, 10f, 9f, 10f)
                line(12f, 7f, 12f, 12f); line(12f, 12f, 16f, 14f)
            }
            "pin" -> {
                val path = Path().apply {
                    moveTo(9f*u, 3f*u); lineTo(15f*u, 3f*u)
                    lineTo(15f*u, 9f*u); lineTo(18f*u, 14f*u)
                    lineTo(6f*u, 14f*u); lineTo(9f*u, 9f*u); close()
                }
                drawPath(path, color, style = Stroke(stroke))
                line(12f, 14f, 12f, 22f)
            }
            else -> {
                drawRoundRect(color, Offset(5f*u, 5f*u), Size(14f*u, 16f*u),
                    CornerRadius(2f*u), style = Stroke(stroke))
                drawRoundRect(color, Offset(9f*u, 2f*u), Size(6f*u, 5f*u),
                    CornerRadius(u), style = Stroke(stroke))
                line(9f, 12f, 15f, 12f); line(9f, 16f, 15f, 16f)
            }
        }
    }
}
