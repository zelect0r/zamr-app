package dev.zelect0r.zamr.data

import java.net.HttpURLConnection
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.HttpsURLConnection

/**
 * Pins the TLS certificates of the app's own endpoints (the feed host and the
 * GitHub API). Third-party hosts (e.g. screenshot CDNs) have no pin and simply
 * use system certificate validation — a pin check is only mandatory for hosts
 * listed in [PINS].
 *
 * A pin is the base64 SHA-256 of the leaf certificate's SubjectPublicKeyInfo.
 * Update entries when GitHub rotates the serving keys.
 */
object CertPinner {
    internal val PINS = mapOf(
        // zelect0r.github.io (GitHub Pages) — SPKI SHA-256
        "zelect0r.github.io" to "hh8w9scWTKIE1jzFVWrR8UR+k6mwnz51Mz0iTzttIOA=",
        // raw.githubusercontent.com — SPKI SHA-256 (same edge as GitHub Pages)
        "raw.githubusercontent.com" to "hh8w9scWTKIE1jzFVWrR8UR+k6mwnz51Mz0iTzttIOA=",
        // api.github.com — SPKI SHA-256
        "api.github.com" to "P5437A6f5e2OnunPOzNhRV2iWeOE1XGTN9xskQ53yTk=",
    )

    /**
     * Returns true if the connection is acceptable:
     * - hosts with a configured pin must match it exactly;
     * - hosts without a pin are accepted (system TLS validation already ran).
     */
    fun verify(conn: HttpURLConnection): Boolean {
        if (conn !is HttpsURLConnection) return false
        val expected = PINS[conn.url.host] ?: return true
        val certs = runCatching { conn.serverCertificates }.getOrNull() ?: return false
        if (certs.isEmpty()) return false
        val leaf = certs[0] as? X509Certificate ?: return false
        val spki = leaf.publicKey.encoded
        val digest = MessageDigest.getInstance("SHA-256").digest(spki)
        val pin = Base64.getEncoder().encodeToString(digest)
        return pin == expected
    }
}
