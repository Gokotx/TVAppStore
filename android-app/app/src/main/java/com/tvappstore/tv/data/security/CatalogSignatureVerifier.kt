package com.tvappstore.tv.data.security

import android.util.Base64
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Verifies catalog Ed25519 signatures and enforces monotonic catalogVersion rollback protection.
 */
object CatalogSignatureVerifier {
    fun isVersionAcceptable(incomingVersion: Long, lastAcceptedVersion: Long?): Boolean {
        if (incomingVersion < 1L) return false
        return lastAcceptedVersion == null || incomingVersion >= lastAcceptedVersion
    }

    fun verifyEd25519(
        contentHash: String,
        signatureBase64: String,
        publicKeyBase64Der: String,
    ): Boolean = runCatching {
        val keyBytes = Base64.decode(publicKeyBase64Der, Base64.DEFAULT)
        val publicKey: PublicKey = KeyFactory.getInstance("Ed25519")
            .generatePublic(X509EncodedKeySpec(keyBytes))
        val verifier = Signature.getInstance("Ed25519")
        verifier.initVerify(publicKey)
        verifier.update(contentHash.toByteArray(Charsets.UTF_8))
        verifier.verify(Base64.decode(signatureBase64, Base64.DEFAULT))
    }.getOrDefault(false)
}