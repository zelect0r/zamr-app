package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/** Latest ZAMR app release published on GitHub. */
data class AppRelease(
    val tag: String,
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val htmlUrl: String,
    /** SHA-256 of the APK from the GitHub asset digest, if published. */
    val sha256: String? = null,
)

/**
 * Checks `releases/latest` of the zamr-app repository for a newer APK and
 * provides version comparison helpers for the in-app updater.
 */
object AppUpdateChecker {

    private const val API_URL = "https://api.github.com/repos/zelect0r/zamr-app/releases/latest"
    private const val RELEASES_PAGE = "https://github.com/zelect0r/zamr-app/releases"

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Serializable
    private data class ReleaseDto(
        val tag_name: String? = null,
        val name: String? = null,
        val body: String? = null,
        val html_url: String? = null,
        val assets: List<AssetDto> = emptyList(),
    )

    @Serializable
    private data class AssetDto(
        val name: String? = null,
        val browser_download_url: String? = null,
        val size: Long? = null,
        val digest: String? = null,
    )

    suspend fun fetchLatest(): OpResult<AppRelease> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(API_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "ZAMR-App")
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext OpResult.Failure("Update check failed (HTTP $code)")
            }
            if (!CertPinner.verify(conn)) {
                return@withContext OpResult.Failure("Certificate verification failed.")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val dto = json.decodeFromString<ReleaseDto>(body)
            val tag = dto.tag_name?.takeIf { it.isNotBlank() }
                ?: return@withContext OpResult.Failure("Release has no tag")
            val apk = dto.assets.firstOrNull {
                it.browser_download_url != null &&
                    it.name?.endsWith(".apk", ignoreCase = true) == true
            } ?: return@withContext OpResult.Failure("Release has no APK asset")
            OpResult.Success(
                AppRelease(
                    tag = tag,
                    version = normalizeVersion(tag),
                    notes = dto.body?.trim().orEmpty(),
                    apkUrl = apk.browser_download_url!!,
                    sizeBytes = apk.size ?: 0L,
                    htmlUrl = dto.html_url?.takeIf { it.isNotBlank() } ?: "$RELEASES_PAGE/tag/$tag",
                    sha256 = Hashes.parse(apk.digest),
                ),
            )
        } catch (e: Exception) {
            OpResult.Failure("Update check failed: ${e.message}")
        } finally {
            conn?.disconnect()
        }
    }

    /** `v1.2.3` -> `1.2.3`; pre-release/build suffixes are dropped. */
    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+').trim()

    /** True when [candidate] is a newer (dot-separated numeric) version than [current]. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = normalizeVersion(candidate).split('.').map { it.toIntOrNull() ?: 0 }
        val b = normalizeVersion(current).split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
