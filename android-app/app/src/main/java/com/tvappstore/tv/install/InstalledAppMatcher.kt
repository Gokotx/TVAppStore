package com.tvappstore.tv.install

import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.ReleaseInfo

/**
 * Pure matching helpers between packages installed on the device and the bundled catalog.
 * Kept free of Android APIs so the matching and update-decision rules stay unit-testable.
 */
object InstalledAppMatcher {
    /**
     * Finds the catalog app for an installed [packageName]. The catalog package name is
     * authoritative; [resolvedPackages] (appId -> real installed package) covers releases whose
     * APK declares another applicationId.
     */
    fun catalogAppFor(
        packageName: String,
        appsByPackageName: Map<String, AppEntry>,
        appsById: Map<String, AppEntry>,
        resolvedPackages: Map<String, String>,
    ): AppEntry? {
        appsByPackageName[packageName]?.let { return it }
        val appId = resolvedPackages.entries.firstOrNull { it.value == packageName }?.key ?: return null
        return appsById[appId]
    }

    /**
     * Only a catalog app with a compatible target release can be upgraded; installed apps that
     * are not in the catalog never offer an update.
     */
    fun isUpdateAvailable(
        catalogApp: AppEntry?,
        targetRelease: ReleaseInfo?,
        installed: InstalledAppInfo,
    ): Boolean {
        if (catalogApp == null || targetRelease == null) return false
        return AppVersionComparator.isUpdateAvailable(targetRelease, installed)
    }
}
