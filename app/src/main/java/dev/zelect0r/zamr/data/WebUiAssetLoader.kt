package dev.zelect0r.zamr.data

import android.util.Log
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Window insets (system bars + display cutout) in pixels, used to synthesize
 * the `internal/insets.css` CSS variables for WebUI pages. Values are
 * intentionally kept in raw pixels: the CSS variables are used verbatim as
 * pixel lengths, so no density conversion is needed.
 */
data class Insets(
    val top: Int = 0,
    val bottom: Int = 0,
    val left: Int = 0,
    val right: Int = 0,
)

/**
 * KernelSU / APatch style WebUI loading. Instead of serving module webroots
 * from a local HTTP server on 127.0.0.1, we expose them under a synthetic
 * HTTPS origin (mui.kernelsu.org) via [WebViewAssetLoader]. This gives pages a
 * proper secure same-origin context (fixes Vite preloads, CORS quirks and
 * CSS variable handling) and lets us synthesize `internal/insets.css` and
 * `internal/colors.css`.
 */
object KsuWebUi {

    private const val TAG = "ZAMR-WebUI"

    const val DOMAIN = "mui.kernelsu.org"
    const val START_URL = "https://$DOMAIN/index.html"

    fun loaderFor(root: File, insets: Insets = Insets()): WebViewAssetLoader =
        WebViewAssetLoader.Builder()
            .setDomain(DOMAIN)
            .addPathHandler("/", Handler(root, insets))
            .build()

    private class Handler(
        private val root: File,
        private val insets: Insets,
    ) : WebViewAssetLoader.PathHandler {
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
                // Real system bar + cutout insets (like KernelSU/APatch), so
                // pages using these CSS variables lay out correctly. Pixels
                // are used directly: CSS lengths need no density conversion.
                val css = ":root{--window-inset-top:${insets.top}px;--window-inset-bottom:${insets.bottom}px;--window-inset-left:${insets.left}px;--window-inset-right:${insets.right}px}"
                return response(css.toByteArray(), "text/css; charset=utf-8")
            }

            if (rel == "internal/colors.css") {
                // Default Material 3 tokens for pages that rely on them
                // (e.g. naive-ui). Without these, text can be painted in a
                // color that is invisible on the page background.
                val css = ":root{" +
                    "--md-sys-color-background:#F2F5FC;" +
                    "--md-sys-color-on-background:#0B1020;" +
                    "--md-sys-color-surface:#FFFFFF;" +
                    "--md-sys-color-on-surface:#1A1A1A;" +
                    "--md-sys-color-surface-variant:#E3E9F4;" +
                    "--md-sys-color-on-surface-variant:#46536B;" +
                    "--md-sys-color-primary:#73A7FF;" +
                    "--md-sys-color-on-primary:#081225;" +
                    "--md-sys-color-primary-container:#D7E6FF;" +
                    "--md-sys-color-on-primary-container:#0A1B3A;" +
                    "--md-sys-color-secondary:#8CF0C5;" +
                    "--md-sys-color-on-secondary:#04241A;" +
                    "--md-sys-color-error:#B3261E;" +
                    "--md-sys-color-on-error:#FFFFFF;" +
                    "--md-sys-color-outline:#8A96AD;" +
                    "--md-sys-color-outline-variant:#C4CFE0;" +
                    "}"
                return response(css.toByteArray(), "text/css; charset=utf-8")
            }

            val base = root.canonicalFile
            val candidate = File(base, rel).canonicalFile
            if (!candidate.path.startsWith(base.path + File.separator) || !candidate.isFile) {
                Log.w(TAG, "KsuWebUi 404: '$rel' under '${root.path}'")
                // Real HTTP 404 with no body (null MIME/encoding/stream), like
                // KernelSU/APatch's SuFilePathHandler does.
                return WebResourceResponse(null, null, null)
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
