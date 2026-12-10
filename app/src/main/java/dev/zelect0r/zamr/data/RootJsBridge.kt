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

        /** Long timeout for WebUI-rooted commands (KernelSU/APatch default). */
        private const val BRIDGE_TIMEOUT_SECONDS = 120L

        /** Matches plain global callback names (`window[name]` lookup). */
        private val CALLBACK_IDENTIFIER = Regex("^[A-Za-z_$][A-Za-z0-9_$]*$")
    }

    /** Synchronous execution: returns the command output, or null on failure. */
    @JavascriptInterface
    fun exec1(cmd: String): String? {
        if (cmd.isBlank()) return ""
        val res = runBlocking { Su.exec(cmd, timeoutSeconds = BRIDGE_TIMEOUT_SECONDS) }
        return when (res) {
            is OpResult.Success -> res.value
            is OpResult.Failure -> null
        }
    }

    /**
     * KernelSU-style call: `exec3(cmd, paramsJson, callbackName)`.
     * Runs the command on a background thread and reports the result via
     * `callback(code, stdout, stderr)` on the UI thread. The callback may be
     * a global function name (`window[cb]`) or the raw source of an anonymous
     * function (APatch allows passing function literals through the bridge);
     * see [invokeCallback].
     */
    @JavascriptInterface
    fun exec3(cmd: String, params: String, callback: String) {
        if (callback.isBlank()) return
        Log.i(TAG, "exec3 cmd='${cmd.take(100)}' cb=${callback.take(80)}")
        val prefix = buildEnvPrefix(params)
        val fullCmd = if (prefix.isEmpty()) cmd else prefix + cmd
        Thread {
            val r = runBlocking {
                Su.execSplit(fullCmd, timeoutSeconds = BRIDGE_TIMEOUT_SECONDS)
            }
            Log.i(TAG, "exec3 done code=${r.code} out='${r.stdout.take(120)}' err='${r.stderr.take(80)}'")
            invokeCallback(callback, r.code, r.stdout, r.stderr)
        }.start()
    }

    /**
     * Invokes an exec callback inside the page. Mirrors APatch's WebUI
     * bridge: stdout/stderr are embedded via `JSONObject.quote` and the whole
     * invocation is executed as a `javascript:` URL on the UI thread.
     *
     * - If [callback] is a plain identifier it is resolved as `window[cb]`
     *   (backward compatible with the previous global-name-only protocol).
     * - Otherwise the callback text is treated as inline JS (an anonymous
     *   function expression passed directly by the page) and invoked as
     *   `(cb)(code, stdout, stderr)`.
     */
    private fun invokeCallback(callback: String, code: Int, out: String, err: String) {
        val callee = if (CALLBACK_IDENTIFIER.matches(callback)) "window['$callback']" else "($callback)"
        val js = "javascript:(function(){try{$callee($code,${JSONObject.quote(out)},${JSONObject.quote(err)})}catch(e){console.error('[ZAMR] cb',e)}})()"
        webView.post { try { webView.loadUrl(js) } catch (_: Throwable) { } }
    }

    /**
     * Builds a shell prefix from KernelSU-style exec options
     * (`{env: {...}, cwd: "..."}`), exactly like APatch does:
     * `cd <cwd> 2>/dev/null; export K=V; …`. Returns "" if no options.
     */
    private fun buildEnvPrefix(params: String): String {
        if (params.isBlank()) return ""
        return try {
            val o = JSONObject(params)
            val sb = StringBuilder()
            o.optJSONObject("env")?.let { env ->
                val keys = env.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = env.optString(k)
                    sb.append("export ").append(k).append('=').append(quoteShell(v)).append("; ")
                }
            }
            o.optString("cwd").takeIf { it.isNotBlank() }?.let {
                sb.append("cd ").append(quoteShell(it)).append(" 2>/dev/null; ")
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun quoteShell(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    @JavascriptInterface
    fun toast(msg: String) {
        try {
            Toast.makeText(webView.context, msg, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.w(TAG, "toast failed: ${e.message}")
        }
    }
}
