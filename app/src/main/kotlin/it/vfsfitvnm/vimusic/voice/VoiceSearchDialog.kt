@file:OptIn(ExperimentalComposeUiApi::class)

package it.vfsfitvnm.vimusic.voice

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.vfsfitvnm.vimusic.ui.components.themed.SecondaryTextButton
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import kotlinx.coroutines.delay

/** Music dictation: deliver the first non-empty final query to the search field. */
@Composable
internal fun VoiceSearchDialog(onDismiss: () -> Unit, onSearch: (String) -> Unit) {
    val context = LocalContext.current
    val (palette, typography) = LocalAppearance.current
    val standardAvailable = remember(context) {
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }
    val offlineAvailable = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
    }
    var offline by remember { mutableStateOf(!standardAvailable && offlineAvailable) }
    var attempt by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("Starting microphone…") }
    var transcript by remember { mutableStateOf("") }
    var rms by remember { mutableStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    val deliver by rememberUpdatedState(onSearch)

    DisposableEffect(context, attempt, offline, failed, submitted) {
        var active = true
        var finished = false
        var recognizer: SpeechRecognizer? = null
        fun fail(message: String) {
            if (!active || finished) return
            finished = true
            rms = 0f
            status = message
            failed = true
        }
        if (!failed && !submitted) {
            transcript = ""
            rms = 0f
            status = "Starting microphone…"
            try {
                val session = when {
                    offline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && offlineAvailable ->
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    !offline && standardAvailable -> SpeechRecognizer.createSpeechRecognizer(context)
                    else -> null
                }
                recognizer = session
                if (session == null) {
                    fail("Speech recognition unavailable")
                } else {
                    session.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            if (active && !finished) status = "Listening…"
                        }
                        override fun onBeginningOfSpeech() {
                            if (active && !finished) status = "Listening…"
                        }
                        override fun onRmsChanged(rmsdB: Float) {
                            if (active && !finished) rms = rmsdB.coerceIn(0f, 10f)
                        }
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() {
                            if (active && !finished) {
                                status = "Recognizing…"
                                rms = 0f
                            }
                        }
                        override fun onPartialResults(partialResults: Bundle?) {
                            if (!active || finished) return
                            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull().orEmpty()
                            if (partial.isNotBlank()) transcript = partial
                        }
                        override fun onResults(results: Bundle?) {
                            if (!active || finished || failed || submitted) return
                            val query = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.asSequence()?.map(VoiceMusicQuery::normalize)
                                ?.firstOrNull { it.isNotBlank() }.orEmpty()
                            if (query.isBlank()) {
                                fail("Didn't catch that")
                                return
                            }
                            finished = true
                            submitted = true
                            deliver(query)
                        }
                        override fun onError(error: Int) {
                            if (!active || finished || failed || submitted) return
                            val serviceError = error == SpeechRecognizer.ERROR_NETWORK ||
                                error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                                error == SpeechRecognizer.ERROR_SERVER ||
                                error == SpeechRecognizer.ERROR_CLIENT ||
                                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                            if (!offline && offlineAvailable && serviceError) {
                                finished = true
                                offline = true
                                return
                            }
                            fail(when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that"
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Check your connection"
                                else -> "Microphone unavailable"
                            })
                        }
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                    session.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                        if (offline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    })
                }
            } catch (_: Exception) {
                if (!offline && offlineAvailable) {
                    finished = true
                    offline = true
                } else fail("Couldn't start microphone")
            }
        }
        onDispose {
            active = false
            runCatching { recognizer?.cancel() }
            runCatching { recognizer?.destroy() }
        }
    }

    LaunchedEffect(status, attempt, offline, failed, submitted) {
        if (!failed && !submitted) {
            delay(if (status == "Listening…") 30000L else 15000L)
            if (!submitted && !failed) {
                status = "Microphone timed out"
                failed = true
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp)
                .background(palette.background1, RoundedCornerShape(24.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BasicText(status, style = typography.l.semiBold)
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.height(48.dp)) {
                repeat(13) { index ->
                    val distance = kotlin.math.abs(index - 6)
                    val height = (8f + (rms / 10f) * (38 - distance * 4)).coerceIn(8f, 46f)
                    Box(Modifier.width(4.dp).height(height.dp)
                        .background(palette.accent, RoundedCornerShape(5.dp)))
                }
            }
            if (transcript.isNotBlank()) BasicText(transcript, style = typography.l)
            if (!offline && !failed) BasicText("Speech service may process audio online.", style = typography.xs.secondary)
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                SecondaryTextButton("Cancel", onClick = onDismiss)
                if (failed) SecondaryTextButton("Retry", onClick = {
                    offline = !standardAvailable && offlineAvailable
                    failed = false
                    attempt++
                })
            }
        }
    }
}
