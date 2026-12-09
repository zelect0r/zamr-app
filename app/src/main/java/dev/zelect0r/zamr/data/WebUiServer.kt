package dev.zelect0r.zamr.data

import android.util.Log
import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.net.ServerSocket

/**
 * Serves the WebUIs of installed modules. Each module is exposed under
 * `http://127.0.0.1:<port>/<module-id>/...` – the path points to the
 * module's `webroot` directory.
 */
private const val TAG = "ZAMR-WebUI"

/**
 * Bootstrap that exposes the native root-exec bridge to any WebUI page:
 * defines `window.ksu` / `window.kernelsu` / `window.magisk` / `window.apatch`
 * as facades dispatching to `window.__zamr.exec1` (sync) or `exec3` (async,
 * KernelSU style) depending on the argument count.
 */
private const val BRIDGE_SHIM = """
<script>
(function () {
  try {
    var hasZamr = typeof window.__zamr === "object" && window.__zamr !== null;
    window.__zrExec = function () {
      var a = arguments;
      if (!hasZamr) return "";
      if (a.length >= 3) {
        return window.__zamr.exec3(String(a[0]), String(a[1]), String(a[2]));
      }
      return window.__zamr.exec1(String(a[0]));
    };
    var install = function (name) {
      var cur = window[name];
      if (!cur || typeof cur.exec !== "function") {
        window[name] = { exec: window.__zrExec };
      }
    };
    install("ksu"); install("kernelsu"); install("magisk"); install("apatch");
    var isIntegrity = false;
    try { isIntegrity = location.pathname.indexOf("/playintegrityfix/") === 0; } catch (e) {}
    if (isIntegrity) {
      try {
        var st = document.createElement("style");
        st.textContent = ".home-topbar,#iframe-back-btn,.iframe-back-btn{display:none !important}";
        (document.head || document.documentElement).appendChild(st);
        console.info("[ZAMR] hidden .home-topbar/#iframe-back-btn for playintegrityfix");
      } catch (e) {
        console.warn("[ZAMR] hide-topbar error: " + e.message);
      }
      var __zrHideTopFixed = function () {
        try {
          var els = document.querySelectorAll("body *");
          for (var i = 0; i < els.length; i++) {
            var el = els[i];
            var cs = getComputedStyle(el);
            if (cs.position === "fixed" && parseFloat(cs.height) <= 40 && parseFloat(cs.top) < 80) {
              var label = el.tagName.toLowerCase() + "." + String(el.className || "").replace(/\s+/g, ".");
              console.info("[ZAMR] topfixed <" + label + "> h=" + cs.height + " t=" + cs.top + " z=" + cs.zIndex);
              el.style.display = "none";
              el.setAttribute("data-zamr-hidden", "1");
              console.info("[ZAMR] hid fixed top element <" + label + ">");
            }
          }
        } catch (e2) {
          console.warn("[ZAMR] topfixed error: " + e2.message);
        }
      };
      try {
        setTimeout(__zrHideTopFixed, 1200);
        setTimeout(__zrHideTopFixed, 4000);
      } catch (e) {
        console.warn("[ZAMR] topfixed scan error: " + e.message);
      }
    }
    window.onerror = function (msg, src, line, col) {
      console.error("[ZAMR] onerror: " + msg + " @" + line + ":" + col + " (" + src + ")");
      return false;
    };
    window.addEventListener("unhandledrejection", function (e) {
      var r = e.reason;
      console.error("[ZAMR] unhandledrejection: " + ((r && r.message) ? r.message : String(r)));
    });
    window.__zrForceVisible = function () {
      try {
        var html = document.documentElement;
        if (!html) return;
        if (html.classList.contains("i18n-pending")) {
          html.classList.remove("i18n-pending");
          var savedLang = "?";
          try { savedLang = localStorage.getItem("ibLang"); } catch (ignored) {}
          console.info("[ZAMR] forced clear i18n-pending; ibLang=" + savedLang);
        }
        var app = document.querySelector(".app");
        if (app) {
          var vis = getComputedStyle(app).visibility;
          if (vis === "hidden") {
            app.style.visibility = "visible";
            console.info("[ZAMR] forced .app visible");
          }
          var ih = window.innerHeight || 0;
          if (isIntegrity && ih > 0) {
            app.style.setProperty("height", ih + "px", "important");
            app.style.setProperty("minHeight", ih + "px", "important");
            console.info("[ZAMR] forced .app height=" + ih + "px now=" + getComputedStyle(app).height);
          }
        }
        var intro = document.getElementById("intro-overlay");
        if (intro && !intro.classList.contains("hidden")) {
          intro.classList.add("hidden");
          console.info("[ZAMR] hid #intro-overlay");
        }
      } catch (err) {
        console.warn("[ZAMR] forceVisible error: " + err.message);
      }
    };
    function __zrArmForceVisible() {
      setTimeout(window.__zrForceVisible, 1200);
    }
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", __zrArmForceVisible);
    } else {
      __zrArmForceVisible();
    }
    function __zrReportLayout() {
      try {
        var d = document.documentElement;
        var b = document.body;
        var app = document.querySelector(".app");
        var hv = document.querySelector(".home-view") || document.querySelector(".home-view-status");
        var appStyle = app ? getComputedStyle(app) : null;
        console.log("[ZAMR] layout docH=" + (d ? d.scrollHeight : -1)
          + " bodyH=" + (b ? b.scrollHeight : -1)
          + " app=" + ((app && appStyle) ? (appStyle.height + "/" + appStyle.visibility + "/" + appStyle.display) : "none")
          + " homeView=" + (hv ? getComputedStyle(hv).height : "none")
          + " htmlClass=" + (d ? d.className : "?"));
      } catch (err) {
        console.warn("[ZAMR] layout error: " + err.message);
      }
    }
    setTimeout(__zrReportLayout, 2500);
    setTimeout(__zrReportLayout, 7000);
    console.info("[ZAMR] shim ready; __zamr=" + hasZamr + "; ksu.exec=" + (typeof window.ksu.exec));
  } catch (e) {
    console.warn("[ZAMR] shim error: " + e.message);
  }
})();
</script>
"""

class WebUiServer : NanoHTTPD("127.0.0.1", 0) {

    /** Module ID → webroot directory. */
    private val roots = HashMap<String, File>()

    val isRunning get() = wasStarted()

    fun register(moduleId: String, webroot: File) {
        roots[moduleId] = webroot
    }

    fun unregister(moduleId: String) {
        roots.remove(moduleId)
    }

    /** Starts on a free port if not already started. Returns false on error. */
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
        val root = roots[moduleId]
        if (root == null) {
            Log.w(TAG, "WebUI 404: unknown module '$uri' (registered keys: ${roots.keys})")
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "module unknown")
        }
        val file = resolveSafely(root, relPath)
        if (file == null) {
            Log.w(TAG, "WebUI 404: '$relPath' not found under '${root.path}' (uri=$uri)")
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "file not found")
        }
        val mime = mimeFor(file.name)
        return if (mime.startsWith("text/html")) {
            try {
                val html = file.readText()
                // Inject the bridge shim into every HTML page served, so even
                // reloads / frames get a working root exec facade.
                val patched = if ("[ZAMR] shim" in html) {
                    html
                } else if ("<head" in html) {
                    html.replaceFirst("<head", "<head>\n$BRIDGE_SHIM")
                } else {
                    BRIDGE_SHIM + "\n" + html
                }
                newFixedLengthResponse(Response.Status.OK, mime, patched)
            } catch (e: Exception) {
                newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, e.message ?: "error")
            }
        } else {
            try {
                newChunkedResponse(Response.Status.OK, mime, file.inputStream().buffered())
            } catch (e: Exception) {
                newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, e.message ?: "error")
            }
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

        /** Returns a free TCP port (race condition tolerable). */
        fun findFreePort(): Int {
            ServerSocket(0).use { return it.localPort }
        }
    }
}
