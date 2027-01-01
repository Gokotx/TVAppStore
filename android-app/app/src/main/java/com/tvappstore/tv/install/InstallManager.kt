package com.tvappstore.tv.install

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StrictMode
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

data class InstalledAppInfo(
    val versionCode: Long,
    val versionName: String?,
    /** PackageManager lastUpdateTime; changes on reinstall even when the version is identical. */
    val lastUpdateTime: Long = 0L,
)

/** One entry from the device-wide installed package scan. */
data class InstalledPackageRecord(
    val packageName: String,
    val label: String?,
    val versionCode: Long,
    val versionName: String?,
    val isLaunchable: Boolean = false,
)

class InstallManager(private val context: Context) {
    private companion object {
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }

    /**
     * Some vendor ROMs throw or return unexpected values from canRequestPackageInstalls, and
     * the settings screen may not exist at all. Treat a failure as "not allowed yet"; the
     * callers then fall back to the system installer, which shows its own prompt.
     */
    fun canInstallUnknownSources(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }.getOrDefault(false)

    /**
     * Settings screens that can grant "install unknown apps" (or at least get the user close).
     * Vendor ROMs (MIUI, Hisense, Skyworth, YunOS boxes, ...) often ship a different settings
     * layout or omit ACTION_MANAGE_UNKNOWN_APP_SOURCES entirely, so try an ordered fallback
     * chain instead of trusting one intent.
     */
    fun unknownSourcesSettingsIntents(): List<Intent> = buildList {
        val packageUri = Uri.parse("package:${context.packageName}")
        add(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        add(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        // MIUI / HyperOS app permission editor.
        add(
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                putExtra("extra_pkgname", context.packageName)
                putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        add(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        add(
            Intent(Settings.ACTION_APPLICATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        add(
            Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        add(
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        add(
            Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }

    /** Opens the best matching settings screen; false only when nothing can be resolved. */
    fun launchUnknownSourcesSettings(): Boolean {
        for (intent in unknownSourcesSettingsIntents()) {
            if (startIfResolvable(intent)) return true
        }
        return false
    }

    /**
     * Hands the APK to the system package installer UI.
     *
     * Tried in order:
     * 1. content:// URI via FileProvider with both ACTION_VIEW and ACTION_INSTALL_PACKAGE.
     *    This is the path mainstream TV stores use and works on MIUI / HyperOS, TCL / FFALCON,
     *    Hisense VIDAA/JUUI and Huawei EMUI/HarmonyOS 2-4.
     * 2. file:// URI pointing at a copy in the app's external files dir (with the VM
     *    FileUriExposure check relaxed). Only old Chinese ROMs that cannot read content://
     *    URIs need this.
     */
    fun launchSystemInstaller(apkFile: File): Boolean {
        if (!apkFile.exists()) return false
        if (launchWithContentUri(apkFile)) return true
        return launchWithFileUri(apkFile)
    }

    private fun launchWithContentUri(apkFile: File): Boolean {
        val authority = "${context.packageName}.fileprovider"
        val apkUri = runCatching { FileProvider.getUriForFile(context, authority, apkFile) }.getOrNull()
            ?: return false
        for (action in listOf(Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE)) {
            val intent = Intent(action).apply {
                setDataAndType(apkUri, APK_MIME_TYPE)
                clipData = ClipData.newRawUri("apk", apkUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, context.packageName)
            }
            if (startIfResolvable(intent)) return true
        }
        return false
    }

    private fun launchWithFileUri(apkFile: File): Boolean {
        val externalDir = runCatching { context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) }.getOrNull()
            ?: return false
        val target = File(externalDir, apkFile.name)
        val copied = runCatching {
            externalDir.mkdirs()
            if (!(target.exists() && target.length() == apkFile.length())) {
                apkFile.inputStream().use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
            target.exists()
        }.getOrDefault(false)
        if (!copied) return false
        // Old vendor installers only understand file:// URIs; relax the VM check for this hand-off.
        runCatching { StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build()) }
        val fileUri = Uri.fromFile(target)
        for (action in listOf(Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE)) {
            val intent = Intent(action).apply {
                setDataAndType(fileUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, context.packageName)
            }
            if (startIfResolvable(intent)) return true
        }
        return false
    }

    private fun startIfResolvable(intent: Intent): Boolean {
        val resolves = runCatching { intent.resolveActivity(context.packageManager) != null }
            .getOrDefault(false)
        if (!resolves) return false
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun getInstalledVersionCode(packageName: String): Long? = runCatching {
        val info = context.packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()
    }.getOrNull()

    fun getInstalledInfo(packageName: String): InstalledAppInfo? = runCatching {
        val info = context.packageManager.getPackageInfo(packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()
        InstalledAppInfo(
            versionCode = code,
            versionName = info.versionName,
            lastUpdateTime = info.lastUpdateTime,
        )
    }.getOrNull()

    /**
     * Snapshot of every package currently installed for this user. Used to recognise catalog
     * apps whose installed package differs from the catalog's packageName (for example a build
     * distributed under another applicationId).
     */
    fun getAllInstalledPackages(): List<InstalledPackageRecord> = runCatching {
        val pm = context.packageManager
        pm.getInstalledPackages(0).mapNotNull { info ->
            val appInfo = info.applicationInfo ?: return@mapNotNull null
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
            else @Suppress("DEPRECATION") info.versionCode.toLong()
            val label = runCatching { pm.getApplicationLabel(appInfo)?.toString() }.getOrNull()
            InstalledPackageRecord(
                packageName = info.packageName,
                label = label,
                versionCode = code,
                versionName = info.versionName,
                isLaunchable = createLaunchIntent(info.packageName) != null,
            )
        }
    }.getOrDefault(emptyList())

    /**
     * Packages that provide the system Settings UI. Hidden from the Installed list so users
     * cannot uninstall or disable core device settings by mistake.
     *
     * TV vendors name their settings app very differently, so several independent
     * strategies are combined; every match is restricted to system apps.
     */
    fun getSystemSettingsPackages(): Set<String> {
        val packages = mutableSetOf(
            "com.android.settings",
            "com.android.tv.settings",
            "com.android.providers.settings",
        )
        runCatching {
            val pm = context.packageManager
            // 1. Activities that answer the standard Settings intents.
            listOf(
                Intent(Settings.ACTION_SETTINGS).addCategory(Intent.CATEGORY_DEFAULT),
                Intent(Settings.ACTION_SETTINGS),
            ).forEach { intent ->
                runCatching {
                    pm.queryIntentActivities(intent, 0).forEach { resolved ->
                        val info = resolved.activityInfo ?: return@forEach
                        val appInfo = info.applicationInfo ?: return@forEach
                        if (isSystemApp(appInfo) && info.packageName.isNotBlank()) {
                            packages.add(info.packageName)
                        }
                    }
                }
            }
            // 2. Every system package: package-name keyword (e.g. com.xiaomi.mitv.settings)
            //    or a settings-like app label (e.g. "电视设置", "TV Settings").
            pm.getInstalledPackages(0).forEach { pkgInfo ->
                val appInfo = pkgInfo.applicationInfo ?: return@forEach
                if (!isSystemApp(appInfo)) return@forEach
                val pkg = pkgInfo.packageName.orEmpty()
                if (pkg.contains("setting", ignoreCase = true)) {
                    packages.add(pkg)
                    return@forEach
                }
                val label = runCatching { pm.getApplicationLabel(appInfo)?.toString()?.trim() }
                    .getOrNull()
                    .orEmpty()
                if (looksLikeSettingsLabel(label)) packages.add(pkg)
            }
        }
        return packages
    }

    private fun isSystemApp(appInfo: android.content.pm.ApplicationInfo): Boolean =
        (appInfo.flags and (
            android.content.pm.ApplicationInfo.FLAG_SYSTEM or
                android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
            )) != 0

    private fun looksLikeSettingsLabel(label: String): Boolean {
        if (label.isEmpty()) return false
        val lower = label.lowercase(Locale.ROOT)
        if (lower == "settings" || lower.endsWith(" settings")) return true
        if (label == "设置" || label.endsWith("设置") || label == "设置中心") return true
        return false
    }

    /** Launcher icon of an installed package, or null when unavailable. */
    fun getInstalledAppIcon(packageName: String): android.graphics.drawable.Drawable? = runCatching {
        context.packageManager.getApplicationIcon(packageName)
    }.getOrNull()

    /** Fresh record for one installed package, or null once it is uninstalled. */
    fun getInstalledPackageRecord(packageName: String): InstalledPackageRecord? = runCatching {
        val pm = context.packageManager
        val info = pm.getPackageInfo(packageName, 0)
        val appInfo = info.applicationInfo ?: return null
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()
        val label = runCatching { pm.getApplicationLabel(appInfo)?.toString() }.getOrNull()
        InstalledPackageRecord(
            packageName = info.packageName,
            label = label,
            versionCode = code,
            versionName = info.versionName,
            isLaunchable = createLaunchIntent(info.packageName) != null,
        )
    }.getOrNull()

    /** Launcher intent for an installed app (leanback launcher first, then the regular one). */
    fun createLaunchIntent(packageName: String): Intent? {
        val pm = context.packageManager
        val intent = runCatching { pm.getLeanbackLaunchIntentForPackage(packageName) }.getOrNull()
            ?: runCatching { pm.getLaunchIntentForPackage(packageName) }.getOrNull()
        return intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createUninstallIntent(packageName: String): Intent =
        Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun isInstalled(packageName: String): Boolean =
        getInstalledVersionCode(packageName) != null || runCatching {
            context.packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            true
        }.getOrDefault(false)
}
