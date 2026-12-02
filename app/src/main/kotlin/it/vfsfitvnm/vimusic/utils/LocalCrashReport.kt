package it.vfsfitvnm.vimusic.utils

import android.content.Context
import it.vfsfitvnm.vimusic.BuildConfig
import java.io.File

/** Opt-in local diagnostics; never intercept normal Android crash handling. */
object LocalCrashReport {
    const val PREF_ENABLED = "westLocalCrashReport"
    private fun file(context: Context) = File(context.filesDir, "west-last-crash.txt")
    fun read(context: Context): String = runCatching { file(context).takeIf { it.length() <= 16384 }?.readText().orEmpty() }.getOrDefault("")
    fun clear(context: Context) { runCatching { file(context).delete() } }
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                if (app.preferences.getBoolean(PREF_ENABLED, false)) {
                    val text = buildString {
                        append("WEST ").append(BuildConfig.VERSION_NAME).append('\n')
                        append(error.javaClass.name).append('\n')
                        error.stackTrace.take(48).forEach { append(it.className).append('.').append(it.methodName).append(':').append(it.lineNumber).append('\n') }
                    }
                    file(app).writeText(text.take(4096))
                }
            } catch (_: Throwable) { /* Preserve normal crash behavior. */ }
            finally { previous.uncaughtException(thread, error) }
        }
    }
}
