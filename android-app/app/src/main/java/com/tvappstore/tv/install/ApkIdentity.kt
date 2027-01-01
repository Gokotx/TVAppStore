package com.tvappstore.tv.install

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

data class ApkIdentityInfo(
    val packageName: String,
    val versionCode: Long,
    val versionName: String?,
    val label: String?,
    val minSdk: Int?,
    val targetSdk: Int?,
    val nativeAbis: List<String>,
    val signatureSha256: String?,
)

/** Reads manifest identity/signature/ABI data from an APK archive or an installed package. */
object ApkIdentity {
    fun readArchive(context: Context, apkFile: File): ApkIdentityInfo? {
        if (!apkFile.exists() || apkFile.length() <= 0L) return null
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        @Suppress("DEPRECATION")
        val info = runCatching { pm.getPackageArchiveInfo(apkFile.absolutePath, flags) }.getOrNull() ?: return null
        val pkg = info.packageName?.takeIf { it.isNotBlank() } ?: return null
        val appInfo = info.applicationInfo
        val nativeAbis = runCatching {
            ZipFile(apkFile).use { zip -> AbiSelector.nativeAbisFromZipEntries(zip.entries().asSequence().map { it.name }) }
        }.getOrDefault(emptyList())
        val label = runCatching {
            appInfo?.let {
                @Suppress("DEPRECATION")
                it.sourceDir = apkFile.absolutePath
                @Suppress("DEPRECATION")
                it.publicSourceDir = apkFile.absolutePath
                it.loadLabel(pm).toString()
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION") info.versionCode.toLong()
        }
        return ApkIdentityInfo(
            packageName = pkg,
            versionCode = versionCode,
            versionName = info.versionName?.takeIf { it.isNotBlank() },
            label = label,
            minSdk = appInfo?.minSdkVersion?.takeIf { it > 0 },
            targetSdk = appInfo?.targetSdkVersion?.takeIf { it > 0 },
            nativeAbis = nativeAbis,
            signatureSha256 = signatureSha256(info),
        )
    }

    fun readInstalled(context: Context, packageName: String): ApkIdentityInfo? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        @Suppress("DEPRECATION")
        val info = runCatching { pm.getPackageInfo(packageName, flags) }.getOrNull() ?: return null
        val appInfo = info.applicationInfo
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION") info.versionCode.toLong()
        }
        return ApkIdentityInfo(
            packageName = info.packageName,
            versionCode = versionCode,
            versionName = info.versionName?.takeIf { it.isNotBlank() },
            label = runCatching { appInfo?.loadLabel(pm)?.toString() }.getOrNull(),
            minSdk = appInfo?.minSdkVersion?.takeIf { it > 0 },
            targetSdk = appInfo?.targetSdkVersion?.takeIf { it > 0 },
            nativeAbis = emptyList(),
            signatureSha256 = signatureSha256(info),
        )
    }

    fun isCompatible(identity: ApkIdentityInfo, sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        if (!AbiSelector.isSdkCompatible(identity.minSdk, sdkInt)) return false
        val target = identity.targetSdk
        if (target != null && target < AbiSelector.minAllowedTargetSdk(sdkInt)) return false
        if (identity.nativeAbis.isNotEmpty() &&
            !AbiSelector.isAbiCompatible(identity.nativeAbis, Build.SUPPORTED_ABIS.toList())
        ) {
            return false
        }
        return true
    }

    fun signatureMatches(expected: String?, actual: String?): Boolean {
        if (expected.isNullOrBlank()) return true
        if (actual.isNullOrBlank()) return false
        return expected.equals(actual, ignoreCase = true)
    }

    private fun signatureSha256(info: android.content.pm.PackageInfo): String? {
        val certs: Array<android.content.pm.Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo
            when {
                signing == null -> null
                signing.hasMultipleSigners() -> signing.apkContentsSigners
                else -> signing.signingCertificateHistory ?: signing.apkContentsSigners
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        if (certs.isNullOrEmpty()) return null
        val hashes = certs.mapNotNull { cert ->
            runCatching {
                val digest = MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())
                digest.joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.distinct().sorted()
        return hashes.takeIf { it.isNotEmpty() }?.joinToString(",")
    }
}
