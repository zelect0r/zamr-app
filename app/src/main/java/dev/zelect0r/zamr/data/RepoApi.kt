package dev.zelect0r.zamr.data

import android.content.Context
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
     * Fetches the repo index. On success the raw JSON and its signature are
     * written to [cacheFile] (and `cacheFile.sig`) when given. The fetched
     * index must carry a valid signature over its exact bytes (see
     * [FeedVerifier]); otherwise the network result is rejected. If the
     * network request fails, a previously cached and verified index is
     * returned instead; its [OpResult.Success.output] equals [CACHE_MARKER]
     * so callers can tell cached data apart.
     */
    suspend fun fetchIndex(baseUrl: String, context: Context, cacheFile: File? = null): OpResult<RepoIndex> =
        withContext(Dispatchers.IO) {
            val trimmed = baseUrl.trimEnd('/')
            val indexUrl = if (trimmed.endsWith("modules.json")) trimmed else "$trimmed/json/modules.json"
            val sigUrl = if (trimmed.endsWith("modules.json")) {
                trimmed.removeSuffix("modules.json") + "modules.sig"
            } else {
                "$trimmed/json/modules.sig"
            }
            val fetched = try {
                val conn = URL("$indexUrl?v=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.setRequestProperty("Cache-Control", "no-cache")
                conn.instanceFollowRedirects = true
                val code = conn.responseCode
                if (code in 200..299) {
                    if (!CertPinner.verify(conn)) {
                        return@withContext OpResult.Failure("Feed certificate verification failed.")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val sig = try {
                        val s = URL("$sigUrl?v=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
                        s.connectTimeout = 15000
                        s.readTimeout = 15000
                        if (s.responseCode in 200..299) s.inputStream.bufferedReader().use { it.readText() } else null
                    } catch (_: Exception) {
                        null
                    }
                    if (sig == null || !FeedVerifier.isValid(context, body.toByteArray(Charsets.UTF_8), sig)) {
                        OpResult.Failure("Feed signature verification failed.")
                    } else {
                        val index = json.decodeFromString<RepoIndex>(body)
                        if (cacheFile != null) {
                            try {
                                cacheFile.parentFile?.mkdirs()
                                cacheFile.writeText(body)
                                File(cacheFile.path + ".sig").writeText(sig)
                            } catch (_: Throwable) {
                                // best effort cache write
                            }
                        }
                        OpResult.Success(index)
                    }
                } else {
                    OpResult.Failure("HTTP $code from $indexUrl")
                }
            } catch (e: Exception) {
                OpResult.Failure("Could not load index: ${e.message}")
            }

            if (fetched is OpResult.Success || cacheFile == null || !cacheFile.exists()) {
                return@withContext fetched
            }
            // Network failure: fall back to the last verified index.
            val cached = runCatching {
                val body = cacheFile.readText()
                val sigFile = File(cacheFile.path + ".sig")
                if (!sigFile.exists() || !FeedVerifier.isValid(context, body.toByteArray(Charsets.UTF_8), sigFile.readText())) {
                    return@runCatching null
                }
                json.decodeFromString<RepoIndex>(body)
            }.getOrNull()
            if (cached != null) {
                OpResult.Success(cached, CACHE_MARKER)
            } else {
                fetched
            }
        }

    const val CACHE_MARKER = "cache"
}
