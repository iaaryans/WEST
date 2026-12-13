package it.vfsfitvnm.vimusic

import android.app.Application
import coil.ImageLoader
import it.vfsfitvnm.vimusic.ui.performance.MusicBrowseCache
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import it.vfsfitvnm.vimusic.enums.CoilDiskCacheMaxSize
import it.vfsfitvnm.vimusic.updater.AppUpdateManager
import it.vfsfitvnm.vimusic.updater.UpdateBackgroundWorker
import it.vfsfitvnm.vimusic.utils.WestAnalytics
import it.vfsfitvnm.vimusic.utils.coilDiskCacheMaxSizeKey
import it.vfsfitvnm.vimusic.utils.getEnum
import it.vfsfitvnm.vimusic.utils.preferences

class MainApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        it.vfsfitvnm.vimusic.utils.LocalCrashReport.install(this)
        if (android.os.Build.VERSION.SDK_INT >= 28 && Application.getProcessName().endsWith(":libraryRestart")) return
        LibraryProfile.load(this)
        DatabaseInitializer()
        MusicBrowseCache.initialize(this)
        WestAnalytics.initialize(this, "A-EU-0738338387")
        WestAnalytics.trackEvent("app_started")
        AppUpdateManager.cleanupStaleApks(this)
        UpdateBackgroundWorker.schedule(this, preferences.getBoolean(AppUpdateManager.PREF_AUTO_CHECK, true))
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .crossfade(false)
            .respectCacheHeaders(false)
            .diskCache(
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil"))
                    .maxSizeBytes(
                        preferences.getEnum(
                            coilDiskCacheMaxSizeKey,
                            CoilDiskCacheMaxSize.`64MB`
                        ).bytes
                    )
                    .build()
            )
            .build()
    }
}
