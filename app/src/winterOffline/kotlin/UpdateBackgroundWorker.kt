package it.vfsfitvnm.vimusic.updater

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import android.app.job.*
import kotlinx.coroutines.*
import it.vfsfitvnm.vimusic.BuildConfig
import it.vfsfitvnm.vimusic.MainActivity
import it.vfsfitvnm.vimusic.utils.preferences
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

class UpdateBackgroundWorker : JobService() {
    private var task: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        task = CoroutineScope(Dispatchers.IO).launch {
            val retry = checkUpdate()
            withContext(Dispatchers.Main) { jobFinished(params, retry) }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        task?.cancel()
        return true
    }
    private suspend fun checkUpdate(): Boolean {
        val context = applicationContext
        val prefs = context.preferences
        if (!prefs.getBoolean(AppUpdateManager.PREF_AUTO_CHECK, true)) return false
        val client = GitHubReleaseClient()
        return try {
            val release = client.fetchLatest()
            if (WestVersion.isNewer(BuildConfig.VERSION_NAME, release.version) &&
                prefs.getBoolean(AppUpdateManager.PREF_AUTO_CHECK, true) &&
                prefs.getString(PREF_NOTIFIED_TAG, null) != release.rawTagName &&
                notifyRelease(context, release)
            ) {
                prefs.edit { putString(PREF_NOTIFIED_TAG, release.rawTagName) }
            }
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: GitHubApiRateLimitException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        } catch (e: Exception) {
            true
        } finally {
            client.close()
        }
    }

    private fun notifyRelease(context: Context, release: WestRelease): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false

        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false

        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "WEST updates", NotificationManager.IMPORTANCE_DEFAULT)
            )
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("WEST ${release.rawTagName} is available")
            .setContentText("Tap to open WEST and install the update.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            notifications.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            return false
        }
        return true
    }

    companion object {
        private const val WORK_NAME = "west-periodic-release-check"
        private const val CHANNEL = "west_release_updates"
        private const val NOTIFICATION_ID = 701
        private const val PREF_NOTIFIED_TAG = "westUpdateLastNotifiedTag"

        fun schedule(context: Context, enabled: Boolean) {
            val manager = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            if (!enabled) {
                manager.cancel(NOTIFICATION_ID)
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            } else if(manager.allPendingJobs.none { it.id == NOTIFICATION_ID }) {
                manager.schedule(JobInfo.Builder(NOTIFICATION_ID, android.content.ComponentName(context, UpdateBackgroundWorker::class.java))
                    .setPeriodic(TimeUnit.HOURS.toMillis(1))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
            }
        }
    }
}
