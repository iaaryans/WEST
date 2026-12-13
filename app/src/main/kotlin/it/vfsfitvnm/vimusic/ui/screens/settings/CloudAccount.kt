package it.vfsfitvnm.vimusic.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.signin.GoogleSignIn
import it.vfsfitvnm.vimusic.WestSync
import it.vfsfitvnm.vimusic.InsightsSync

@Composable
internal fun rememberWestLogin(onSuccess: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val result = GoogleSignIn.getSignedInAccountFromIntent(it.data)
        if (result.isSuccessful) {
            WestSync.connect(context, result.result)
            onSuccess()
        } else {
            val code = (result.exception as? com.google.android.gms.common.api.ApiException)?.statusCode
            if (code != 12501 && code != 16) {
                val reason = when (code) {
                    10 -> "Check the app package and signing certificate in Google OAuth."
                    7 -> "Check your network and retry."
                    else -> "Please retry."
                }
                Toast.makeText(context, "Google sign-in failed (${code ?: "unknown"}). $reason", Toast.LENGTH_LONG).show()
            }
        }
    }
    return {
        if (!WestSync.available) {
            Toast.makeText(context, "WEST Cloud is not available in this build.", Toast.LENGTH_SHORT).show()
        } else {
            launcher.launch(WestSync.client(context).signInIntent)
        }
    }
}

@Composable
internal fun CloudAccount() {
    if (!WestSync.available) {
        SettingsEntry("Guest", "Your library remains on this device", onClick = null)
        SettingsEntry("WEST Cloud", "Not available in this build. Local listening is unaffected.", onClick = null)
        return
    }
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val login = rememberWestLogin()
    val signed = GoogleSignIn.getLastSignedInAccount(context)?.takeIf { WestSync.connected }
    SettingsEntry(signed?.displayName ?: "WEST account",
        signed?.email ?: "Continue with Google",
        onClick = { if (WestSync.connected) expanded = !expanded else login() })
    if (!WestSync.connected) return
    if (!expanded) return
    val lastSync = WestSync.lastSync.takeIf { it > 0 }?.let {
        java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))
    }
    SettingsEntry("WEST Cloud", listOfNotNull(WestSync.status, lastSync?.let { "Last synced $it" }).joinToString(" · "),
        onClick = if (WestSync.requiresLogin) login else null)
    SettingsEntry("Switch account","Choose another Google account",onClick={
        WestSync.client(context).signOut().addOnSuccessListener { login() }
    })
    SettingsEntry("Sign out","Continue as guest",onClick={WestSync.disconnect(context)})
}

@Composable
internal fun InsightsPrivacySwitch() {
    if (!WestSync.available || !WestSync.connected) return
    val context = LocalContext.current
    val settings = WestSync.prefs(context)
    var enabled by remember(settings) { mutableStateOf(InsightsSync.enabled(settings)) }
    SwitchSettingEntry("Sync listening history & Insights",
        if (enabled) WestSync.insightsStatus + " · Turning off stops sync and keeps saved history."
        else "Merge existing and future plays, moods and genres across devices. Private plays are excluded.",
        enabled, { value ->
            settings.edit().putBoolean(InsightsSync.ENABLED,value).apply()
            enabled = value
            WestSync.resume(context.applicationContext)
        })
}
