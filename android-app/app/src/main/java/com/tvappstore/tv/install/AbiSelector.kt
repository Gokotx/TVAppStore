package com.tvappstore.tv.install

import android.os.Build
import com.tvappstore.tv.data.model.ApkAsset
import com.tvappstore.tv.data.model.ReleaseInfo

/**
 * Picks the best single installable APK for the current TV: it must run on the device's Android
 * SDK level and match one of its native ABIs. Explicitly excludes Split APKs (.apks/.xapk/.aab)
 * to avoid broken installs.
 *
 * Variants are ranked:
 * 1. APK whose native ABI set contains the device's preferred ABI (single-ABI builds preferred
 *    over multi-ABI ones, in the device's ABI priority order);
 * 2. universal APKs, then APKs whose ABI list is unknown/empty;
 * 3. assets with a declared minSdk (proven compatible) over unknown minSdk, newer/higher
 *    minSdk over older, then a targetSdk that is not below the platform install floor.
 * Assets with minSdk above the device SDK or with only unsupported ABIs are incompatible.
 * Ties keep catalog order so selection is deterministic.
 */
object AbiSelector {
    private const val ABI_UNIVERSAL = "universal"
    private const val TIER_SINGLE_ABI = 4
    private const val TIER_MULTI_ABI = 3
    private const val TIER_UNIVERSAL = 2
    private const val TIER_UNKNOWN_ABI = 1
    private const val TIER_INCOMPATIBLE = 0

    private data class Rank(
        val abiTier: Int,
        val abiOrder: Int,
        val minSdkKnown: Int,
        val minSdk: Int,
        val targetSdkAllowed: Int,
        val targetSdk: Int,
    )

    /**
     * Lowest targetSdk that Android still allows to install: Android 14 (API 34) blocks apps
     * targeting below API 23, Android 15 (API 35) blocks below API 24.
     */
    fun minAllowedTargetSdk(sdkInt: Int): Int = when {
        sdkInt >= 35 -> 24
        sdkInt >= 34 -> 23
        else -> 0
    }

    fun isSdkCompatible(minSdk: Int?, sdkInt: Int): Boolean = minSdk == null || minSdk <= sdkInt

    /** True when [abis] is empty/universal or contains one of the device's supported ABIs. */
    fun isAbiCompatible(abis: Collection<String>, supportedAbis: List<String>): Boolean {
        if (abis.isEmpty()) return true
        if (abis.any { it.equals(ABI_UNIVERSAL, ignoreCase = true) }) return true
        if (supportedAbis.isEmpty()) return false
        return abis.any { it in supportedAbis }
    }

    /** Native ABIs from APK zip entry names (`lib/<abi>/...`), sorted and de-duplicated. */
    fun nativeAbisFromZipEntries(entries: Sequence<String>): List<String> =
        entries.mapNotNull { name ->
            if (!name.startsWith("lib/")) return@mapNotNull null
            val parts = name.split('/')
            if (parts.size >= 3 && parts[1].isNotBlank() && parts[2].isNotBlank()) parts[1] else null
        }.distinct().sorted().toList()

    fun selectBestApk(
        assets: List<ApkAsset>,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList(),
        sdkInt: Int = Build.VERSION.SDK_INT,
        excludedUrls: Set<String> = emptySet(),
    ): ApkAsset? {
        var best: ApkAsset? = null
        var bestRank: Rank? = null
        for (asset in assets) {
            if (asset.isSplitApk || asset.url in excludedUrls) continue
            if (!isSdkCompatible(asset.minSdk, sdkInt)) continue
            val rank = rank(asset, supportedAbis, sdkInt) ?: continue
            if (rank.abiTier == TIER_INCOMPATIBLE) continue
            if (bestRank == null || compareRanks(rank, bestRank) < 0) {
                best = asset
                bestRank = rank
            }
        }
        return best
    }

    /**
     * Selects the best compatible variant across [releases] (newest first). Releases without any
     * compatible, non-excluded asset are skipped so an older release that still supports the
     * device can be used.
     */
    fun selectBestVariant(
        releases: List<ReleaseInfo>,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList(),
        sdkInt: Int = Build.VERSION.SDK_INT,
        excludedUrls: Set<String> = emptySet(),
    ): Pair<ReleaseInfo, ApkAsset>? {
        for (release in releases) {
            val asset = selectBestApk(release.assets, supportedAbis, sdkInt, excludedUrls) ?: continue
            return release to asset
        }
        return null
    }

    private fun rank(asset: ApkAsset, supportedAbis: List<String>, sdkInt: Int): Rank? {
        val abis = asset.abis
        val abiTier: Int
        val abiOrder: Int
        val universal = abis.any { it.equals(ABI_UNIVERSAL, ignoreCase = true) }
        val matched = abis.mapNotNull { abi ->
            val idx = supportedAbis.indexOf(abi)
            if (idx >= 0) idx else null
        }
        when {
            !universal && matched.isNotEmpty() && abis.size == 1 -> {
                abiTier = TIER_SINGLE_ABI
                abiOrder = matched.minOrNull() ?: Int.MAX_VALUE
            }
            !universal && matched.isNotEmpty() -> {
                abiTier = TIER_MULTI_ABI
                abiOrder = matched.minOrNull() ?: Int.MAX_VALUE
            }
            universal -> {
                abiTier = TIER_UNIVERSAL
                abiOrder = Int.MAX_VALUE
            }
            abis.isEmpty() -> {
                abiTier = TIER_UNKNOWN_ABI
                abiOrder = Int.MAX_VALUE
            }
            else -> {
                abiTier = TIER_INCOMPATIBLE
                abiOrder = Int.MAX_VALUE
            }
        }
        val minSdk = asset.minSdk
        val targetSdk = asset.targetSdk
        val floor = minAllowedTargetSdk(sdkInt)
        return Rank(
            abiTier = abiTier,
            abiOrder = abiOrder,
            minSdkKnown = if (minSdk != null) 1 else 0,
            minSdk = minSdk ?: 0,
            targetSdkAllowed = if (targetSdk == null || targetSdk >= floor) 1 else 0,
            targetSdk = targetSdk ?: 0,
        )
    }

    /** Negative when [a] is a better (higher-priority) candidate than [b]. */
    private fun compareRanks(a: Rank, b: Rank): Int {
        if (a.abiTier != b.abiTier) return b.abiTier - a.abiTier
        if (a.abiOrder != b.abiOrder) return a.abiOrder - b.abiOrder
        if (a.minSdkKnown != b.minSdkKnown) return b.minSdkKnown - a.minSdkKnown
        if (a.minSdk != b.minSdk) return b.minSdk - a.minSdk
        if (a.targetSdkAllowed != b.targetSdkAllowed) return b.targetSdkAllowed - a.targetSdkAllowed
        if (a.targetSdk != b.targetSdk) return b.targetSdk - a.targetSdk
        return 0
    }
}
