package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Loads the zamr module index (`json/modules.json`) with an optional offline cache. */
object RepoApi {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    /**
     * Fetches the repo index. On success the raw JSON is written to [cacheFile]
     * (when given). If the network request fails, a previously cached index is
     * returned instead; its [OpResult.Success.output] equals [CACHE_MARKER] so
     * callers can tell cached data apart.
     */
    suspend fun fetchIndex(baseUrl: String, cacheFile: File? = null): OpResult<RepoIndex> =
        withContext(Dispatchers.IO) {
            val trimmed = baseUrl.trimEnd('/')
            val indexUrl = if (trimmed.endsWith("modules.json")) trimmed else "$trimmed/json/modules.json"
            val fetched = try {
                val conn = URL("$indexUrl?v=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.setRequestProperty("Cache-Control", "no-cache")
                conn.instanceFollowRedirects = true
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val index = json.decodeFromString<RepoIndex>(body)
                    if (cacheFile != null) {
                        runCatching {
                            cacheFile.parentFile?.mkdirs()
                            cacheFile.writeText(body)
                        }
                    }
                    OpResult.Success(index)
                } else {
                    OpResult.Failure("HTTP $code from $indexUrl")
                }
            } catch (e: Exception) {
                OpResult.Failure("Could not load index: ${e.message}")
            }

            if (fetched is OpResult.Success || cacheFile == null || !cacheFile.exists()) {
                return@withContext fetched
            }
            // Network failure: fall back to the last successful index.
            val cached = runCatching {
                json.decodeFromString<RepoIndex>(cacheFile.readText())
            }.getOrNull()
            if (cached != null) {
                OpResult.Success(cached, CACHE_MARKER)
            } else {
                fetched
            }
        }

    const val CACHE_MARKER = "cache"
}
