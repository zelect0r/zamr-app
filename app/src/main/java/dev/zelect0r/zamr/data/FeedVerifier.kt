package dev.zelect0r.zamr.data

import android.content.Context
import dev.zelect0r.zamr.R
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Verifies the signed module index (`json/modules.sig`) against the embedded
 * feed public key. The feed is signed in the zamr repository by the update
 * workflow; only indexes that match this key are accepted by the app.
 */
object FeedVerifier {

    private const val PEM_HEADER = "-----BEGIN PUBLIC KEY-----"
    private const val PEM_FOOTER = "-----END PUBLIC KEY-----"

    @Volatile
    private var cachedKey: PublicKey? = null

    private fun publicKey(context: Context): PublicKey? {
        cachedKey?.let { return it }
        val pem = try {
            context.resources.openRawResource(R.raw.feed_public).bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            return null
        }
        val b64 = pem
            .replace(PEM_HEADER, "")
            .replace(PEM_FOOTER, "")
            .filterNot { it.isWhitespace() }
        return try {
            val keyBytes = Base64.getDecoder().decode(b64)
            KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes)).also { cachedKey = it }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Verifies a base64-encoded signature over [data] with the embedded feed
     * public key. Returns false on any parsing/verification failure.
     */
    fun isValid(context: Context, data: ByteArray, signatureB64: String): Boolean {
        val key = publicKey(context) ?: return false
        return try {
            val signature = Signature.getInstance("SHA256withRSA")
            signature.initVerify(key)
            signature.update(data)
            signature.verify(Base64.getDecoder().decode(signatureB64.trim()))
        } catch (_: Exception) {
            false
        }
    }
}
