package com.tvappstore.tv.install

import com.tvappstore.tv.data.model.ReleaseInfo

/**
 * Decides whether the catalog release is newer than the build installed on this device.
 * Real versionCode wins when both sides have one; otherwise version names are compared
 * with a natural order (numeric segments numerically, leading "v" ignored).
 */
object AppVersionComparator {
    fun isUpdateAvailable(release: ReleaseInfo, installed: InstalledAppInfo): Boolean {
        val targetCode = release.versionCode
        if (targetCode != null) {
            if (targetCode != installed.versionCode) return targetCode > installed.versionCode
            return false
        }
        val target = release.versionName
        val current = installed.versionName
        if (target.isNullOrBlank() || current.isNullOrBlank()) return false
        return compareVersionNames(target, current) > 0
    }

    fun compareVersionNames(a: String, b: String): Int {
        val pa = tokenize(a)
        val pb = tokenize(b)
        if (pa.isEmpty() || pb.isEmpty()) return 0
        val count = maxOf(pa.size, pb.size)
        for (i in 0 until count) {
            val x = pa.getOrNull(i)
            val y = pb.getOrNull(i)
            // Running out of numeric segments makes a version older ("1.0" < "1.0.1"), but a
            // trailing alpha tag marks a pre-release, so "1.0" is newer than "1.0-beta".
            if (x == null && y == null) return 0
            if (x == null) return if (y!!.toLongOrNull() != null) -1 else 1
            if (y == null) return if (x.toLongOrNull() != null) 1 else -1
            val xNum = x.toLongOrNull()
            val yNum = y.toLongOrNull()
            val cmp = when {
                xNum != null && yNum != null -> xNum.compareTo(yNum)
                xNum != null -> 1
                yNum != null -> -1
                else -> x.compareTo(y, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    private fun tokenize(version: String): List<String> {
        val trimmed = version.trim().removePrefix("v").removePrefix("V")
        return Regex("[0-9]+|[A-Za-z]+").findAll(trimmed).map { it.value.lowercase() }.toList()
    }
}
