package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/** Lädt den zamr-Modulindex (`json/modules.json`). */
object RepoApi {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    suspend fun fetchIndex(baseUrl: String): OpResult<RepoIndex> = withContext(Dispatchers.IO) {
        val trimmed = baseUrl.trimEnd('/')
        val indexUrl = if (trimmed.endsWith("modules.json")) trimmed else "$trimmed/json/modules.json"
        try {
            val conn = URL("$indexUrl?v=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.setRequestProperty("Cache-Control", "no-cache")
            conn.instanceFollowRedirects = true
            val code = conn.responseCode
            if (code in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val index = json.decodeFromString<RepoIndex>(body)
                OpResult.Success(index)
            } else {
                OpResult.Failure("HTTP $code von $indexUrl")
            }
        } catch (e: Exception) {
            OpResult.Failure("Index konnte nicht geladen werden: ${e.message}")
        }
    }
}
