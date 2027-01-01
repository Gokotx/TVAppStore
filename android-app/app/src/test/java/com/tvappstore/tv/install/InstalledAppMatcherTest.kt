package com.tvappstore.tv.install

import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.ReleaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstalledAppMatcherTest {

    private fun app(id: String, packageName: String) = AppEntry(
        id = id,
        packageName = packageName,
        name = id,
    )

    @Test
    fun matchesCatalogAppByPackageName() {
        val catalogApp = app("demo", "com.example.demo")
        val byPackage = mapOf(catalogApp.packageName to catalogApp)
        val byId = mapOf(catalogApp.id to catalogApp)

        assertEquals(
            catalogApp,
            InstalledAppMatcher.catalogAppFor("com.example.demo", byPackage, byId, emptyMap()),
        )
    }

    @Test
    fun matchesCatalogAppThroughResolvedPackage() {
        val catalogApp = app("demo", "com.example.demo")
        val byPackage = mapOf(catalogApp.packageName to catalogApp)
        val byId = mapOf(catalogApp.id to catalogApp)

        assertEquals(
            catalogApp,
            InstalledAppMatcher.catalogAppFor(
                packageName = "com.example.demo.tv",
                appsByPackageName = byPackage,
                appsById = byId,
                resolvedPackages = mapOf("demo" to "com.example.demo.tv"),
            ),
        )
    }

    @Test
    fun unknownPackageHasNoCatalogApp() {
        val catalogApp = app("demo", "com.example.demo")
        assertNull(
            InstalledAppMatcher.catalogAppFor(
                packageName = "com.other.app",
                appsByPackageName = mapOf(catalogApp.packageName to catalogApp),
                appsById = mapOf(catalogApp.id to catalogApp),
                resolvedPackages = emptyMap(),
            ),
        )
    }

    @Test
    fun updateOnlyOfferedForCatalogAppsWithTargetRelease() {
        val catalogApp = app("demo", "com.example.demo")
        val release = ReleaseInfo(versionName = "2.0.0", versionCode = 20)

        assertTrue(
            InstalledAppMatcher.isUpdateAvailable(
                catalogApp,
                release,
                InstalledAppInfo(19, "1.9.0"),
            ),
        )
        assertFalse(
            InstalledAppMatcher.isUpdateAvailable(
                catalogApp,
                release,
                InstalledAppInfo(20, "2.0.0"),
            ),
        )
        assertFalse(
            InstalledAppMatcher.isUpdateAvailable(
                null,
                release,
                InstalledAppInfo(1, "1.0.0"),
            ),
        )
        assertFalse(
            InstalledAppMatcher.isUpdateAvailable(
                catalogApp,
                null,
                InstalledAppInfo(1, "1.0.0"),
            ),
        )
    }
}
