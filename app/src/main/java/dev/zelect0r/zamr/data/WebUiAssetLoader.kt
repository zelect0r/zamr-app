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

    // Extra JS appended to the externally-served bridge (__zamr_bridge.js).
    // Opens the md3 scroll trap used by Hybrid Mount-style pages: they set
    // html,body,#app { overflow:hidden } and .page { display:contents }, so
    // module content exists in the DOM but is never painted. Restoring a
    // normal document flow makes it visible again.
    private const val BRIDGE_JS_SUFFIX = """
(function () {
  try {
    function zrOpenScrollTrap() {
      try {
        var rootEl = document.documentElement;
        if (rootEl) {
          // Token injection removed on user request — WebUI renders dark again
        }
        if (!document.getElementById("app") && !document.querySelector(".page")) return;
        // Full scroll-trap fix: force the page out of the hidden overflow
        // layout (overflow:hidden + display:contents) so the mounted app
        // content becomes visible and scrollable. This is the exact fix
        // that made Hybrid Mount visible for the first time.
        var root = document.documentElement;
        if (root) {
          root.style.overflow = "visible";
          root.style.height = "auto";
          root.style.minHeight = "100%";
        }
        var b = document.body;
        if (b) {
          b.style.overflow = "visible";
          b.style.height = "auto";
          b.style.minHeight = "100%";
        }
        var app = document.getElementById("app");
        if (app) {
          app.style.overflow = "visible";
          app.style.height = "auto";
          app.style.minHeight = "100%";
        }
        var scrollers = document.querySelectorAll(".page-scroller");
        for (var i = 0; i < scrollers.length; i++) {
          scrollers[i].style.height = "auto";
          scrollers[i].style.overflow = "visible";
        }
        var pages = document.querySelectorAll(".page");
        for (var j = 0; j < pages.length; j++) {
          pages[j].style.display = "block";
        }
        var tracks = document.querySelectorAll(".swipe-track, .swipe-page");
        for (var k = 0; k < tracks.length; k++) {
          tracks[k].style.height = "auto";
          tracks[k].style.overflow = "visible";
        }
        // Compress the oversized header so content starts at the very top.
        // Inline styles win over the module CSS, so explicit padding:0
        // removes the large empty band above the title.
        var tb = document.querySelector(".top-bar");
        if (tb) {
          tb.style.height = "auto";
          tb.style.maxHeight = "none";
          tb.style.minHeight = "0";
          tb.style.overflow = "visible";
          tb.style.padding = "0";
        }
        var tbc = document.querySelector(".top-bar-content");
        if (tbc) {
          tbc.style.height = "auto";
          tbc.style.maxHeight = "none";
          tbc.style.minHeight = "0";
          tbc.style.padding = "0";
        }
        // Diagnostic: report the header's direct children (class, height,
        // padding) so any leftover empty space is pinpointed exactly.
        try {
          var tbk = [];
          var tbKids = document.querySelectorAll(".top-bar > *, .top-bar-content > *");
          for (var tki = 0; tki < tbKids.length && tki < 6; tki++) {
            var tke = tbKids[tki];
            var tkcs = window.getComputedStyle ? getComputedStyle(tke) : null;
            tbk.push((tke.className || tke.tagName) + ":h=" + tke.clientHeight +
              (tkcs ? ":p=" + tkcs.paddingTop.replace("px", "") : ""));
          }
          console.log("[ZAMR] tbKids " + tbk.join(" |"));
        } catch (e) { }
        var psc = document.querySelector(".page-scroller");
        if (psc) {
          psc.style.padding = "4px";
        }
        console.log("[ZAMR] md3-fix applied");
      } catch (e) {
        console.log("[ZAMR] md3-fix error: " + e.message);
      }
    }
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", zrOpenScrollTrap);
    } else {
      zrOpenScrollTrap();
    }
    setTimeout(zrOpenScrollTrap, 500);
    setTimeout(zrOpenScrollTrap, 1500);
    setTimeout(zrOpenScrollTrap, 3000);
    // Diagnostic: log loaded resources + app state 8s after load
    setTimeout(function () {
      try {
        var res = [];
        try {
          var pe = performance.getEntriesByType("resource");
          for (var ri = 0; ri < pe.length; ri++) {
            res.push(pe[ri].name.split("/").pop());
          }
        } catch (e) {
          res.push("perf-err");
        }
        var appEl = document.getElementById("app");
        console.log("[ZAMR] diag resources=" + res.join(",") +
          " appH=" + (appEl ? appEl.clientHeight : -1) +
          " innerLen=" + (appEl ? appEl.innerHTML.length : -1) +
          " ksu=" + (typeof window.ksu));
        // Geometry: offsetTop/height of the key containers — pinpoints
        // where the empty band above the content comes from.
        var geom = [];
        var sels = ["#app", ".main-content", ".page-scroller", ".page", ".dashboard-grid", ".hero-card"];
        for (var gi = 0; gi < sels.length; gi++) {
          var el = document.querySelector(sels[gi]);
          if (el) geom.push(sels[gi] + " top=" + el.offsetTop + " h=" + el.clientHeight);
        }
        console.log("[ZAMR] geom " + geom.join(" |") + " docTop=" + (document.documentElement.scrollTop || 0));
      } catch (e) {
        console.log("[ZAMR] diag error: " + e.message);
      }
    }, 8000);
    // Ensure the webview is scrolled to the very top: after mounting,
    // some modules start the view at an offset, leaving an empty band
    // above the content. Reset scroll a few times to be safe.
    setTimeout(function () {
      try {
        window.scrollTo(0, 0);
        if (document.documentElement) document.documentElement.scrollTop = 0;
        if (document.body) document.body.scrollTop = 0;
      } catch (e) { }
    }, 1000);
    setTimeout(function () {
      try {
        window.scrollTo(0, 0);
      } catch (e) { }
    }, 3000);
  } catch (e) {
    console.log("[ZAMR] md3-fix setup error: " + e.message);
  }
})();
"""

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
            // Strip any cache-busting query (?zr=<versionCode>) before
            // resolving the requested asset.
            var rel = path.substringBefore('?').trimStart('/').ifEmpty { "index.html" }

            // Pages built for the old route-prefixed HTTP server may request
            // absolute paths like /<moduleId>/style.css. Drop that leading
            // segment when it equals our root folder name.
            val dirName = root.name
            if (rel == dirName || rel.startsWith("$dirName/")) {
                rel = rel.removePrefix("$dirName/").ifEmpty { "index.html" }
                Log.i(TAG, "stripped module-prefixed path -> '$rel'")
            }

            // Serve the JavaScript bridge as a separate asset instead of
            // inlining it into every HTML page. Keeps module documents as
            // close to their original (APatch-style) form as possible.
            if (rel == "__zamr_bridge.js") {
                val bridgeJs = BRIDGE_SHIM
                    .substringAfter("<script>")
                    .substringBefore("</script>")
                val fixed = bridgeJs + "\n" + BRIDGE_JS_SUFFIX
                return response(
                    fixed.toByteArray(Charsets.UTF_8),
                    "application/javascript; charset=utf-8",
                )
            }

            if (rel == "internal/insets.css") {
                // Real system bar + cutout insets (like KernelSU/APatch), so
                // pages using these CSS variables lay out correctly. Pixels
                // are used directly: CSS lengths need no density conversion.
                val css = ":root{" +
                    "--window-inset-top:${insets.top}px;" +
                    "--window-inset-bottom:${insets.bottom}px;" +
                    "--window-inset-left:${insets.left}px;" +
                    "--window-inset-right:${insets.right}px;" +
                    "--safe-area-inset-top:${insets.top}px;" +
                    "--safe-area-inset-bottom:${insets.bottom}px;" +
                    "--safe-area-inset-left:${insets.left}px;" +
                    "--safe-area-inset-right:${insets.right}px;" +
                    "--f7-safe-area-top:${insets.top}px;" +
                    "--f7-safe-area-bottom:${insets.bottom}px;" +
                    "--f7-safe-area-left:${insets.left}px;" +
                    "--f7-safe-area-right:${insets.right}px;" +
                    "}"
                return response(css.toByteArray(), "text/css; charset=utf-8")
            }

            if (rel == "internal/colors.css") {
                // Default Material 3 tokens for pages that rely on them
                // (e.g. naive-ui). Without these, text can be painted in a
                // color that is invisible on the page background.
                // Full Material 3 token set, scheme-aware (KernelSU's
                // MonetColorsProvider behavior), plus common shortnames used by
                // KSU/Miuix templates (--background/--primary/--m-color-*) and
                // generic hand-rolled pages (--bg/--fg/--accent). No
                // !important: module styles win once they load.
                val css = ":root{" +
                    "--md-sys-color-background:#F2F5FC;" +
                    "--md-sys-color-on-background:#0B1020;" +
                    "--md-sys-color-surface:#FFFFFF;" +
                    "--md-sys-color-on-surface:#1A1A1A;" +
                    "--md-sys-color-surface-dim:#D8DEE8;" +
                    "--md-sys-color-surface-bright:#FFFFFF;" +
                    "--md-sys-color-surface-container-lowest:#FFFFFF;" +
                    "--md-sys-color-surface-container-low:#F0F3F8;" +
                    "--md-sys-color-surface-container:#EAEEF5;" +
                    "--md-sys-color-surface-container-high:#E4E9F1;" +
                    "--md-sys-color-surface-container-highest:#DEE4ED;" +
                    "--md-sys-color-surface-variant:#E3E9F4;" +
                    "--md-sys-color-on-surface-variant:#46536B;" +
                    "--md-sys-color-primary:#73A7FF;" +
                    "--md-sys-color-on-primary:#081225;" +
                    "--md-sys-color-primary-container:#D7E6FF;" +
                    "--md-sys-color-on-primary-container:#0A1B3A;" +
                    "--md-sys-color-secondary:#8CF0C5;" +
                    "--md-sys-color-on-secondary:#04241A;" +
                    "--md-sys-color-secondary-container:#C8F5DF;" +
                    "--md-sys-color-on-secondary-container:#04241A;" +
                    "--md-sys-color-tertiary:#7C8CE8;" +
                    "--md-sys-color-on-tertiary:#0B1020;" +
                    "--md-sys-color-tertiary-container:#D9DDF8;" +
                    "--md-sys-color-on-tertiary-container:#121A30;" +
                    "--md-sys-color-error:#B3261E;" +
                    "--md-sys-color-on-error:#FFFFFF;" +
                    "--md-sys-color-error-container:#F9DEDC;" +
                    "--md-sys-color-on-error-container:#410E0B;" +
                    "--md-sys-color-outline:#8A96AD;" +
                    "--md-sys-color-outline-variant:#C4CFE0;" +
                    "--md-sys-color-shadow:#000000;" +
                    "--md-sys-color-scrim:#000000;" +
                    "--md-sys-color-inverse-surface:#0B1020;" +
                    "--md-sys-color-inverse-on-surface:#EDF3FF;" +
                    "--md-sys-color-inverse-primary:#B9D0FF;" +
                    "--background:#F2F5FC;" +
                    "--onBackground:#0B1020;" +
                    "--surface:#FFFFFF;" +
                    "--onSurface:#1A1A1A;" +
                    "--surface-variant:#E3E9F4;" +
                    "--on-surface-variant:#46536B;" +
                    "--primary:#73A7FF;" +
                    "--onPrimary:#081225;" +
                    "--on-primary:#081225;" +
                    "--secondary:#2E7D5B;" +
                    "--onSecondary:#FFFFFF;" +
                    "--error:#B3261E;" +
                    "--onError:#FFFFFF;" +
                    "--outline:#8A96AD;" +
                    "--m-color-background:#F2F5FC;" +
                    "--m-color-on-background:#0B1020;" +
                    "--m-color-surface:#FFFFFF;" +
                    "--m-color-on-surface:#1A1A1A;" +
                    "--m-color-surface-container-high:#E4E9F1;" +
                    "--m-color-surface-container-highest:#DEE4ED;" +
                    "--m-color-primary:#73A7FF;" +
                    "--m-color-on-primary:#081225;" +
                    "--m-color-secondary:#2E7D5B;" +
                    "--m-color-on-secondary:#FFFFFF;" +
                    "--m-color-error:#B3261E;" +
                    "--m-color-on-error:#FFFFFF;" +
                    "--m-color-outline:#8A96AD;" +
                    "--bg:#F2F5FC;" +
                    "--fg:#0B1020;" +
                    "--text:#0B1020;" +
                    "--accent:#73A7FF;" +
                    "--primaryContainer:#D7E6FF;" +
                    "--onPrimaryContainer:#0A1B3A;" +
                    "--secondaryContainer:#C8F5DF;" +
                    "--onSecondaryContainer:#04241A;" +
                    "--tertiaryContainer:#D9DDF8;" +
                    "--onTertiaryContainer:#121A30;" +
                    "--errorContainer:#F9DEDC;" +
                    "--onErrorContainer:#410E0B;" +
                    "--outlineVariant:#C4CFE0;" +
                    "--surfaceVariant:#E3E9F4;" +
                    "--onSurfaceVariant:#46536B;" +
                    "--surfaceContainerLowest:#FFFFFF;" +
                    "--surfaceContainerLow:#F0F3F8;" +
                    "--surfaceContainer:#EAEEF5;" +
                    "--surfaceContainerHigh:#E4E9F1;" +
                    "--surfaceContainerHighest:#DEE4ED;" +
                    "--inverseSurface:#0B1020;" +
                    "--inverseOnSurface:#EDF3FF;" +
                    "--inversePrimary:#B9D0FF;" +
                    "--surface-2:#DEE4ED;" +
                    "--surface-3:#C4CFE0;" +
                    "--n-body-color:#F2F5FC;" +
                    "--n-color:#FFFFFF;" +
                    "--n-color-target:#FFFFFF;" +
                    "--n-card-color:#FFFFFF;" +
                    "--n-text-color:#0B1020;" +
                    "--n-icon-color:#46536B;" +
                    "--n-border-color:rgba(11,16,32,.12);" +
                    "--n-divider-color:rgba(11,16,32,.12);" +
                    "--n-hover-color:rgba(11,16,32,.06);" +
                    "--n-pressed-color:rgba(11,16,32,.1);" +
                    "--n-close-icon-color:#46536B;" +
                    "--n-action-color:#FFFFFF;" +
                    "}" +
                    "@media (prefers-color-scheme: dark) { :root{" +
                    "--md-sys-color-background:#171A28;" +
                    "--md-sys-color-on-background:#E6E9F2;" +
                    "--md-sys-color-surface:#1F2233;" +
                    "--md-sys-color-on-surface:#E6E6E6;" +
                    "--md-sys-color-surface-dim:#171A28;" +
                    "--md-sys-color-surface-bright:#34384F;" +
                    "--md-sys-color-surface-container-lowest:#12141F;" +
                    "--md-sys-color-surface-container-low:#1C1F2E;" +
                    "--md-sys-color-surface-container:#1F2233;" +
                    "--md-sys-color-surface-container-high:#2B2E42;" +
                    "--md-sys-color-surface-container-highest:#34384F;" +
                    "--md-sys-color-surface-variant:#2B2E42;" +
                    "--md-sys-color-on-surface-variant:#AAB7D0;" +
                    "--md-sys-color-primary:#73A7FF;" +
                    "--md-sys-color-on-primary:#081225;" +
                    "--md-sys-color-primary-container:#2B3A5A;" +
                    "--md-sys-color-on-primary-container:#B9D0FF;" +
                    "--md-sys-color-secondary:#8CF0C5;" +
                    "--md-sys-color-on-secondary:#04241A;" +
                    "--md-sys-color-secondary-container:#1E3F33;" +
                    "--md-sys-color-on-secondary-container:#B9E8D2;" +
                    "--md-sys-color-tertiary:#7C8CE8;" +
                    "--md-sys-color-on-tertiary:#0B1020;" +
                    "--md-sys-color-tertiary-container:#34384F;" +
                    "--md-sys-color-on-tertiary-container:#C8D0F8;" +
                    "--md-sys-color-error:#FF7180;" +
                    "--md-sys-color-on-error:#2F0B0B;" +
                    "--md-sys-color-error-container:#4A2025;" +
                    "--md-sys-color-on-error-container:#FFD9DF;" +
                    "--md-sys-color-outline:#8A96AD;" +
                    "--md-sys-color-outline-variant:#46536B;" +
                    "--md-sys-color-shadow:#000000;" +
                    "--md-sys-color-scrim:#000000;" +
                    "--md-sys-color-inverse-surface:#E6E9F2;" +
                    "--md-sys-color-inverse-on-surface:#171A28;" +
                    "--md-sys-color-inverse-primary:#0B1020;" +
                    "--background:#171A28;" +
                    "--onBackground:#E6E9F2;" +
                    "--surface:#1F2233;" +
                    "--onSurface:#E6E6E6;" +
                    "--surface-variant:#2B2E42;" +
                    "--on-surface-variant:#AAB7D0;" +
                    "--primary:#73A7FF;" +
                    "--onPrimary:#081225;" +
                    "--on-primary:#081225;" +
                    "--secondary:#8CF0C5;" +
                    "--onSecondary:#04241A;" +
                    "--error:#FF7180;" +
                    "--onError:#2F0B0B;" +
                    "--outline:#8A96AD;" +
                    "--m-color-background:#171A28;" +
                    "--m-color-on-background:#E6E9F2;" +
                    "--m-color-surface:#1F2233;" +
                    "--m-color-on-surface:#E6E6E6;" +
                    "--m-color-surface-container-high:#2B2E42;" +
                    "--m-color-surface-container-highest:#34384F;" +
                    "--m-color-primary:#73A7FF;" +
                    "--m-color-on-primary:#081225;" +
                    "--m-color-secondary:#8CF0C5;" +
                    "--m-color-on-secondary:#04241A;" +
                    "--m-color-error:#FF7180;" +
                    "--m-color-on-error:#2F0B0B;" +
                    "--m-color-outline:#8A96AD;" +
                    "--bg:#1F2233;" +
                    "--fg:#E6E6E6;" +
                    "--text:#E6E6E6;" +
                    "--accent:#73A7FF;" +
                    "--primaryContainer:#2B3A5A;" +
                    "--onPrimaryContainer:#B9D0FF;" +
                    "--secondaryContainer:#1E3F33;" +
                    "--onSecondaryContainer:#B9E8D2;" +
                    "--tertiaryContainer:#34384F;" +
                    "--onTertiaryContainer:#C8D0F8;" +
                    "--errorContainer:#4A2025;" +
                    "--onErrorContainer:#FFD9DF;" +
                    "--outlineVariant:#46536B;" +
                    "--surfaceVariant:#2B2E42;" +
                    "--onSurfaceVariant:#AAB7D0;" +
                    "--surfaceContainerLowest:#12141F;" +
                    "--surfaceContainerLow:#1C1F2E;" +
                    "--surfaceContainer:#1F2233;" +
                    "--surfaceContainerHigh:#2B2E42;" +
                    "--surfaceContainerHighest:#34384F;" +
                    "--inverseSurface:#E6E9F2;" +
                    "--inverseOnSurface:#171A28;" +
                    "--inversePrimary:#0B1020;" +
                    "--surface-2:#2B2E42;" +
                    "--surface-3:#34384F;" +
                    "--n-body-color:#171A28;" +
                    "--n-color:#1F2233;" +
                    "--n-color-target:#1F2233;" +
                    "--n-card-color:#232637;" +
                    "--n-text-color:#E6E6E6;" +
                    "--n-icon-color:#E6E6E6;" +
                    "--n-border-color:rgba(255,255,255,.12);" +
                    "--n-divider-color:rgba(255,255,255,.12);" +
                    "--n-hover-color:rgba(255,255,255,.08);" +
                    "--n-pressed-color:rgba(255,255,255,.12);" +
                    "--n-close-icon-color:#E6E6E6;" +
                    "--n-action-color:#1F2233;" +
                    "} }"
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
            // Serve every file verbatim, exactly like APatch/KernelSU's
            // SuFilePathHandler. No HTML patching: the page uses the native
            // KsuBridge (window.ksu) and our internal/colors.css intercept.
            Log.i(TAG, "serve '$rel' ${bytes.size}B ($mime)")
            return response(bytes, mime)
        }
    }

    private fun response(bytes: ByteArray, mime: String): WebResourceResponse {
        // Split MIME type and charset: WebResourceResponse expects the plain
        // MIME type (e.g. "text/html") and the encoding as separate arguments.
        val cleanMime = mime.substringBefore(';')
        val encoding = if (cleanMime.startsWith("text/") || cleanMime.contains("javascript")) "utf-8" else null
        // Serve without any custom headers — exactly like APatch's
        // SuFilePathHandler (which returns WebResourceResponse(mime, encoding,
        // stream) with no responseHeaders at all).
        return WebResourceResponse(cleanMime, encoding, ByteArrayInputStream(bytes))
    }

    private fun patchHtml(html: String, cssLinks: String = ""): ByteArray {
        // KernelSU/APatch-style emulation: serve the module page verbatim,
        // injecting only the bridge script tag, (if the page does not
        // declare one) a viewport meta, plus pre-declared stylesheet links.
        // The pre-declaration is required by Vite-built module apps: without
        // it their init() never resolves and the app chunk is never
        // requested (verified via A/B tests). No color-scheme meta, no
        // crossorigin strip: modules render their own design like in
        // APatch/KernelSU's SuFilePathHandler.
        val bridgeTag = "<script src=\"/__zamr_bridge.js\"></script>"
        var patched = when {
            "<head" in html -> html.replaceFirst("<head", "<head>\n$bridgeTag")
            else -> bridgeTag + "\n" + html
        }
        val viewportRegex = Regex("""<meta\s+name\s*=\s*["']?viewport["']?""", RegexOption.IGNORE_CASE)
        if (!viewportRegex.containsMatchIn(patched)) {
            val vp = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, viewport-fit=cover\">"
            patched = if ("</head>" in patched) {
                patched.replaceFirst("</head>", "$vp\n</head>")
            } else {
                vp + "\n" + patched
            }
        }
        if (cssLinks.isNotEmpty()) {
            patched = if ("</head>" in patched) {
                patched.replaceFirst("</head>", "$cssLinks\n</head>")
            } else {
                patched + "\n" + cssLinks
            }
        }
        return patched.toByteArray(Charsets.UTF_8)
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
