package com.tvappstore.tv.install

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** TV ROM families whose package installer differs from AOSP in ways that affect in-app installs. */
enum class TvRomFamily {
    AOSP,
    XIAOMI,
    HUAWEI,
    TCL,
    HISENSE,
    SKYWORTH,
    YUNOS,
}

/**
 * Detection of TV ROM families whose package installer behaves differently from AOSP:
 *
 * - Xiaomi MIUI / HyperOS (including Mi TV / Redmi TV): the Chinese package installer has a long
 *   history of breaking the PackageInstaller session API (android-in-china/Compatibility#28),
 *   and Mi TV can silently ignore a committed session without ever showing a confirmation UI.
 * - TCL / FFALCON (雷鸟) domestic firmware: the package verifier rejects non-interactive installs
 *   and only lets apps hand the APK to the system installer UI.
 * - Hisense VIDAA / JUUI Android models: sessions may be committed without ever producing a
 *   confirmation page; handing the APK to the system installer is the known working path.
 * - Huawei / Honor (EMUI / HarmonyOS 2-4): Pure Mode / 增强防护 screens installs and the system
 *   installer has its own flow, so going straight to it avoids a stuck session.
 * - Skyworth / Coocaa (酷开): domestic firmware restricts installs from third-party stores.
 * - YunOS / AliOS (天猫魔盒 etc.): the replaced package installer often does not start from a
 *   PackageInstaller session at all.
 *
 * Detection uses public Build fields plus well-known vendor package names (we hold
 * QUERY_ALL_PACKAGES). A wrong guess is harmless: both install paths fall back to the other one.
 */
class TvRomProfile(
    val family: TvRomFamily,
) {
    /** True when the system installer UI is the safer primary path (sessions are known-flaky). */
    val preferSystemInstaller: Boolean
        get() = family != TvRomFamily.AOSP

    companion object {
        fun detect(context: Context): TvRomProfile {
            val pm = context.packageManager
            val hasPackage: (String) -> Boolean = { pkg ->
                runCatching {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                    true
                }.getOrDefault(false)
            }
            return detect(
                manufacturer = Build.MANUFACTURER.orEmpty(),
                brand = Build.BRAND.orEmpty(),
                model = Build.MODEL.orEmpty(),
                display = Build.DISPLAY.orEmpty(),
                fingerprint = Build.FINGERPRINT.orEmpty(),
                hasPackage = hasPackage,
            )
        }

        /** Pure detection core so it can be unit tested without an Android device. */
        fun detect(
            manufacturer: String,
            brand: String,
            model: String,
            display: String,
            fingerprint: String,
            hasPackage: (String) -> Boolean,
        ): TvRomProfile {
            val identity = listOf(manufacturer, brand, model, display, fingerprint)
                .joinToString(" ")
                .lowercase()
            fun matches(vararg keys: String) = keys.any { it in identity }

            return when {
                // YunOS / AliOS replaces the package installer; check before generic vendors.
                matches("yunos", "alios", "aliyun") ||
                    hasPackage("com.yunos.tvlauncher") ||
                    hasPackage("com.yunos.tvtaobao") ||
                    hasPackage("com.yunos.tv") ->
                    TvRomProfile(TvRomFamily.YUNOS)

                matches("xiaomi", "redmi", "poco", "miui", "hyperos", "mitv") ||
                    hasPackage("com.miui.packageinstaller") ||
                    hasPackage("com.miui.securitycenter") ||
                    hasPackage("com.xiaomi.mitv.tvmanager") ||
                    hasPackage("com.mitv.tvhome") ->
                    TvRomProfile(TvRomFamily.XIAOMI)

                matches("huawei", "honor", "harmony", "emui") ||
                    hasPackage("com.huawei.systemmanager") ||
                    hasPackage("com.huawei.android.launcher") ||
                    hasPackage("com.huawei.appmarket") ->
                    TvRomProfile(TvRomFamily.HUAWEI)

                matches("ffalcon", "tcl") ||
                    hasPackage("com.tcl.cyberui") ||
                    hasPackage("com.tcl.appmarket2") ||
                    hasPackage("com.tcl.guard") ->
                    TvRomProfile(TvRomFamily.TCL)

                matches("hisense", "vidaa", "juui") ->
                    TvRomProfile(TvRomFamily.HISENSE)

                matches("skyworth", "coocaa") ->
                    TvRomProfile(TvRomFamily.SKYWORTH)

                else -> TvRomProfile(TvRomFamily.AOSP)
            }
        }
    }
}
