package dev.zelect0r.zamr.data

import android.util.Log
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File

/**
 * KernelSU / APatch style WebUI loading. Instead of serving module webroots
 * from a local HTTP server on 127.0.0.1, we expose them under a synthetic
 * HTTPS origin (mui.kernelsu.org) via [WebViewAssetLoader]. This gives pages a
 * proper secure same-origin context (fixes Vite preloads, CORS quirks and
 * CSS variable handling) and lets us synthesize `internal/insets.css`.
 */
object KsuWebUi {

    private const val TAG = "ZAMR-WebUI"

    const val DOMAIN = "mui.kernelsu.org"
    const val START_URL = "https://$DOMAIN/index.html"

    fun loaderFor(root: File): WebViewAssetLoader =
        WebViewAssetLoader.Builder()
            .setDomain(DOMAIN)
            .addPathHandler("/", Handler(root))
            .build()

    private class Handler(private val root: File) : WebViewAssetLoader.PathHandler {
        override fun handle(path: String): WebResourceResponse {
            var rel = path.trimStart('/').ifEmpty { "index.html" }

            // Pages built for the old route-prefixed HTTP server may request
            // absolute paths like /<moduleId>/style.css. Drop that leading
            // segment when it equals our root folder name.
            val dirName = root.name
            if (rel == dirName || rel.startsWith("$dirName/")) {
                rel = rel.removePrefix("$dirName/").ifEmpty { "index.html" }
                Log.i(TAG, "stripped module-prefixed path -> '$rel'")
            }

            if (rel == "internal/insets.css") {
                // Default window insets so pages using the variables render.
                val css = ":root{--window-inset-top:0px;--window-inset-bottom:0px}"
                return response(css.toByteArray(), "text/css; charset=utf-8")
            }

            val base = root.canonicalFile
            val candidate = File(base, rel).canonicalFile
            if (!candidate.path.startsWith(base.path + File.separator) || !candidate.isFile) {
                Log.w(TAG, "KsuWebUi 404: '$rel' under '${root.path}'")
                return response(
                    "not found".toByteArray(),
                    "text/plain; charset=utf-8",
                )
            }

            val bytes = candidate.readBytes()
            val mime = mimeFor(candidate.name)
            val out = if (mime.startsWith("text/html")) {
                val patched = patchHtml(bytes.toString(Charsets.UTF_8), predeclareCss(base))
                Log.i(TAG, "html ${bytes.size}B -> ${patched.size}B head=${String(patched, 0, minOf(220, patched.size))}")
                patched
            } else {
                bytes
            }
            Log.i(TAG, "serve '$rel' ${out.size}B ($mime)")
            return response(out, mime)
        }
    }

    private fun response(bytes: ByteArray, mime: String): WebResourceResponse {
        // Split MIME type and charset: WebResourceResponse expects the plain
        // MIME type (e.g. "text/html") and the encoding as separate arguments.
        val cleanMime = mime.substringBefore(';')
        val encoding = if (cleanMime.startsWith("text/") || cleanMime.contains("javascript")) "utf-8" else null
        return WebResourceResponse(cleanMime, encoding, ByteArrayInputStream(bytes))
    }

    private fun patchHtml(html: String, cssLinks: String): ByteArray {
        val patched = when {
            "[ZAMR] shim" in html -> html
            "<head" in html -> html.replaceFirst("<head", "<head>\n$BRIDGE_SHIM")
            else -> BRIDGE_SHIM + "\n" + html
        }
        val withCss = if (cssLinks.isNotEmpty()) {
            if ("<head" in patched) patched.replaceFirst("</head>", "$cssLinks\n</head>")
            else patched + "\n" + cssLinks
        } else {
            patched
        }
        val cleaned = CROSSORIGIN_TAG_REGEX.replace(withCss) { m -> m.groupValues[1] }
        return cleaned.toByteArray(Charsets.UTF_8)
    }

    private fun predeclareCss(base: File): String {
        val links = mutableListOf<String>()
        base.walkTopDown().filter { it.isFile && it.name.endsWith(".css") }.forEach { f ->
            val rel = f.relativeTo(base).path.replace('\\', '/')
            links += "<link rel=\"stylesheet\" href=\"/$rel\">"
        }
        if (links.isNotEmpty()) Log.i(TAG, "pre-declared ${links.size} css links")
        return links.joinToString("\n")
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html" -> "text/html; charset=utf-8"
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
}
