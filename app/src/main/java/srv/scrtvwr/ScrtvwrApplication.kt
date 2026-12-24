package srv.scrtvwr

import android.app.Application
import srv.scrtvwr.downloads.HttpDownloads
import srv.scrtvwr.firebase.ScrtvwrFirebase
import srv.scrtvwr.media.MediaPreviewLoader
import srv.scrtvwr.media.remote.HttpServerAuth
import srv.scrtvwr.media.remote.RemoteArchiveCache
import srv.scrtvwr.preferences.ScrtvwrPreferences
import srv.scrtvwr.preferences.MEBIBYTE
import srv.scrtvwr.util.logs.CrashlyticsTree
import srv.scrtvwr.util.logs.CustomLogger
import srv.scrtvwr.util.time.TimeUtil
import timber.log.Timber

class ScrtvwrApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        TimeUtil.initialize(this)
        if (BuildConfig.DEBUG) {
            Timber.plant(CustomLogger())
        }
        Timber.plant(CrashlyticsTree())
        ScrtvwrFirebase.initialize(this)
        val preferences = ScrtvwrPreferences(this)
        val cacheLimits = preferences.getCacheLimits()
        MediaPreviewLoader.initialize(cacheDir, cacheLimits)
        RemoteArchiveCache.initialize(cacheDir, cacheLimits.archivesMiB * MEBIBYTE)
        // Before any screen or player requests a password-protected server.
        HttpServerAuth.update(preferences.getHttpServers())
        HttpDownloads.initialize(this)
        Timber.d("SCRTVWR application started")
    }
}
