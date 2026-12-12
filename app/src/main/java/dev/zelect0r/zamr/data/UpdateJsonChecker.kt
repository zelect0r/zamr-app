package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * Detected update for an installed module whose release feed comes from the
 * module itself (Magisk/KernelSU `updateJson` standard), not from the zamr repo.
 */
data class ExternalUpdate(
    val moduleId: String,
    val version: String,
    val versionCode: Int,
    val zipUrl: String,
    val changelog: String? = null,
)

/**
 * Checks third-party (feed-foreign) modules against their self-declared
 * `updateJson` feed. These sources are NOT covered by the signed zamr index,
 * so callers gate this feature behind an explicit user opt-in.
 */
object UpdateJsonChecker {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    /**
     * Parses the standard Magisk module update JSON:
     * `{"version": "v1.2", "versionCode": 12, "zipUrl": "...", "changelog": "..."}`
     * Returns null when the payload is invalid or has no downloadable ZIP.
     */
    fun parse(raw: String): UpdateJson? {
        val parsed = runCatching { json.decodeFromString<UpdateJson>(raw) }.getOrNull() ?: return null
        val zipUrl = parsed.zipUrl?.trim().orEmpty()
        if (zipUrl.isEmpty()) return null
        return parsed.copy(zipUrl = zipUrl, versionCode = parsed.versionCode ?: 0)
    }

    /**
     * Fetches the `updateJson` feed of every installed module that declares one.
     * Modules whose feed is missing, unreachable or invalid are skipped silently.
     */
    suspend fun check(installed: List<InstalledModule>): Map<String, ExternalUpdate> =
        withContext(Dispatchers.IO) {
            installed.mapNotNull { m ->
                val feed = m.updateJson.trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val feedData = try {
                    val conn = URL(feed).openConnection() as HttpURLConnection
                    conn.connectTimeout = 15000
                    conn.readTimeout = 15000
                    if (conn.responseCode !in 200..299) return@mapNotNull null
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    parse(body)
                } catch (_: Exception) {
                    null
                } ?: return@mapNotNull null
                ExternalUpdate(
                    moduleId = m.id,
                    version = feedData.version.orEmpty(),
                    versionCode = feedData.versionCode ?: 0,
                    zipUrl = feedData.zipUrl!!,
                    changelog = feedData.changelog,
                )
            }.associateBy { it.moduleId }
        }

    /** True when [installed] is older than the externally reported latest version. */
    fun isOutdated(installed: InstalledModule, external: ExternalUpdate): Boolean {
        if (installed.versionCode > 0 && external.versionCode > 0) {
            return installed.versionCode < external.versionCode
        }
        val installedVersion = installed.version.trim()
        val latestVersion = external.version.trim()
        if (installedVersion.isEmpty() || latestVersion.isEmpty()) return false
        return ModuleCompatibility.compareVersions(installedVersion, latestVersion) < 0
    }
}
