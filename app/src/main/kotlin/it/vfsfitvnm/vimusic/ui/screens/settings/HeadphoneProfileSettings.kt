package it.vfsfitvnm.vimusic.ui.screens.settings

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import it.vfsfitvnm.vimusic.audio.*
import it.vfsfitvnm.vimusic.utils.rememberPreference
import it.vfsfitvnm.vimusic.utils.toast
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Import and preview only until the filter fitting/output path is device-validated. */
@Composable
internal fun HeadphoneProfileSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var slot by rememberSaveable { mutableStateOf(1) }
    var first by rememberPreference("westHeadphoneProfile1", "")
    var second by rememberPreference("westHeadphoneProfile2", "")
    var third by rememberPreference("westHeadphoneProfile3", "")
    var busy by remember { mutableStateOf(false) }
    val raw = when (slot) { 2 -> second; 3 -> third; else -> first }
    val profile: SavedHeadphoneCurve? = remember(raw) { SavedHeadphoneCurve.decode(raw) }
    fun store(target: Int, value: String) {
        when (target) { 2 -> second = value; 3 -> third = value; else -> first = value }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            val target = slot
            busy = true
            scope.launch {
                try {
                    val imported = withContext(Dispatchers.IO) {
                        val resolver = context.contentResolver
                        val name = runCatching {
                            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                                if (it.moveToFirst()) it.getString(0) else null
                            }
                        }.getOrNull()?.take(80)?.takeIf { it.isNotBlank() } ?: "Headphone profile"
                        val text = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                            val output = StringBuilder()
                            val buffer = CharArray(2048)
                            while (true) {
                                val count = reader.read(buffer)
                                if (count < 0) break
                                if (output.length + count > MAX_HEADPHONE_PROFILE_CHARS) return@use null
                                output.append(buffer, 0, count)
                            }
                            output.toString()
                        } ?: return@withContext null
                        parseHeadphoneCurve(text)?.let { SavedHeadphoneCurve(name, it) }
                    }
                    if (imported == null) context.toast("Invalid or oversized GraphicEQ file")
                    else {
                        store(target, imported.encode())
                        context.toast("Headphone profile saved for preview")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    context.toast("Could not read headphone profile")
                } finally { busy = false }
            }
        }
    }
    SettingsEntry("Adaptive Sound", "Import headphone correction profiles", onClick = { expanded = !expanded })
    if (expanded) {
        ValueSelectorSettingsEntry("Profile slot", slot, listOf(1,2,3),
            onValueSelected = { slot = it }, valueText = { "Profile $it" }, isEnabled = !busy)
        SettingsEntry("Import AutoEq GraphicEQ", if (busy) "Reading file…" else "Choose a local GraphicEQ text file",
            onClick = { runCatching { launcher.launch(arrayOf("*/*")) }.onFailure { context.toast("File picker unavailable") } },
            isEnabled = !busy)
        if (profile != null) {
            SettingsDescription(profile.name + " · " + profile.curve.points.size + " points")
            SettingsDescription(studioBandHz.joinToString(" · ") { hz ->
                "$hz Hz: " + String.format(Locale.ROOT, "%+.1f dB", profile.curve.gainAt(hz.toDouble()))
            })
            SettingsEntry("Remove saved profile", "", onClick = { store(slot, "") }, isEnabled = !busy)
        } else SettingsDescription("No profile saved in this slot.")
        SettingsDescription("Local preview only. Correction is not applied to playback yet. Import a GraphicEQ file you have permission to use.")
    }
}
