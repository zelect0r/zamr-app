package dev.zelect0r.zamr.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.WindowInsets
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebSettings
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.webkit.ServiceWorkerControllerCompat
import android.content.pm.PackageManager
import dev.zelect0r.zamr.data.Insets
import dev.zelect0r.zamr.data.KsuWebUi
import dev.zelect0r.zamr.data.RootJsBridge
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "WebViewClientOnReceivedHttpError")
@Composable
fun WebUiScreen(vm: MainViewModel, moduleId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val url = state.webUiUrl

    // Pending file chooser callback handed to us by
    // WebChromeClient.onShowFileChooser; resolved by the launcher below.
    var pendingFileCallback: ValueCallback<Array<Uri>>? = null

    // JS dialogs (alert/confirm/prompt) surfaced through Compose dialogs.
    var jsDialog by remember { mutableStateOf<JsDialog?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        val result = uris?.takeIf { it.isNotEmpty() }?.toTypedArray()
        pendingFileCallback?.onReceiveValue(result)
        pendingFileCallback = null
    }

    // Real system bar + cutout insets for the synthesized internal/insets.css.
    // Values are pixel counts and are used verbatim in CSS (no density
    // conversion needed).
    val rootInsets = (context as? Activity)?.window?.decorView?.rootWindowInsets
    val insetsTop: Int
    val insetsBottom: Int
    val insetsLeft: Int
    val insetsRight: Int
    if (Build.VERSION.SDK_INT >= 30 && rootInsets != null) {
        val inset = rootInsets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        insetsTop = inset.top
        insetsBottom = inset.bottom
        insetsLeft = inset.left
        insetsRight = inset.right
    } else {
        @Suppress("DEPRECATION")
        insetsTop = rootInsets?.systemWindowInsetTop ?: 0
        @Suppress("DEPRECATION")
        insetsBottom = rootInsets?.systemWindowInsetBottom ?: 0
        @Suppress("DEPRECATION")
        insetsLeft = rootInsets?.systemWindowInsetLeft ?: 0
        @Suppress("DEPRECATION")
        insetsRight = rootInsets?.systemWindowInsetRight ?: 0
    }
    val assetLoader = remember(moduleId) {
        KsuWebUi.loaderFor(
            File(context.cacheDir, "webui/$moduleId"),
            Insets(insetsTop, insetsBottom, insetsLeft, insetsRight),
        )
    }
    var loadError by remember { mutableStateOf<String?>(null) }
    // Live on-screen DOM diagnostics so the user can report what the page
    // actually computed (text amount, backgrounds, bridge availability).
    var diag by remember { mutableStateOf<String?>(null) }
    // Opaque WebView background from the user's selected theme surface so
    // late-painting pages never show the Compose chrome through (KernelSU/
    // MMRL WebUIs are edge-to-edge and paint their own background).
    val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()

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
                        // Also neutralize service-worker caching (e.g. Integrity
                        // Box registers a SW + Cache API that would otherwise
                        // serve stale, un-patched pages).
                        try {
                            ServiceWorkerControllerCompat.getInstance()
                                .serviceWorkerWebSettings.cacheMode = WebSettings.LOAD_NO_CACHE
                        } catch (_: Exception) {}
                        // Mirror KernelSU/APatch WebUI base settings. The
                        // viewport meta is always injected, so the explicit
                        // wide-viewport/overview flags are unnecessary and
                        // would only shrink+re-scale overflowing pages
                        // (e.g. Hybrid Mount's swipe carousel).
                        settings.useWideViewPort = false
                        settings.loadWithOverviewMode = false
                        // targetSdk>=33 makes setForceDark a no-op; keep it
                        // explicit for older WebViews and stay non-algorithmic.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            settings.forceDark = WebSettings.FORCE_DARK_OFF
                        }
                        settings.setAlgorithmicDarkeningAllowed(false)
                        // Keep the default text zoom.
                        settings.textZoom = 100
                        // Allow passive http subresources (images/fonts/media)
                        // inside the synthetic https origin; scripts/iframes/
                        // XHR stay blocked.
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        // Opaque background from the user's theme: no more
                        // dark-through flash for late-painting pages.
                        setBackgroundColor(surfaceColor)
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

                            override fun onJsAlert(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?,
                            ): Boolean {
                                if (result == null) return false
                                jsDialog = JsDialog.Alert(message.orEmpty(), result)
                                return true
                            }

                            override fun onJsConfirm(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?,
                            ): Boolean {
                                if (result == null) return false
                                jsDialog = JsDialog.Confirm(message.orEmpty(), result)
                                return true
                            }

                            override fun onJsPrompt(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                defaultValue: String?,
                                result: JsPromptResult?,
                            ): Boolean {
                                if (result == null) return false
                                jsDialog = JsDialog.Prompt(message.orEmpty(), defaultValue.orEmpty(), result)
                                return true
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: WebChromeClient.FileChooserParams?,
                            ): Boolean {
                                if (filePathCallback == null) return false
                                // Cancel any pending chooser from a previous request.
                                pendingFileCallback?.onReceiveValue(null)
                                pendingFileCallback = filePathCallback
                                val mime = fileChooserParams?.acceptTypes
                                    ?.firstOrNull { it.isNotBlank() } ?: "*/*"
                                try {
                                    fileChooserLauncher.launch(mime)
                                } catch (_: ActivityNotFoundException) {
                                    filePathCallback.onReceiveValue(null)
                                    pendingFileCallback = null
                                    return false
                                }
                                return true
                            }
                        }
                        // Mirror KernelSU/APatch: open download links in the
                        // system browser instead of trying to download in-app.
                        setDownloadListener { dlUrl, _, _, _, _ ->
                            val uri = dlUrl ?: return@setDownloadListener
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, "No app can open $uri", Toast.LENGTH_SHORT).show()
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                val reqUrl = request?.url ?: return null
                                // KernelSU convention: ksu://icon/<packageName>
                                // resolves to the app's icon as a PNG. Extract it
                                // via PackageManager, falling back to a 1×1
                                // placeholder on any failure.
                                if (reqUrl.scheme.equals("ksu", ignoreCase = true) &&
                                    reqUrl.host.equals("icon", ignoreCase = true)
                                ) {
                                    val pkg = reqUrl.path?.trimStart('/')
                                    if (!pkg.isNullOrEmpty()) {
                                        val png = appIconPng(context, pkg) ?: ONE_PX_PNG
                                        return WebResourceResponse("image/png", null, ByteArrayInputStream(png))
                                    }
                                }
                                // Serve all assets from the module webroot under the
                                // synthetic kernelSU origin (WebViewAssetLoader); the
                                // bridge shim is injected by the path handler.
                                Log.i("ZAMR-WebUI", "request ${request?.url}")
                                return assetLoader.shouldInterceptRequest(reqUrl)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                // Ignore sub-resource errors (favicons, assets, …);
                                // only fail the whole screen for main-frame failures.
                                if (request?.isForMainFrame == true) {
                                    Log.w("ZAMR-WebUI", "mainframe error: ${error?.description ?: "?"} code=${error?.errorCode ?: "?"}")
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

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                // Diagnostic: how did the document actually parse?
                                view?.evaluateJavascript(
                                    "(function(){var h=document.documentElement.outerHTML||'';var t=(document.body?document.body.innerText:'').replace(/\\s+/g,' ').slice(0,400);return JSON.stringify({scripts:document.scripts.length,shim:typeof window.__zrExec,head:h.slice(0,300),bodyLen:document.body?document.body.innerHTML.length:-1,innerText:t});})()",
                                ) { value ->
                                    Log.i("ZAMR-WebUI", "parsed $value")
                                }
                                // Diagnostic: subtree summary inside #app (is content
                                // mounted but invisible, or truly absent?).
                                view?.evaluateJavascript(
                                    "(function(){var app=document.getElementById('app');if(!app){console.log('[ZAMR] app-e: none');return;}var out=[];function walk(el,depth){if(depth>8)return;var st=getComputedStyle(el);out.push((new Array(depth+1).join('  '))+el.tagName.toLowerCase()+':'+el.children.length+' d='+st.display+' o='+st.opacity+' v='+st.visibility+' h='+el.clientHeight+'/'+el.scrollHeight+' bg='+st.backgroundColor);for(var i=0;i<Math.min(el.children.length,6);i++)walk(el.children[i],depth+1);}walk(app,0);console.log('[ZAMR] app-e '+out.join(' | '));})()",
                                ) { }
                                // Diagnostic: compact DOM facts surfacing on screen.
                                view?.evaluateJavascript(
                                    "(function(){var b=document.body;var h=document.documentElement;return JSON.stringify({t:b?b.innerText.length:-1,bg:b?getComputedStyle(b).backgroundColor:'-',hg:h?getComputedStyle(h).backgroundColor:'-',z:typeof window.__zamr,ke:typeof(window.ksu&&window.ksu.exec),ze:typeof window.__zrExec});})()",
                                ) { value ->
                                    val raw = value?.trim()
                                    val cleaned = if (!raw.isNullOrEmpty() && raw.startsWith("\"")) {
                                        raw.substring(1, raw.length - 1)
                                            .replace("\\\"", "\"")
                                            .replace("\\\\", "\\")
                                    } else {
                                        raw.orEmpty()
                                    }
                                    diag = cleaned
                                }
                            }
                        }
                        // Cache-busting token: bumping the app version changes
                        // this URL, forcing a network fetch through the patching
                        // asset loader even when a service worker cached the
                        // previous top-level document.
                        val versionCode = try {
                            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
                            @Suppress("DEPRECATION")
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode.toInt() else pi.versionCode
                        } catch (_: PackageManager.NameNotFoundException) {
                            1
                        }
                        loadUrl("${KsuWebUi.START_URL}?zr=$versionCode")
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            diag?.let { text ->
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clickable { diag = null }
                        .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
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

    // Respond to alert()/confirm()/prompt() from the page via Compose dialogs.
    jsDialog?.let { d ->
        when (d) {
            is JsDialog.Alert -> AlertDialog(
                onDismissRequest = { d.result.cancel(); jsDialog = null },
                title = { Text("Alert") },
                text = { Text(d.message) },
                confirmButton = {
                    TextButton(onClick = { d.result.confirm(); jsDialog = null }) { Text("OK") }
                },
            )

            is JsDialog.Confirm -> AlertDialog(
                onDismissRequest = { d.result.cancel(); jsDialog = null },
                title = { Text("Confirm") },
                text = { Text(d.message) },
                confirmButton = {
                    TextButton(onClick = { d.result.confirm(); jsDialog = null }) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = { d.result.cancel(); jsDialog = null }) { Text("Cancel") }
                },
            )

            is JsDialog.Prompt -> {
                var promptValue by remember(d) { mutableStateOf(d.defaultValue) }
                AlertDialog(
                    onDismissRequest = { d.result.cancel(); jsDialog = null },
                    title = { Text("Prompt") },
                    text = {
                        OutlinedTextField(
                            value = promptValue,
                            onValueChange = { promptValue = it },
                            singleLine = true,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { d.result.confirm(promptValue); jsDialog = null }) { Text("OK") }
                    },
                    dismissButton = {
                        TextButton(onClick = { d.result.cancel(); jsDialog = null }) { Text("Cancel") }
                    },
                )
            }
        }
    }
}

/** JS dialogs raised by the WebView (alert/confirm/prompt). */
private sealed class JsDialog {
    data class Alert(val message: String, val result: JsResult) : JsDialog()
    data class Confirm(val message: String, val result: JsResult) : JsDialog()
    data class Prompt(val message: String, val defaultValue: String, val result: JsPromptResult) : JsDialog()
}

/** 1×1 transparent PNG, placeholder for unresolved ksu://icon requests. */
private val ONE_PX_PNG: ByteArray by lazy {
    android.util.Base64.decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
        android.util.Base64.DEFAULT,
    )
}

/** Resolves an installed app's icon as a PNG byte array, or null. */
private fun appIconPng(context: Context, pkgName: String): ByteArray? = try {
    val drawable = context.packageManager.getApplicationIcon(pkgName)
    val bitmap = (drawable as? BitmapDrawable)?.bitmap ?: drawable.toBitmap()
    val bos = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, bos)
    bos.toByteArray()
} catch (e: Exception) {
    Log.w("ZAMR-WebUI", "appIconPng failed for $pkgName: ${e.message}")
    null
}
