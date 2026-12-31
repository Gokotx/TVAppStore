package com.tvappstore.tv.data.repository

import com.tvappstore.tv.data.model.AppEntry

/**
 * Helpers for keeping persisted catalog rows compatible with the current client model.
 */
internal object CatalogPersistence {
    /**
     * Bump when persisted AppEntry JSON gains fields that older clients did not store.
     * Version 2 adds AppEntry.versionName (added in TVAppStore 0.1.1).
     */
    const val DATA_SCHEMA_VERSION = 2

    /**
     * Fill fields missing from legacy persisted rows using data already present in the
     * same catalog entry. Never invents values when the source field is absent.
     */
    fun normalizeForCurrentSchema(app: AppEntry): AppEntry {
        if (!app.versionName.isNullOrBlank()) return app
        val newestReleaseVersion = app.releases
            .firstOrNull()
            ?.versionName
            ?.takeIf { it.isNotBlank() }
            ?: return app
        return app.copy(versionName = newestReleaseVersion)
    }
}
