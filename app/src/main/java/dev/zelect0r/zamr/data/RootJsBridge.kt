package dev.zelect0r.zamr.data

import android.webkit.JavascriptInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Root command bridge exposed to module WebUIs via addJavascriptInterface.
 *
 * Some WebUIs (e.g. rdes) look for a global object with an `exec(cmd)`
 * function (window.magisk / window.ksu / window.apatch / ...) and call it to
 * execute root commands on the device. Plain stdout is returned so the UI can
 * render status/action results; on failure the error text is returned instead.
 */
class RootJsBridge {

    @JavascriptInterface
    fun exec(cmd: String): String {
        if (cmd.isBlank()) return ""
        return runBlocking {
            withContext(Dispatchers.IO) {
                when (val r = Su.exec(cmd, timeoutSeconds = 30)) {
                    is OpResult.Success -> r.value
                    is OpResult.Failure -> r.output?.takeIf { it.isNotBlank() } ?: r.message
                }
            }
        }
    }
}
