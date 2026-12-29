package com.tvappstore.tv.install

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Test

class InstallCompatibilityTest {
    @Test
    fun sessionFailureStatusesMapToActionableErrors() {
        assertEquals(InstallError.BLOCKED, AppInstallController.mapSessionFailureError(PackageInstaller.STATUS_FAILURE_BLOCKED))
        assertEquals(InstallError.CONFLICT, AppInstallController.mapSessionFailureError(PackageInstaller.STATUS_FAILURE_CONFLICT))
        assertEquals(InstallError.STORAGE, AppInstallController.mapSessionFailureError(PackageInstaller.STATUS_FAILURE_STORAGE))
        assertEquals(InstallError.INCOMPATIBLE, AppInstallController.mapSessionFailureError(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE))
        assertEquals(InstallError.INVALID, AppInstallController.mapSessionFailureError(PackageInstaller.STATUS_FAILURE_INVALID))
        assertEquals(InstallError.SYSTEM_UNRESPONSIVE, AppInstallController.mapSessionFailureError(PackageInstaller.STATUS_FAILURE_TIMEOUT))
        assertEquals(InstallError.CANCELLED, AppInstallController.mapSessionFailureError(PackageInstaller.STATUS_FAILURE_ABORTED))
        assertEquals(InstallError.INSTALL_FAILED, AppInstallController.mapSessionFailureError(PackageInstaller.STATUS_FAILURE))
    }

    @Test
    fun watchdogWaitsLongerOnlyWhenSilentUpdateIsPossible() {
        // Android 12+, APK targets 29+, existing app was installed by us -> silent update possible.
        assertEquals(
            AppInstallController.SILENT_INSTALL_TIMEOUT_MS,
            AppInstallController.sessionResponseTimeoutMs(sdkInt = 31, archiveTargetSdk = 29, installedBySelf = true),
        )
        // Short timeout before Android 12.
        assertEquals(
            AppInstallController.SESSION_RESPONSE_TIMEOUT_MS,
            AppInstallController.sessionResponseTimeoutMs(sdkInt = 30, archiveTargetSdk = 34, installedBySelf = true),
        )
        // Short timeout when the APK targets below Android 10.
        assertEquals(
            AppInstallController.SESSION_RESPONSE_TIMEOUT_MS,
            AppInstallController.sessionResponseTimeoutMs(sdkInt = 34, archiveTargetSdk = 28, installedBySelf = true),
        )
        // Short timeout when another installer (adb / system installer) owns the installed app.
        assertEquals(
            AppInstallController.SESSION_RESPONSE_TIMEOUT_MS,
            AppInstallController.sessionResponseTimeoutMs(sdkInt = 34, archiveTargetSdk = 34, installedBySelf = false),
        )
        // Unknown targetSdk falls back to the short timeout.
        assertEquals(
            AppInstallController.SESSION_RESPONSE_TIMEOUT_MS,
            AppInstallController.sessionResponseTimeoutMs(sdkInt = 34, archiveTargetSdk = null, installedBySelf = true),
        )
    }
}
