package com.tvappstore.tv

import android.app.Application
import com.tvappstore.tv.data.local.TvAppStoreDatabase
import com.tvappstore.tv.data.repository.CatalogRepository
import com.tvappstore.tv.download.ApkDownloadEngine
import com.tvappstore.tv.install.AppInstallController
import com.tvappstore.tv.install.InstallManager
import com.tvappstore.tv.ui.i18n.loadSavedLanguage
import com.tvappstore.tv.update.AppUpdateChecker
import java.io.File

class TvAppStoreApp : Application() {
    val database by lazy { TvAppStoreDatabase.getInstance(this) }
    val repository by lazy {
        CatalogRepository(
            context = this,
            dao = database.appDao(),
            remoteCatalogUrls = emptyList(), // Configure GitHub Pages / Release URL in Phase 4
        )
    }
    val updateChecker by lazy { AppUpdateChecker() }
    val installManager by lazy { InstallManager(this) }
    val downloadEngine by lazy {
        ApkDownloadEngine(
            downloadDir = File(cacheDir, "downloads"),
            languageProvider = { loadSavedLanguage(this) },
        )
    }
    val installController by lazy {
        AppInstallController(
            context = this,
            installManager = installManager,
            downloadEngine = downloadEngine,
        )
    }

    override fun onCreate() {
        super.onCreate()
        installController.register()
    }
}