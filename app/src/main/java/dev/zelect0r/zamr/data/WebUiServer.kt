package dev.zelect0r.zamr.data

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.net.ServerSocket

/**
 * Bedient die WebUIs der installierten Module. Jedes Modul wird unter
 * `http://127.0.0.1:<port>/<modul-id>/...` ausgeliefert – der Pfad zeigt
 * auf das `webroot`-Verzeichnis des Moduls.
 */
class WebUiServer : NanoHTTPD("127.0.0.1", 0) {

    /** Modul-ID → webroot-Verzeichnis. */
    private val roots = HashMap<String, File>()

    val isRunning get() = wasStarted()

    fun register(moduleId: String, webroot: File) {
        roots[moduleId] = webroot
    }

    fun unregister(moduleId: String) {
        roots.remove(moduleId)
    }

    /** Startet auf einem freien Port, falls noch nicht gestartet. Liefert false bei Fehler. */
    fun ensureStarted(): Boolean {
        return try {
            if (!isRunning) start(SOCKET_READ_TIMEOUT, false)
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri.trimStart('/')
        val slash = uri.indexOf('/')
        if (slash <= 0) return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "not found")
        val moduleId = uri.substring(0, slash)
        val relPath = uri.substring(slash + 1).ifEmpty { "index.html" }
        val root = roots[moduleId] ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "module unknown")
        val file = resolveSafely(root, relPath) ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "file not found")
        val mime = mimeFor(file.name)
        return try {
            newChunkedResponse(Response.Status.OK, mime, file.inputStream().buffered())
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, e.message ?: "error")
        }
    }

    private fun resolveSafely(root: File, relPath: String): File? {
        val canonicalRoot = root.canonicalFile
        val candidate = File(canonicalRoot, relPath)
        if (!candidate.canonicalPath.startsWith(canonicalRoot.canonicalPath + File.separator)) return null
        return candidate.takeIf { it.isFile }
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html; charset=utf-8"
        "js" -> "application/javascript; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "ico" -> "image/x-icon"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "txt" -> "text/plain; charset=utf-8"
        "xml" -> "text/xml; charset=utf-8"
        "wasm" -> "application/wasm"
        else -> "application/octet-stream"
    }

    companion object {
        private const val SOCKET_READ_TIMEOUT = 5000

        /** Gibt einen freien TCP-Port zurück (Race-Condition tolerierbar). */
        fun findFreePort(): Int {
            ServerSocket(0).use { return it.localPort }
        }
    }
}
