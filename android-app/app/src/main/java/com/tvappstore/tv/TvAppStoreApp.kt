package com.tvappstore.tv

import android.app.Application
import com.tvappstore.tv.data.local.TvAppStoreDatabase
import com.tvappstore.tv.data.repository.CatalogRepository

class TvAppStoreApp : Application() {
    val database by lazy { TvAppStoreDatabase.getInstance(this) }
    val repository by lazy {
        CatalogRepository(
            context = this,
            dao = database.appDao(),
            remoteCatalogUrls = emptyList(), // Configure GitHub Pages / Release URL in Phase 4
        )
    }
}