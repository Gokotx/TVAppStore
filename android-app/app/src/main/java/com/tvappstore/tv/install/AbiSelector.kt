package com.tvappstore.tv.install

import android.os.Build
import com.tvappstore.tv.data.model.ApkAsset

/**
 * Picks the best single installable APK for the current TV device ABI.
 * Explicitly excludes Split APKs (.apks/.xapk/.aab) to avoid broken installs.
 */
object AbiSelector {
    fun selectBestApk(
        assets: List<ApkAsset>,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList(),
    ): ApkAsset? {
        val installable = assets.filter { !it.isSplitApk }
        if (installable.isEmpty()) return null

        for (abi in supportedAbis) {
            installable.firstOrNull { abi in it.abis }?.let { return it }
        }
        installable.firstOrNull { "universal" in it.abis }?.let { return it }
        return installable.firstOrNull { it.abis.isEmpty() }
    }
}