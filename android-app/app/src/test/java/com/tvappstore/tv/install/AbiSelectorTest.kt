package com.tvappstore.tv.install

import com.tvappstore.tv.data.model.ApkAsset
import com.tvappstore.tv.data.model.ReleaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AbiSelectorTest {
    private fun asset(
        name: String,
        abis: List<String> = emptyList(),
        minSdk: Int? = null,
        targetSdk: Int? = null,
        split: Boolean = false,
    ) = ApkAsset(
        url = "https://example.com/$name",
        fileName = name,
        abis = abis,
        minSdk = minSdk,
        targetSdk = targetSdk,
        isSplitApk = split,
        sourceType = "github_release",
    )

    private fun release(version: String, vararg assets: ApkAsset) =
        ReleaseInfo(versionName = version, assets = assets.toList())

    @Test
    fun picksSingleAbiVariantInDeviceAbiPriorityOrder() {
        val v7a = asset("app-armv7.apk", abis = listOf("armeabi-v7a"))
        val arm64 = asset("app-arm64.apk", abis = listOf("arm64-v8a"))
        val picked = AbiSelector.selectBestApk(
            listOf(v7a, arm64),
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            sdkInt = 30,
        )
        assertEquals(arm64, picked)
    }

    @Test
    fun skipsVariantsWhoseMinSdkIsAboveDeviceSdk() {
        val android5 = asset("termux-android-5-arm64.apk", abis = listOf("arm64-v8a"), minSdk = 21, targetSdk = 28)
        val android7 = asset("termux-android-7-arm64.apk", abis = listOf("arm64-v8a"), minSdk = 24, targetSdk = 28)
        val assets = listOf(android5, android7)
        val device = listOf("arm64-v8a")

        // Newer Android TV: the more specific (higher minSdk) compatible build wins.
        assertEquals(android7, AbiSelector.selectBestApk(assets, device, sdkInt = 30))
        // Android 7 TV: both work, still prefer the Android 7 build.
        assertEquals(android7, AbiSelector.selectBestApk(assets, device, sdkInt = 24))
        // Android 5 TV: the Android 7 build is not installable, fall back to the Android 5 one.
        assertEquals(android5, AbiSelector.selectBestApk(assets, device, sdkInt = 22))
        assertNull(AbiSelector.selectBestApk(listOf(android7), device, sdkInt = 23))
    }

    @Test
    fun prefersExactAbiOverFatThenUniversalThenUnknownAbis() {
        val fat = asset("app-universal.apk", abis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86"))
        val single = asset("app-arm64.apk", abis = listOf("arm64-v8a"))
        val universal = asset("app-universal-tag.apk", abis = listOf("universal"))
        val unknown = asset("app-unknown.apk")
        val device = listOf("arm64-v8a")

        assertEquals(single, AbiSelector.selectBestApk(listOf(universal, fat, unknown, single), device, 30))
        assertEquals(fat, AbiSelector.selectBestApk(listOf(universal, unknown, fat), device, 30))
        assertEquals(universal, AbiSelector.selectBestApk(listOf(unknown, universal), device, 30))
        assertEquals(unknown, AbiSelector.selectBestApk(listOf(unknown), device, 30))
    }

    @Test
    fun rejectsIncompatibleAbisAndSplitApks() {
        val x86 = asset("app-x86.apk", abis = listOf("x86"))
        val split = asset("app-arm64.apk", abis = listOf("arm64-v8a"), split = true)
        val device = listOf("arm64-v8a")

        assertNull(AbiSelector.selectBestApk(listOf(x86), device, 30))
        assertNull(AbiSelector.selectBestApk(listOf(split), device, 30))
        assertNull(AbiSelector.selectBestApk(emptyList(), device, 30))
        // 64-bit-only TV cannot run a 32-bit-only APK.
        assertNull(
            AbiSelector.selectBestApk(
                listOf(asset("app-v7a.apk", abis = listOf("armeabi-v7a"))),
                supportedAbis = listOf("arm64-v8a"),
                sdkInt = 30,
            ),
        )
    }

    @Test
    fun avoidsVariantsBlockedByPlatformTargetSdkFloor() {
        val old = asset("app-old-target.apk", minSdk = 16, targetSdk = 22)
        val newer = asset("app-new-target.apk", minSdk = 16, targetSdk = 24)

        // Android 15 (API 35) refuses targetSdk < 24, so the newer target wins even if listed second.
        assertEquals(newer, AbiSelector.selectBestApk(listOf(old, newer), listOf("arm64-v8a"), sdkInt = 35))
        // Below the floor, higher targetSdk is still preferred but doesn't exclude the old one.
        assertEquals(newer, AbiSelector.selectBestApk(listOf(old, newer), listOf("arm64-v8a"), sdkInt = 33))
        assertEquals(old, AbiSelector.selectBestApk(listOf(old), listOf("arm64-v8a"), sdkInt = 33))
        assertEquals(24, AbiSelector.minAllowedTargetSdk(35))
        assertEquals(23, AbiSelector.minAllowedTargetSdk(34))
        assertEquals(0, AbiSelector.minAllowedTargetSdk(33))
    }

    @Test
    fun tieKeepsCatalogOrder() {
        val first = asset("first.apk", abis = listOf("arm64-v8a"), minSdk = 24, targetSdk = 34)
        val second = asset("second.apk", abis = listOf("arm64-v8a"), minSdk = 24, targetSdk = 34)
        assertEquals(first, AbiSelector.selectBestApk(listOf(first, second), listOf("arm64-v8a"), sdkInt = 30))
    }

    @Test
    fun selectBestVariantFallsBackToOlderReleaseAndSkipsExcludedUrls() {
        val tooNew = asset("v2-arm64.apk", abis = listOf("arm64-v8a"), minSdk = 31)
        val latest = release("2.0", tooNew)
        val v1Arm64 = asset("v1-arm64.apk", abis = listOf("arm64-v8a"), minSdk = 23)
        val v1V7a = asset("v1-v7a.apk", abis = listOf("armeabi-v7a"), minSdk = 23)
        val older = release("1.0", v1V7a, v1Arm64)
        val device = listOf("arm64-v8a", "armeabi-v7a")

        val picked = AbiSelector.selectBestVariant(listOf(latest, older), device, sdkInt = 29)
        assertEquals(older to v1Arm64, picked)

        // Simulates a downloaded APK that turned out incompatible: its URL is excluded.
        val fallback = AbiSelector.selectBestVariant(
            listOf(latest, older),
            device,
            sdkInt = 30,
            excludedUrls = setOf(v1Arm64.url),
        )
        assertEquals(older to v1V7a, fallback)
        assertNull(
            AbiSelector.selectBestVariant(
                listOf(older),
                device,
                sdkInt = 30,
                excludedUrls = setOf(v1Arm64.url, v1V7a.url),
            ),
        )
    }

    @Test
    fun nativeAbisComeFromLibEntriesOnly() {
        val names = sequenceOf(
            "AndroidManifest.xml",
            "classes.dex",
            "lib/arm64-v8a/",
            "lib/arm64-v8a/libfoo.so",
            "lib/arm64-v8a/libbar.so",
            "lib/armeabi-v7a/libfoo.so",
            "assets/lib/x86/fake.so",
        )
        assertEquals(listOf("arm64-v8a", "armeabi-v7a"), AbiSelector.nativeAbisFromZipEntries(names))
        assertEquals(emptyList<String>(), AbiSelector.nativeAbisFromZipEntries(sequenceOf("classes.dex")))
    }

    @Test
    fun downloadedApkCompatibilityChecksSdkAndNativeAbis() {
        val device = listOf("arm64-v8a", "armeabi-v7a")
        assertTrue(AbiSelector.isSdkCompatible(28, 30))
        assertTrue(AbiSelector.isSdkCompatible(null, 30))
        assertFalse(AbiSelector.isSdkCompatible(31, 30))

        assertTrue(AbiSelector.isAbiCompatible(emptyList(), device))
        assertTrue(AbiSelector.isAbiCompatible(listOf("x86", "arm64-v8a"), device))
        assertFalse(AbiSelector.isAbiCompatible(listOf("x86"), device))
        assertFalse(AbiSelector.isAbiCompatible(listOf("x86_64"), device))
    }
}
