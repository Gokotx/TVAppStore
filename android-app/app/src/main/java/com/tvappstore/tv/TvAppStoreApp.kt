package com.tvappstore.tv

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.tvappstore.tv.data.local.TvAppStoreDatabase
import com.tvappstore.tv.data.repository.CatalogRepository
import com.tvappstore.tv.download.ApkDownloadEngine
import com.tvappstore.tv.install.AppInstallController
import com.tvappstore.tv.install.InstallFileCleanup
import com.tvappstore.tv.install.InstallManager
import com.tvappstore.tv.install.InstalledAppsStore
import com.tvappstore.tv.lan.LanInstallManager
import com.tvappstore.tv.linkinstall.LinkInstallStore
import com.tvappstore.tv.linkinstall.LinkUpdateChecker
import com.tvappstore.tv.network.MirrorImageInterceptor
import com.tvappstore.tv.network.MirrorResolver
import com.tvappstore.tv.ui.i18n.loadSavedLanguage
import com.tvappstore.tv.update.AppUpdateChecker
import com.tvappstore.tv.update.AppUpdateRelease
import com.tvappstore.tv.update.UpdateCheckResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class TvAppStoreApp : Application() {
    val database by lazy { TvAppStoreDatabase.getInstance(this) }
    val repository by lazy {
        CatalogRepository(
            context = this,
            dao = database.appDao(),
            remoteCatalogUrls = listOf(CATALOG_URL),
            mirrorResolver = mirrorResolver,
        )
    }
    val updateChecker by lazy {
        AppUpdateChecker(
            candidateProvider = { mirrorResolver.orderCandidates(it) },
            onAllFailed = { mirrorResolver.invalidate(it) },
        )
    }
    val installManager by lazy { InstallManager(this) }
    val installedAppsStore by lazy { InstalledAppsStore(this, installManager) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var startupUpdateCheckStarted = false
    private val _availableUpdate = MutableStateFlow<AppUpdateRelease?>(null)

    /** Newer release found by the background startup check; null when up to date or unknown. */
    val availableUpdate: StateFlow<AppUpdateRelease?> = _availableUpdate.asStateFlow()

    /** Runs the update check once per process, off the main thread, without surfacing failures. */
    @Synchronized
    fun checkForUpdateOnStartup() {
        if (startupUpdateCheckStarted) return
        startupUpdateCheckStarted = true
        appScope.launch {
            val result = runCatching { updateChecker.checkForUpdate(BuildConfig.VERSION_NAME) }.getOrNull()
            if (result is UpdateCheckResult.UpdateAvailable) {
                _availableUpdate.value = result.release
            }
        }
    }

    /** Chooses the fastest mirror for GitHub/F-Droid media and APK downloads in mainland China. */
    val mirrorResolver by lazy { MirrorResolver(this) }

    private val imageHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(
                Dispatcher().apply {
                    // With mirror rotation every mirror is its own host; allow more
                    // parallel preview requests per host than OkHttp's default 5.
                    maxRequests = 64
                    maxRequestsPerHost = 8
                },
            )
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(MirrorImageInterceptor(mirrorResolver))
            .build()
    }

    val downloadEngine by lazy {
        ApkDownloadEngine(
            downloadDir = File(cacheDir, "downloads"),
            languageProvider = { loadSavedLanguage(this) },
            mirrorResolver = mirrorResolver,
        )
    }
    val linkInstallStore by lazy { LinkInstallStore(this, installManager) }
    val installController by lazy {
        AppInstallController(
            context = this,
            installManager = installManager,
            downloadEngine = downloadEngine,
            linkInstallStore = linkInstallStore,
        )
    }
    val lanInstallManager by lazy {
        LanInstallManager(
            context = this,
            installManager = installManager,
            installController = installController,
            linkInstallStore = linkInstallStore,
        )
    }
    val linkUpdateChecker by lazy {
        LinkUpdateChecker(this, linkInstallStore, installManager)
    }

    override fun onCreate() {
        super.onCreate()
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .components {
                    add(OkHttpNetworkFetcherFactory(callFactory = { imageHttpClient }))
                }
                // Bound the bitmap cache explicitly: TV boxes have 4GB RAM mostly
                // consumed by the system, so a default 25%-of-RAM cache invites
                // low-memory jank. 24MB still holds the visible shelves' artwork.
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizeBytes(24L * 1024 * 1024)
                        .build()
                }
                .build()
        }
        // Older builds could cache mirror error pages (HTTP 200 HTML/JSON) in Coil's
        // disk cache under the original image URL. Those entries fail decoding forever,
        // so clear the image caches once when upgrading to the validated-fetch build.
        val cachePrefs = getSharedPreferences(CACHE_PREFS, MODE_PRIVATE)
        if (cachePrefs.getInt(KEY_IMAGE_CACHE_VERSION, 0) != IMAGE_CACHE_VERSION) {
            cachePrefs.edit().putInt(KEY_IMAGE_CACHE_VERSION, IMAGE_CACHE_VERSION).apply()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching {
                    val loader = SingletonImageLoader.get(this@TvAppStoreApp)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
            }
        }
        // Remove APKs left behind by a previous process (install, cancel or crash).
        appScope.launch { InstallFileCleanup.cleanupStale(this@TvAppStoreApp) }
        installController.register()
        installedAppsStore.register()
        installedAppsStore.ensureLoaded()
        // Probe media mirrors in the background so the first detail page does not
        // pay for latency probes on top of image downloads.
        mirrorResolver.warmUp()
        // Check GitHub Releases in the background right after startup; the UI shows
        // a prompt only when a newer version is actually available.
        checkForUpdateOnStartup()
    }

    private companion object {
        const val CACHE_PREFS = "app_cache"
        const val KEY_IMAGE_CACHE_VERSION = "image_cache_version"
        const val IMAGE_CACHE_VERSION = 2

        // The repository copy of the generated catalog (contains server-side homeFeed).
        // GitHub raw mirrors are applied automatically in mainland China; a newer
        // catalogVersion updates apps + home feed on startup or manual refresh.
        const val CATALOG_URL =
            "https://raw.githubusercontent.com/Gokotx/TVAppStore/main/" +
                "android-app/app/src/main/assets/bootstrap_catalog.json"
    }
}