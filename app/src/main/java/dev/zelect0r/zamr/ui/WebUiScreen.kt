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
import org.json.JSONObject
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import dev.zelect0r.zamr.BuildConfig
import dev.zelect0r.zamr.data.Insets
import dev.zelect0r.zamr.data.KsuBridge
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
    // Keep the palette served at /internal/colors.css in sync with the
    // app's active Compose theme.
    WebThemeCss.value = buildThemeCss(MaterialTheme.colorScheme)
    var loadError by remember { mutableStateOf<String?>(null) }
    // Transparent WebView background — mirroring KernelSU/APatch's
    // setBackgroundColor(0). Module WebUIs paint their own background
    // (e.g. --bg, --surface) and must not inherit a manager-picked color;
    // forcing white here made dark module pages look washed out.
    val surfaceColor = 0x00000000.toInt()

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
                        // Allow attaching Chrome DevTools for live diagnosis of
                        // module WebUIs in debug builds only.
                        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        @Suppress("DEPRECATION")
                        settings.allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        settings.allowUniversalAccessFromFileURLs = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.setGeolocationEnabled(false)
                        settings.setSaveFormData(false)
                        settings.setSafeBrowsingEnabled(true)
                        settings.mediaPlaybackRequiresUserGesture = true
                        settings.textZoom = (resources.configuration.fontScale * 100).toInt()
                        // Transparent background, exactly like APatch.
                        setBackgroundColor(0)
                        addJavascriptInterface(RootJsBridge(this), "__zamr")
                        addJavascriptInterface(
                            KsuBridge(
                                this,
                                moduleId,
                                File(context.cacheDir, "webui/$moduleId").absolutePath,
                            ),
                            "ksu",
                        )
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
                            val uri = dlUrl?.let(Uri::parse) ?: return@setDownloadListener
                            openExternal(context, uri)
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val uri = request?.url ?: return true
                                return when (uri.scheme?.lowercase()) {
                                    "https" -> {
                                        if (uri.host.equals(KsuWebUi.DOMAIN, ignoreCase = true)) {
                                            false
                                        } else {
                                            openExternal(context, uri)
                                            true
                                        }
                                    }
                                    "http" -> {
                                        openExternal(context, uri)
                                        true
                                    }
                                    // ksu://icon/... is loaded as a subresource.
                                    "ksu" -> uri.host.equals("icon", ignoreCase = true)
                                    else -> true
                                }
                            }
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
                                // KernelSU/APatch convention: module apps request their
                                // Material3 color tokens from
                                // https://mui.kernelsu.org/internal/colors.css. Serve
                                // them from our Compose theme so pages render in the
                                // app's palette instead of falling back to dark defaults.
                                if (reqUrl.host.equals(KsuWebUi.DOMAIN, ignoreCase = true) &&
                                    reqUrl.path == "/internal/colors.css"
                                ) {
                                    return WebResourceResponse(
                                        "text/css", "utf-8",
                                        ByteArrayInputStream(
                                            WebThemeCss.value.toByteArray(Charsets.UTF_8)
                                        )
                                    )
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
                                handler?.cancel()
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
                                // Theme colors are served exclusively at
                                // /internal/colors.css (like APatch's
                                // MonetColorsProvider) — no direct injection.
                                // Diagnostic (read-only): catch every uncaught
                                // JS error/promise rejection, and re-check the
                                // app container a few seconds after load to see
                                // whether mounting actually completes.
                                view?.evaluateJavascript(
                                    "(function(){var origErr=window.onerror;window.onerror=function(m,s,l,c){console.error('[ZAMR] onerror',m,s,l,c);if(origErr)return origErr.apply(this,arguments);return false;};window.addEventListener('unhandledrejection',function(e){console.error('[ZAMR] rejection',e&&e.reason&&(e.reason.stack||e.reason.message||String(e.reason)));});setTimeout(function(){try{var app=document.getElementById('app');var kid=app&&app.firstElementChild;var kcs=kid?getComputedStyle(kid):null;var kr=kid?kid.getBoundingClientRect():null;console.log('[ZAMR] late app kids='+(app?app.children.length:-1)+' len='+(app?app.innerHTML.length:-1)+' body='+document.body.innerHTML.length+' cls='+document.documentElement.className+' win='+window.innerWidth+'x'+window.innerHeight+' docH='+document.documentElement.scrollHeight+' appH='+(app?app.clientHeight:-1)+' appScroll='+(app?app.scrollHeight:-1)+' appPos='+(app?getComputedStyle(app).position:'-')+' appOvf='+(app?getComputedStyle(app).overflow:'-')+' kid='+(kid?(kid.tagName+'.'+(kid.className||'')+' d='+kcs.display+' o='+kcs.opacity+' v='+kcs.visibility+' p='+kcs.position+' h='+kid.clientHeight+' t='+(kr?JSON.stringify([kr.left,kr.top,kr.width,kr.height]):'-')):'none'));}catch(e){console.error('[ZAMR] late diag err '+e.message);}},6000);})()",
                                ) { }
                                // Layout fix (verified via CDP): the module app's own
                                // CSS wins over `#app { height: 100vh }` with
                                // `height: 100%` + `overflow: hidden`, collapsing
                                // every container to 0px and leaving only the
                                // fixed bottom navigation visible. This WebView
                                // does not resolve `vh` units on html/body, so
                                // we inject exact pixel heights (recomputed on
                                // resize) and let each tab's `.page-scroller`
                                // scroll internally — exactly how the page
                                // behaves under KernelSU/APatch.
                                view?.evaluateJavascript(
                                    "(function(){function fix(){try{var vh=window.innerHeight;var tb=document.querySelector('.top-bar');var tbH=tb?tb.getBoundingClientRect().height:0;var bodyH=Math.max(100,Math.round(vh-tbH));var scls=document.querySelectorAll('[class*=\"scroll-container\"]');for(var si=0;si<scls.length;si++){var se=scls[si];if(se.clientHeight===0&&se.scrollHeight>0){var lay=se.closest('.n-layout');if(lay){lay.style.height=vh+'px';lay.style.overflow='visible';lay.style.paddingTop='0px';}se.style.overflowY='auto';se.style.height=Math.max(100,Math.round(vh-se.getBoundingClientRect().top))+'px';}}var s=document.createElement('style');s.id='__zr_fix_vp';s.textContent='html, body, #app { height: '+vh+'px !important; }'+'.app-root, .app { height: '+vh+'px !important; }'+'.main-content { height: '+bodyH+'px !important; overflow: hidden !important; }'+'.swipe-track { height: '+bodyH+'px !important; }'+'.swipe-page { height: '+bodyH+'px !important; overflow: hidden !important; }'+'.page-scroller { height: '+bodyH+'px !important; overflow-y: auto !important; padding-bottom: 120px !important; }'+'.tab-panel, .tab-panel.active { height: '+vh+'px !important; top: 0 !important; }'+'.top-bar { height: auto !important; min-height: 0 !important; padding-top: 0 !important; }'+'.top-bar-content { height: auto !important; min-height: 0 !important; }';var olds=document.querySelectorAll('style[id^=\"__zr_fix\"]');for(var i=0;i<olds.length;i++)olds[i].remove();document.head.appendChild(s);}catch(e){console.error('[ZAMR] fix err '+e.message);}}fix();setTimeout(fix,800);setTimeout(fix,2000);setTimeout(fix,3000);setTimeout(fix,5000);window.addEventListener('load',fix);window.addEventListener('resize',fix);function vhFix(){try{var sels=[];var maxPx=Math.round(window.innerHeight*0.6);function walk(rules){for(var i=0;i<rules.length;i++){var r=rules[i];try{if(r.selectorText&&r.cssText){var m=r.cssText.match(/[\\d.]+vh/);if(m&&r.cssText.indexOf('max-height')>=0)sels.push(r.selectorText);}if(r.cssRules)walk(r.cssRules);}catch(e){}}}walk(document.styleSheets);if(sels.length){var olds=document.querySelectorAll('style[id^=\"__zr_vh\"]');for(var q=0;q<olds.length;q++)olds[q].remove();var st=document.createElement('style');st.id='__zr_vh_fix';st.textContent=sels.join(',')+'{max-height:'+maxPx+'px !important;}';document.head.appendChild(st);}console.log('[ZAMR] vh fixed '+sels.length);}catch(e){console.error('[ZAMR] vh err '+e.message);}}setTimeout(vhFix,4500);setTimeout(vhFix,9000);})()",
                                ) { }
                            }
                        }
                        // Load the module WebUI exactly like APatch does —
                        // without a query string. This is the same URL KernelSU
                        // and APatch use natively.
                        loadUrl(KsuWebUi.START_URL)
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

/** Opens an http(s) URL in the system browser; ignores other schemes. */
private fun openExternal(context: Context, uri: Uri) {
    if (uri.scheme?.lowercase() !in setOf("http", "https")) return
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open $uri", Toast.LENGTH_SHORT).show()
    }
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
