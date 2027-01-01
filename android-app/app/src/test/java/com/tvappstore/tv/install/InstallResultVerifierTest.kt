package com.tvappstore.tv.install

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallResultVerifierTest {

    private fun info(code: Long, name: String?, time: Long = 1000L) =
        InstalledAppInfo(versionCode = code, versionName = name, lastUpdateTime = time)

    @Test
    fun freshInstallIsDetected() {
        assertTrue(InstallResultVerifier.matchesArchive(1L, "1.0", null, info(1, "1.0")))
        assertTrue(InstallResultVerifier.hasChanged(null, info(1, "1.0")))
    }

    @Test
    fun cancelledFreshInstallIsNotSuccess() {
        assertFalse(InstallResultVerifier.matchesArchive(1L, "1.0", null, null))
        assertFalse(InstallResultVerifier.hasChanged(null, null))
    }

    @Test
    fun upgradeIsDetected() {
        assertTrue(InstallResultVerifier.matchesArchive(2L, "1.1", info(1, "1.0"), info(2, "1.1")))
        assertTrue(InstallResultVerifier.hasChanged(info(1, "1.0"), info(2, "1.1")))
    }

    @Test
    fun cancelledSameVersionReinstallIsNotSuccess() {
        val before = info(1, "1.0", time = 1000L)
        val unchanged = info(1, "1.0", time = 1000L)
        assertFalse(InstallResultVerifier.matchesArchive(1L, "1.0", before, unchanged))
        assertFalse(InstallResultVerifier.hasChanged(before, unchanged))
    }

    @Test
    fun successfulSameVersionReinstallIsDetectedByTimestamp() {
        val before = info(1, "1.0", time = 1000L)
        val reinstalled = info(1, "1.0", time = 2000L)
        assertTrue(InstallResultVerifier.matchesArchive(1L, "1.0", before, reinstalled))
        assertTrue(InstallResultVerifier.hasChanged(before, reinstalled))
    }

    @Test
    fun missingTimestampCannotProveSameVersionReinstall() {
        val before = info(1, "1.0", time = 0L)
        val unchanged = info(1, "1.0", time = 0L)
        assertFalse(InstallResultVerifier.matchesArchive(1L, "1.0", before, unchanged))
        assertFalse(InstallResultVerifier.hasChanged(before, unchanged))
    }

    @Test
    fun wrongInstalledVersionDoesNotMatchArchive() {
        val before = info(1, "1.0")
        val now = info(1, "1.0", time = 2000L)
        assertFalse(InstallResultVerifier.matchesArchive(2L, "1.1", before, now))
    }

    @Test
    fun downgradeDoesNotCountAsUpgradeChange() {
        assertFalse(InstallResultVerifier.hasChanged(info(2, "1.1"), info(1, "1.0")))
        // But if it is the exact archive version, the package really changed.
        assertTrue(InstallResultVerifier.matchesArchive(1L, "1.0", info(2, "1.1"), info(1, "1.0")))
    }

    @Test
    fun versionNameChangeWithSameCodeIsDetected() {
        assertTrue(InstallResultVerifier.hasChanged(info(1, "1.0"), info(1, "1.0.1")))
        assertTrue(InstallResultVerifier.matchesArchive(1L, "1.0.1", info(1, "1.0"), info(1, "1.0.1")))
    }
}
