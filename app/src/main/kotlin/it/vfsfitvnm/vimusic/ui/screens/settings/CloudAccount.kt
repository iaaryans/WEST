package it.vfsfitvnm.vimusic.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import it.vfsfitvnm.vimusic.BuildConfig
import it.vfsfitvnm.vimusic.GoogleLibrary
import it.vfsfitvnm.vimusic.WestSync
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

@Composable
internal fun CloudAccount() {
    if (!BuildConfig.APPLICATION_ID.endsWith(".winter2026")) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = WestSync.prefs(context)
    var expanded by rememberSaveable { mutableStateOf(false) }
    var action by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var daily by remember { mutableStateOf(prefs.getBoolean("daily",false)) }
    val signed = GoogleSignIn.getLastSignedInAccount(context)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val result = GoogleSignIn.getSignedInAccountFromIntent(it.data)
        val account = if (result.isSuccessful) result.result else null
        if (account == null) {
            status = "Google access cancelled or unavailable"
        } else if (action == "login") {
            status = ""
            WestSync.connect(context,account)
        } else if (account.id != prefs.getString("active",null)) {
            status = "Choose the current WEST account"
        } else {
            val request = action
            scope.launch {
                busy = true
                status = "Working…"
                try {
                    status = withContext(Dispatchers.IO) {
                        val api = GoogleLibrary(context,if (request=="youtube") GoogleLibrary.YOUTUBE else GoogleLibrary.DRIVE)
                        when (request) {
                            "youtube" -> api.youtube()
                            "restore" -> api.restore()
                            else -> {
                                api.backup()
                                if (request=="daily") prefs.edit().putBoolean("daily",true).apply()
                                "Drive backup saved"
                            }
                        }
                    }
                    daily = prefs.getBoolean("daily",false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status = "Operation failed. Check Google access and retry."
                } finally {
                    busy = false
                }
            }
        }
    }
    fun launch(request: String) {
        action = request
        if (request=="login") {
            launcher.launch(WestSync.client(context).signInIntent)
        } else {
            val email = signed?.email ?: return
            val permission = if (request=="youtube") GoogleLibrary.YOUTUBE else GoogleLibrary.DRIVE
            val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .setAccountName(email).requestEmail().requestScopes(Scope(permission)).build()
            launcher.launch(GoogleSignIn.getClient(context,options).signInIntent)
        }
    }
    fun date(key: String): String {
        val time = prefs.getLong(key,0)
        return if (time==0L) "Pending" else DateFormat.getDateTimeInstance().format(Date(time))
    }
    SettingsEntry(if (WestSync.connected) signed?.displayName ?: "WEST account" else "WEST Cloud",
        signed?.email?.takeIf { WestSync.connected } ?: status.ifBlank { WestSync.message },
        onClick = { if (WestSync.connected) expanded = !expanded else launch("login") })
    if (!expanded || !WestSync.connected) return
    SettingsEntry("Library sync",WestSync.message + " · " + date("lastSync"),onClick={WestSync.resume(context)})
    SettingsEntry("Import from YouTube","Add liked videos and playlists to your synced library",
        onClick={launch("youtube")},isEnabled=!busy)
    SettingsEntry("Back up to Google Drive","Playlists and favourites · " + date("lastBackup"),
        onClick={launch("backup")},isEnabled=!busy)
    SettingsEntry("Daily backup","When WEST is active",checked=daily,isEnabled=!busy,onClick={
        if (daily) {
            prefs.edit().putBoolean("daily",false).apply()
            daily=false
        } else launch("daily")
    })
    SettingsEntry("Restore from Drive","Add missing favourites and playlists",onClick={launch("restore")},isEnabled=!busy)
    if (status.isNotBlank()) SettingsEntry("Google services",status,onClick=null)
    SettingsEntry("Switch account","Reopen WEST with a separate library",isEnabled=!busy,onClick={
        WestSync.client(context).signOut().addOnSuccessListener { launch("login") }
    })
    SettingsEntry("Sign out","Reopen WEST in Guest Mode",onClick={WestSync.disconnect(context)},isEnabled=!busy)
}
