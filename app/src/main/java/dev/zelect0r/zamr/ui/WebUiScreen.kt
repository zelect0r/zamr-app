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
import android.webkit.WebSettings
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "WebViewClientOnReceivedHttpError")
@Composable
fun WebUiScreen(vm: MainViewModel, moduleId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val url = state.webUiUrl
    var loadError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {},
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
                        // Always fetch fresh from our local server: a stale cached
                        // page would lack the injected bridge shim.
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        addJavascriptInterface(RootJsBridge(this), "__zamr")
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                val msg = consoleMessage ?: return true
                                Log.w("ZAMR-WebUI", "console [${msg.messageLevel()}] ${msg.message()}")
                                // Surface JS errors directly on screen for easy diagnosis.
                                if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR &&
                                    msg.message()?.isNotBlank() == true
                                ) {
                                    loadError = "⚠ ${msg.message()}"
                                }
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                // Logging only – the bridge shim is injected server-side
                                // (WebUiServer), so it survives reloads and subframes.
                                Log.i("ZAMR-WebUI", "request ${request?.url}")
                                return null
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
