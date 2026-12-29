package com.tvappstore.tv.install

import com.tvappstore.tv.data.model.ReleaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionComparatorTest {

    @Test
    fun versionNamesCompareNaturally() {
        assertTrue(AppVersionComparator.compareVersionNames("0.10.0", "0.2.0") > 0)
        assertTrue(AppVersionComparator.compareVersionNames("v1.2.3", "1.2.2") > 0)
        assertTrue(AppVersionComparator.compareVersionNames("2.0.0-beta.2", "2.0.0-beta.1") > 0)
        assertTrue(AppVersionComparator.compareVersionNames("2.0.0", "2.0.0-beta.1") > 0)
        assertTrue(AppVersionComparator.compareVersionNames("0.2", "0.2.0") < 0)
        assertEquals(0, AppVersionComparator.compareVersionNames("V1.2.3", "1.2.3"))
        assertEquals(0, AppVersionComparator.compareVersionNames("1.0", "1.0"))
    }

    @Test
    fun versionCodeWinsWhenCatalogProvidesIt() {
        val target = ReleaseInfo(versionName = "0.1.0", versionCode = 5)
        assertTrue(AppVersionComparator.isUpdateAvailable(target, InstalledAppInfo(4, "9.9.9")))
        assertFalse(AppVersionComparator.isUpdateAvailable(target, InstalledAppInfo(5, "0.1.0")))
        assertFalse(AppVersionComparator.isUpdateAvailable(target, InstalledAppInfo(6, "0.0.1")))
    }

    @Test
    fun fallsBackToVersionNameWithoutCatalogVersionCode() {
        val target = ReleaseInfo(versionName = "1.4.0")
        assertTrue(AppVersionComparator.isUpdateAvailable(target, InstalledAppInfo(1, "1.3.9")))
        assertFalse(AppVersionComparator.isUpdateAvailable(target, InstalledAppInfo(1, "1.4.0")))
        assertFalse(AppVersionComparator.isUpdateAvailable(target, InstalledAppInfo(1, "1.5.0")))
        assertFalse(AppVersionComparator.isUpdateAvailable(target, InstalledAppInfo(1, null)))
        assertFalse(AppVersionComparator.isUpdateAvailable(ReleaseInfo(versionName = "1.0.0"), InstalledAppInfo(1, null)))
    }
}
