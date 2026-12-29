package com.tvappstore.tv.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvRomProfileTest {
    private val noPackages: (String) -> Boolean = { false }

    private fun detect(
        manufacturer: String = "Google",
        brand: String = "google",
        model: String = "sdk_gphone64_x86_64",
        display: String = "sdk_gphone64_x86_64-userdebug 14",
        fingerprint: String = "google/sdk_gphone64_x86_64/emu64xa:14",
        hasPackage: (String) -> Boolean = noPackages,
    ) = TvRomProfile.detect(manufacturer, brand, model, display, fingerprint, hasPackage)

    @Test
    fun aospDevicesKeepSessionFirst() {
        val profile = detect()
        assertEquals(TvRomFamily.AOSP, profile.family)
        assertFalse(profile.preferSystemInstaller)
    }

    @Test
    fun xiaomiAndMiTvPreferSystemInstaller() {
        val mi = detect(manufacturer = "Xiaomi", brand = "Redmi", model = "MiTV-MSSP3")
        assertEquals(TvRomFamily.XIAOMI, mi.family)
        assertTrue(mi.preferSystemInstaller)

        val byPackage = detect(hasPackage = { it == "com.miui.packageinstaller" })
        assertEquals(TvRomFamily.XIAOMI, byPackage.family)
    }

    @Test
    fun foreignTvsAreDetectedByBrandOrVendorPackages() {
        assertEquals(TvRomFamily.TCL, detect(manufacturer = "TCL", brand = "FFALCON").family)
        assertEquals(TvRomFamily.TCL, detect(hasPackage = { it == "com.tcl.cyberui" }).family)
        assertEquals(TvRomFamily.HISENSE, detect(manufacturer = "Hisense", brand = "VIDAA", display = "VIDAA_TV").family)
        assertEquals(TvRomFamily.HUAWEI, detect(manufacturer = "HUAWEI", brand = "HUAWEI", display = "HarmonyOS").family)
        assertEquals(TvRomFamily.SKYWORTH, detect(manufacturer = "Skyworth", brand = "Coocaa").family)
    }

    @Test
    fun yunosIsCheckedBeforeGenericVendors() {
        val profile = detect(manufacturer = "YunOS", brand = "YunOS", model = "MagicBox", display = "YunOS TV 3.0")
        assertEquals(TvRomFamily.YUNOS, profile.family)
        assertTrue(profile.preferSystemInstaller)
    }
}
