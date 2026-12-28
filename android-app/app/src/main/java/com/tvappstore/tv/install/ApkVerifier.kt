package com.tvappstore.tv.install

import java.io.File
import java.security.MessageDigest

sealed class ApkVerificationResult(val label: String, val localSha256: String) {
    class Verified(localSha256: String) : ApkVerificationResult("verified", localSha256)
    class Unverified(localSha256: String) : ApkVerificationResult("unverified", localSha256)
    class SizeMismatch(localSha256: String) : ApkVerificationResult("size_mismatch", localSha256)
    class HashMismatch(localSha256: String) : ApkVerificationResult("sha256_mismatch", localSha256)
}

object ApkVerifier {
    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            var n: Int
            while (input.read(buf).also { n = it } != -1) {
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Never treats locally computed SHA-256 as official authenticity proof.
     */
    fun verify(file: File, expectedSizeBytes: Long?, trustedSha256: String?): ApkVerificationResult {
        val local = computeSha256(file)
        if (expectedSizeBytes != null && file.length() != expectedSizeBytes) {
            return ApkVerificationResult.SizeMismatch(local)
        }
        if (trustedSha256.isNullOrBlank()) {
            return ApkVerificationResult.Unverified(local)
        }
        return if (local.equals(trustedSha256, ignoreCase = true)) {
            ApkVerificationResult.Verified(local)
        } else {
            ApkVerificationResult.HashMismatch(local)
        }
    }
}