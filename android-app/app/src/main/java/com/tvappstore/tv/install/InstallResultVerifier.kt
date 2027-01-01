package com.tvappstore.tv.install

/**
 * Pure verification rules for "did this install actually happen". Used when a vendor installer
 * reports a failure/cancel status after the package was already committed, or when the system
 * installer UI returns without any result at all.
 *
 * The rules are deliberately strict: success requires proof that the installed package changed
 * (or a same-version reinstall, proven by a bumped lastUpdateTime). Merely finding the target
 * version already installed is never enough, because that is also true when the user cancelled
 * an update/reinstall of an app that was already at that version.
 */
object InstallResultVerifier {

    /** True when [now] differs from [before] in version or install timestamp. */
    fun hasChanged(before: InstalledAppInfo?, now: InstalledAppInfo?): Boolean {
        if (now == null) return false
        if (before == null) return true
        if (now.versionCode != before.versionCode) return now.versionCode > before.versionCode
        if (!now.versionName.isNullOrBlank() &&
            !before.versionName.isNullOrBlank() &&
            now.versionName != before.versionName
        ) {
            return true
        }
        // Same-version reinstall: PackageManager bumps lastUpdateTime when the package is replaced.
        return before.lastUpdateTime > 0L && now.lastUpdateTime > 0L &&
            now.lastUpdateTime != before.lastUpdateTime
    }

    /**
     * True when [now] is the package/version contained in the pushed APK and the package
     * demonstrably changed compared with [before].
     */
    fun matchesArchive(
        archiveVersionCode: Long?,
        archiveVersionName: String?,
        before: InstalledAppInfo?,
        now: InstalledAppInfo?,
    ): Boolean {
        if (now == null) return false
        if (archiveVersionCode != null) {
            if (now.versionCode != archiveVersionCode) return false
        } else if (!archiveVersionName.isNullOrBlank()) {
            if (now.versionName != archiveVersionName) return false
        } else {
            return false
        }
        if (before == null) return true
        if (now.versionCode != before.versionCode) return true
        if (!now.versionName.isNullOrBlank() &&
            !before.versionName.isNullOrBlank() &&
            now.versionName != before.versionName
        ) {
            return true
        }
        // Same version as before: only a changed install timestamp proves a reinstall. The
        // version already being present (user cancelled) must not be treated as success.
        return before.lastUpdateTime > 0L && now.lastUpdateTime > 0L &&
            now.lastUpdateTime != before.lastUpdateTime
    }
}
