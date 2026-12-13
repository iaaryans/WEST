package it.vfsfitvnm.vimusic

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

internal object WestSync {
    private const val CLIENT = "1081724442560-e8pqlahgh7nt4qqg2mnscebbaj1cmefj.apps.googleusercontent.com"
    private const val URL = "https://west-cloud-staging.adarshsingh9025.workers.dev/v1/library"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private val http = OkHttpClient.Builder().followRedirects(false).build()
    private var job: Job? = null
    var connected by mutableStateOf(false)
    var message by mutableStateOf("Continue with Google · Sync playlists and favourites")

    fun client(context: Context) = GoogleSignIn.getClient(context, GoogleSignInOptions
        .Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestEmail().requestIdToken(CLIENT).build())

    internal fun prefs(context: Context) = context.getSharedPreferences("west-cloud" + LibraryProfile.suffix,0)

    fun pause() { job?.cancel() }

    fun disconnect(context: Context) {
        pause()
        prefs(context).edit().remove("active").apply()
        connected = false
        client(context).signOut().addOnCompleteListener { LibraryProfile.select(context,null) }
    }

    fun resume(context: Context) {
        val id = prefs(context).getString("active",null) ?: return
        start(context.applicationContext,id)
    }

    fun connect(context: Context, account: GoogleSignInAccount) {
        val id = account.id ?: return
        pause()
        LibraryProfile.select(context,id)
    }

    private fun start(context: Context,id: String) {
        pause()
        connected = true
        job = scope.launch {
            message = "Syncing library · Manage account"
            while (isActive) {
                try {
                    val account = withContext(Dispatchers.IO) {
                        com.google.android.gms.tasks.Tasks.await(client(context).silentSignIn())
                    }
                    check(account.id == id)
                    val token = requireNotNull(account.idToken)
                    withContext(Dispatchers.IO) {
                        mutex.withLock {
                            val remote = request(token,null)
                            ensureActive()
                            val settings = prefs(context)
                            val owner = remote.getString("id")
                            check(settings.getString("server",owner) == owner)
                            check(settings.edit().putString("owner",id).putString("server",owner).commit())
                            CloudLibrary.sync(settings,remote) { body ->
                                ensureActive()
                                request(token,body.put("owner",owner))
                            }
                        }
                    }
                    prefs(context).edit().putLong("lastSync",System.currentTimeMillis()).apply()
                    message = "Library synced · Manage account"
                    val options = prefs(context)
                    if (options.getBoolean("daily",false) &&
                        System.currentTimeMillis()-options.getLong("lastBackup",0) >= 86400000L) {
                        withContext(Dispatchers.IO) { GoogleLibrary(context,GoogleLibrary.DRIVE).backup() }
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    message = "Sync pending · Retrying automatically · Manage account"
                }
                delay(60000)
            }
        }
    }

    private fun request(token: String, item: JSONObject?): JSONObject {
        val builder = Request.Builder().url(URL).header("Authorization","Bearer $token")
        if (item != null) builder.put(item.toString().toRequestBody("application/json".toMediaType()))
        return http.newCall(builder.build()).execute().use {
            check(it.isSuccessful)
            JSONObject(requireNotNull(it.body).string())
        }
    }
}
