package dev.zelect0r.zamr.ui

import android.annotation.SuppressLint
import android.net.http.SslError
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.zelect0r.zamr.data.RootJsBridge
import java.io.File

/**
 * Shim injected into WebUI HTML documents: maps the KernelSU-style
 * `exec(cmd, params, callback)` and the synchronous `exec(cmd)` calls onto
 * the Java bridge methods [RootJsBridge.exec3]/[RootJsBridge.exec1] based on
 * the argument count.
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
    console.info("[ZAMR] shim ready; __zamr=" + hasZamr + "; ksu.exec=" + (typeof window.ksu.exec));
  } catch (e) {
    console.warn("[ZAMR] shim error: " + e.message);
  }
})();
</script>
"""

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "WebViewClientOnReceivedHttpError")
@Composable
fun WebUiScreen(vm: MainViewModel, moduleId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val url = state.webUiUrl
    var loadError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("WebUI · $moduleId") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        if (url == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text("Loading WebUI …", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            return@Scaffold
        }
        Box(Modifier.fillMaxSize().padding(padding)) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mediaPlaybackRequiresUserGesture = false
                        addJavascriptInterface(RootJsBridge(this), "__zamr")
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                Log.w("ZAMR-WebUI", "console [${consoleMessage?.messageLevel()}] ${consoleMessage?.message()}")
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                Log.i("ZAMR-WebUI", "request ${request?.url}")
                                val req = request
                                if (req != null && req.isForMainFrame && req.url?.host == "127.0.0.1") {
                                    val path = req.url?.path ?: ""
                                    val m = Regex("^/([^/]+)(/.*)?$").matchEntire(path)
                                    if (m != null) {
                                        val id = m.groupValues[1]
                                        val rel = m.groupValues[2].ifBlank { "/index.html" }.trimStart('/')
                                        val f = File(ctx.cacheDir, "webui/$id/$rel")
                                        if (f.isFile && rel.endsWith(".html")) {
                                            val html = f.readText()
                                            val patched = if ("<head" in html) {
                                                html.replaceFirst("<head", "<head>\n$BRIDGE_SHIM")
                                            } else {
                                                BRIDGE_SHIM + "\n" + html
                                            }
                                            return WebResourceResponse("text/html", "UTF-8", patched.byteInputStream())
                                        }
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                // Ignore sub-resource errors (favicons, assets, …);
                                // only fail the whole screen for main-frame failures.
                                if (request?.isForMainFrame == true) {
                                    loadError = "Network error: ${error?.description ?: "unknown"}"
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?,
                            ) {
                                if (request?.isForMainFrame == true) {
                                    loadError = "HTTP error: ${errorResponse?.statusCode ?: "?"}"
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?,
                            ) {
                                loadError = "SSL error: ${error?.primaryError ?: "?"}"
                            }
                        }
                        loadUrl(url)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            loadError?.let { message ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
