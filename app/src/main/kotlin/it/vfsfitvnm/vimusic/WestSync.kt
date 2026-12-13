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
import it.vfsfitvnm.vimusic.utils.preferences

internal object WestSync {
    private const val PREVIEW_CLIENT = "1081724442560-e8pqlahgh7nt4qqg2mnscebbaj1cmefj.apps.googleusercontent.com"
    private const val PREVIEW_URL = "https://west-cloud-staging.adarshsingh9025.workers.dev/v1/library"
    private val preview get() = BuildConfig.APPLICATION_ID.endsWith(".winter2026")
    internal val available get() = preview || (BuildConfig.WEST_CLOUD_CLIENT.isNotBlank() && BuildConfig.WEST_CLOUD_ORIGIN.isNotBlank())
    private val CLIENT get() = if (preview) PREVIEW_CLIENT else BuildConfig.WEST_CLOUD_CLIENT
    private val URL get() = if (preview) PREVIEW_URL else BuildConfig.WEST_CLOUD_ORIGIN + "/v1/library"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private val http = OkHttpClient.Builder().followRedirects(false)
        .callTimeout(25, java.util.concurrent.TimeUnit.SECONDS).build()
    private var job: Job? = null
    var connected by mutableStateOf(false)
    private val driveScope = com.google.android.gms.common.api.Scope(GoogleLibrary.DRIVE)
    var status by mutableStateOf("Waiting to sync")
        private set
    var requiresLogin by mutableStateOf(false)
        private set
    var lastSync by mutableStateOf(0L)
        private set
    var insightsStatus by mutableStateOf("Waiting for sync")
        private set
    private var retryDriveAfter = 0L

    fun client(context: Context) = GoogleSignIn.getClient(context, GoogleSignInOptions
        .Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestEmail().requestIdToken(CLIENT).build())

    internal fun prefs(context: Context) = context.getSharedPreferences("west-cloud" + LibraryProfile.suffix,0)

    fun pause() { job?.cancel() }

    fun disconnect(context: Context) {
        pause()
        prefs(context).edit().remove("active").apply()
        connected = false
        requiresLogin = false
        lastSync = 0L
        status = "Waiting to sync"
        client(context).signOut().addOnCompleteListener { LibraryProfile.select(context,null) }
    }

    fun resume(context: Context) {
        if (!available) return
        val id = prefs(context).getString("active",null) ?: return
        start(context.applicationContext,id)
    }

    fun connect(context: Context, account: GoogleSignInAccount) {
        if (!available) return
        val id = account.id ?: return
        pause()
        LibraryProfile.select(context,id)
    }

    private fun start(context: Context,id: String) {
        pause()
        connected = true
        insightsStatus = "Waiting for sync"
        lastSync = prefs(context).getLong("lastSync",0)
        requiresLogin = false
        job = scope.launch {
            while (isActive) {
                try {
                    status = "Syncing library…"
                    val account = withContext(Dispatchers.IO) {
                        try {
                            com.google.android.gms.tasks.Tasks.await(client(context).silentSignIn())
                        } catch (error: java.util.concurrent.ExecutionException) {
                            val failure = error.cause as? com.google.android.gms.common.api.ApiException
                            if (failure?.statusCode == com.google.android.gms.common.api.CommonStatusCodes.SIGN_IN_REQUIRED) null
                            else throw error
                        }
                    }
                    val token = account?.takeIf { it.id == id }?.idToken
                    if (account == null || token == null) {
                        requiresLogin = true
                        status = "Sign in again to sync this library"
                        return@launch
                    }
                    requiresLogin = false
                    val complete = withContext(Dispatchers.IO) {
                        mutex.withLock {
                            val remote = requireNotNull(request(token,null))
                            ensureActive()
                            val settings = prefs(context)
                            val owner = remote.getString("id")
                            check(settings.getString("server",owner) == owner)
                            check(settings.edit().putString("owner",id).putString("server",owner).commit())
                            val now = System.currentTimeMillis()
                            val driveReady = GoogleSignIn.hasPermissions(account,driveScope) &&
                                now >= retryDriveAfter
                            val emptyServer = remote.getJSONArray("records").length() == 0
                            val needsRestore = emptyServer && !settings.contains("lastSync")
                            val driveChecked = !needsRestore || (driveReady && tryDrive {
                                GoogleLibrary(context).restore()
                            })
                            ensureActive()
                            val settled = CloudLibrary.sync(settings,remote) { body ->
                                ensureActive()
                                request(token,body.put("owner",owner))
                            }
                            ensureActive()
                            if (settled) settings.edit().putLong("lastSync", now).apply()
                            if (settled && driveReady && driveChecked && now - settings.getLong("lastBackup",0) >= 86400000L) {
                                retryDriveAfter = now + 900000L
                                tryDrive { GoogleLibrary(context).backup() }
                            }
                            if (settings.getBoolean(InsightsSync.ENABLED,false)) {
                                insightsStatus = if (context.preferences.getBoolean(InsightsSync.PRIVATE,false)) "Paused for incognito" else try {
                                    val done = InsightsSync.sync(settings,context.preferences,owner) { body ->
                                        ensureActive()
                                        check(settings.getBoolean(InsightsSync.ENABLED,false) && !context.preferences.getBoolean(InsightsSync.PRIVATE,false))
                                        val req = Request.Builder().url(URL.substringBeforeLast("/") + "/insights")
                                            .header("Authorization","Bearer $token")
                                            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
                                        http.newCall(req).execute().use {
                                            ensureActive()
                                            check(it.isSuccessful)
                                            JSONObject(requireNotNull(it.body).string())
                                        }
                                    }
                                    if (done) "Insights synced" else "Syncing in batches"
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) { "Insights pending · Retrying automatically" }
                            }
                            settled
                        }
                    }
                    if (complete) lastSync = prefs(context).getLong("lastSync",0)
                    status = if (complete) "Library synced" else "Library changes pending"
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    status = "Sync pending · Retrying automatically"
                    android.util.Log.w("WestSync","Retrying library sync: " + error.javaClass.simpleName)
                }
                delay(60000)
            }
        }
    }

    private inline fun tryDrive(operation: () -> Unit): Boolean {
        return try {
            operation()
            true
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            retryDriveAfter = System.currentTimeMillis() + 900000L
            android.util.Log.w("WestSync", "Drive operation unavailable: " + error.javaClass.simpleName)
            false
        }
    }

    private fun request(token: String, item: JSONObject?): JSONObject? {
        val builder = Request.Builder().url(URL).header("Authorization","Bearer $token")
        if (item != null) builder.put(item.toString().toRequestBody("application/json".toMediaType()))
        return http.newCall(builder.build()).execute().use {
            if (item != null && it.code == 409) return null
            check(it.isSuccessful)
            JSONObject(requireNotNull(it.body).string())
        }
    }
}
