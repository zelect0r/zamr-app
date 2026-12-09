package dev.zelect0r.zamr.data

import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * JavaScript bridge injected into the WebUI WebView.
 *
 * Exposes a synchronous [exec1] (used by e.g. rdes) and the KernelSU-style
 * asynchronous [exec3] API used by Integrity Box and similar WebUIs. The
 * methods intentionally use distinct names: Android's `addJavascriptInterface`
 * does not resolve overloaded `@JavascriptInterface` methods reliably. A JS
 * facade installed in the page (`window.ksu`, `window.kernelsu`, …) dispatches
 * to [exec1]/[exec3] based on the argument count.
 */
class RootJsBridge(private val webView: WebView) {

    companion object {
        private const val TAG = "ZAMR-WebUI"
    }

    /** Synchronous execution: returns the command output as a string. */
    @JavascriptInterface
    fun exec1(cmd: String): String {
        if (cmd.isBlank()) return ""
        val res = runBlocking { Su.exec(cmd, timeoutSeconds = 30) }
        return when (res) {
            is OpResult.Success -> res.value
            is OpResult.Failure -> res.output?.takeIf { it.isNotBlank() } ?: res.message
        }
    }

    /**
     * KernelSU-style call: `exec3(cmd, paramsJson, callbackName)`.
     * Runs the command on a background thread and reports the result via
     * `window[callbackName](code, stdout, stderr)` on the UI thread.
     */
    @JavascriptInterface
    fun exec3(cmd: String, params: String, callback: String) {
        if (callback.isBlank()) return
        Log.i(TAG, "exec3 cmd='${cmd.take(100)}' cb=$callback")
        Thread {
            val (code, out) = runBlocking {
                val res = Su.exec(cmd, timeoutSeconds = 30)
                when (res) {
                    is OpResult.Success -> 0 to res.value
                    is OpResult.Failure ->
                        1 to (res.output?.takeIf { it.isNotBlank() } ?: res.message)
                }
            }
            Log.i(TAG, "exec3 done code=$code out='${out.take(120)}'")
            val safeOut = JSONObject.quote(out)
            webView.post {
                webView.evaluateJavascript(
                    "try{window['$callback']($code, $safeOut, '')}catch(e){}",
                    null,
                )
            }
        }.start()
    }

    @JavascriptInterface
    fun toast(msg: String) {
        try {
            Toast.makeText(webView.context, msg, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.w(TAG, "toast failed: ${e.message}")
        }
    }
}
