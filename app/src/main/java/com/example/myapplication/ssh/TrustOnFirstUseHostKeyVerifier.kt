package com.example.myapplication.ssh

import android.util.Base64
import net.schmizz.sshj.common.Buffer
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import java.security.MessageDigest
import java.security.PublicKey

/**
 * Trust-On-First-Use host key verification.
 *
 * The first time a server is contacted, its SHA-256 fingerprint is saved in
 * encrypted preferences. Every later connection must present the same key;
 * otherwise the connection is rejected and the user can explicitly reset the
 * saved key from Settings.
 */
class TrustOnFirstUseHostKeyVerifier(
    private val configHost: String,
    private val configPort: Int,
    private val securityHelper: SecurityHelper
) : HostKeyVerifier {

    override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
        val fingerprint = fingerprint(key)
        val stored = securityHelper.getHostKeyFingerprint(configHost, configPort)
        if (stored == null) {
            securityHelper.saveHostKeyFingerprint(configHost, configPort, fingerprint)
            return true
        }
        return stored == fingerprint
    }

    override fun findExistingAlgorithms(hostname: String, port: Int): List<String> = emptyList()

    companion object {
        fun fingerprint(key: PublicKey): String {
            // Use the SSH wire encoding of the public key (same blob as OpenSSH)
            // rather than the JCA X.509 encoding, so displayed fingerprints match
            // the ones shown by `ssh-keygen -lf`.
            val keyBlob = Buffer.PlainBuffer().putPublicKey(key).compactData
            val digest = MessageDigest.getInstance("SHA-256").digest(keyBlob)
            return "SHA256:" + Base64.encodeToString(
                digest,
                Base64.NO_WRAP or Base64.NO_PADDING
            )
        }
    }
}
