package dev.zelect0r.zamr.data

import java.net.HttpURLConnection
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.HttpsURLConnection

/**
 * Pins the TLS certificate of the feed host (zelect0r.github.io).
 *
 * The pin is the base64 SHA-256 of the leaf certificate's SubjectPublicKeyInfo.
 * Update EXPECTED_SPKI_SHA256 entries when GitHub rotates the serving keys.
 */
object CertPinner {
    private val PINS = listOf(
        // zelect0r.github.io (GitHub Pages) — SPKI SHA-256
        "hh8w9scWTKIE1jzFVWrR8UR+k6mwnz51Mz0iTzttIOA=",
    )

    /** Returns true if the connection's server certificate matches a pinned key. */
    fun verify(conn: HttpURLConnection): Boolean {
        if (conn !is HttpsURLConnection) return false
        val certs = runCatching { conn.serverCertificates }.getOrNull() ?: return false
        if (certs.isEmpty()) return false
        val leaf = certs[0] as? X509Certificate ?: return false
        val spki = leaf.publicKey.encoded
        val digest = MessageDigest.getInstance("SHA-256").digest(spki)
        val pin = Base64.getEncoder().encodeToString(digest)
        return pin in PINS
    }
}
