package it.vfsfitvnm.vimusic.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.signin.GoogleSignIn
import it.vfsfitvnm.vimusic.BuildConfig
import it.vfsfitvnm.vimusic.WestSync

@Composable
internal fun CloudAccount() {
    if (!BuildConfig.APPLICATION_ID.endsWith(".winter2026")) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val result = GoogleSignIn.getSignedInAccountFromIntent(it.data)
        if (result.isSuccessful) WestSync.connect(context, result.result)
        else WestSync.message = "Sign-in cancelled or unavailable. Tap to retry."
    }
    SettingsEntry("WEST Cloud", WestSync.message, onClick = {
        if (WestSync.connected) WestSync.disconnect(context)
        else launcher.launch(WestSync.client(context).signInIntent)
    })
}
