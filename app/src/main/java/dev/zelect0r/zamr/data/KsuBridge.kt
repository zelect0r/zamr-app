package dev.zelect0r.zamr.data

import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * KernelSU / APatch compatible JavaScript bridge exposed as `window.ksu`.
 *
 * Mirrors the official WebViewInterface API used by the KernelSU Manager and
 * APatch:
 *  - synchronous [exec] for one-liner commands,
 *  - async [exec] variants that call back with `(code, stdout, stderr)`,
 *  - [spawn] for the event-emitter style interface,
 *  - [io]/[pm] for file and package queries.
 *
 * Registered natively via `addJavascriptInterface(KsuBridge(...), "ksu")` so
 * module WebUIs run exactly like on the reference managers.
 */
class KsuBridge(
    private val webView: WebView,
    private val moduleId: String? = null,
    private val moduleRoot: String? = null,
) {

    companion object {
        private const val TAG = "ZAMR-WebUI"
        private const val TIMEOUT = 120L
        private val CB_IDENTIFIER = Regex("^[A-Za-z_$][A-Za-z0-9_$]*$")
        private val ENV_KEY = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    }

    // ---- exec ------------------------------------------------------------

    /** Synchronous execution: returns the command output (never null, like APatch). */
    @JavascriptInterface
    fun exec(cmd: String): String {
        if (cmd.isBlank()) return ""
        return runBlocking { Su.exec(cmd, timeoutSeconds = TIMEOUT) }.let {
            when (it) {
                is OpResult.Success -> it.value
                is OpResult.Failure -> it.message
            }
        }
    }

    /** Async, no options: callback(code, stdout, stderr). */
    @JavascriptInterface
    fun exec(cmd: String, callbackFunc: String) {
        exec(cmd, "{}", callbackFunc)
    }

    /** Async with KernelSU options ({env, cwd}) and a callback. */
    @JavascriptInterface
    fun exec(cmd: String, options: String, callbackFunc: String) {
        if (callbackFunc.isBlank()) return
        val prefix = buildEnvPrefix(options)
        val fullCmd = if (prefix.isEmpty()) cmd else prefix + cmd
        Thread {
            val r = runBlocking { Su.execSplit(fullCmd, timeoutSeconds = TIMEOUT) }
            Log.i(TAG, "exec code=${r.code} out='${r.stdout.take(120)}' err='${r.stderr.take(80)}'")
            invokeCallback(callbackFunc, r.code, r.stdout, r.stderr)
        }.start()
    }

    // ---- spawn -----------------------------------------------------------

    /**
     * KernelSU-style spawn(command, argsJson, optionsJson, callbackFunc):
     * callbackFunc is an emitter object with stdout/stderr/exit events.
     */
    @JavascriptInterface
    fun spawn(command: String, args: String, options: String, callbackFunc: String) {
        val argStr = joinArgs(args)
        val prefix = buildEnvPrefix(options)
        val fullCmd = (if (prefix.isEmpty()) "" else prefix) + command +
            (if (argStr.isEmpty()) "" else " " + argStr)
        Thread {
            val r = runBlocking { Su.execSplit(fullCmd, timeoutSeconds = TIMEOUT) }
            val js = "javascript:(function(){try{" +
                "${callbackFunc}.stdout.emit('data', ${JSONObject.quote(r.stdout)});" +
                "${callbackFunc}.stderr.emit('data', ${JSONObject.quote(r.stderr)});" +
                "${callbackFunc}.emit('exit', ${r.code});" +
                "}catch(e){console.error('[ZAMR] spawn cb',e)}})()"
            webView.post { try { webView.loadUrl(js) } catch (_: Throwable) { } }
        }.start()
    }

    // ---- misc ------------------------------------------------------------

    @JavascriptInterface
    fun toast(msg: String) {
        try {
            android.widget.Toast.makeText(webView.context, msg, android.widget.Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.w(TAG, "toast failed: ${e.message}")
        }
    }

    @JavascriptInterface
    fun fullScreen(enable: Boolean) {
        Log.i(TAG, "fullScreen($enable) no-op")
    }

    /** APatch parity: KernelSU client libraries call enableInsets(). */
    @JavascriptInterface
    fun enableInsets(enable: Boolean = true) {
        Log.i(TAG, "enableInsets($enable) no-op")
    }

    @JavascriptInterface
    fun enableEdgeToEdge(enable: Boolean) {
        Log.i(TAG, "enableEdgeToEdge($enable) no-op")
    }

    @JavascriptInterface
    fun exit() {
        Log.i(TAG, "exit() no-op")
    }

    /** Returns {"moduleDir": ..., "id": ...} like KernelSU. */
    @JavascriptInterface
    fun moduleInfo(): String {
        val dir = when {
            moduleRoot != null -> moduleRoot
            moduleId != null -> "/data/adb/modules/$moduleId/webroot"
            else -> ""
        }
        return JSONObject()
            .put("moduleDir", dir)
            .put("id", moduleId ?: "")
            .toString()
    }

    // ---- io / pm --------------------------------------------------------

    @JavascriptInterface
    fun io(): KsuIo = KsuIo()

    @JavascriptInterface
    fun pm(): KsuPm = KsuPm()

    @JavascriptInterface
    fun listPackages(type: String): String = KsuPm().listPackages(type)

    @JavascriptInterface
    fun getPackagesInfo(json: String): String = KsuPm().getPackagesInfo(json)

    // ---- internals -------------------------------------------------------

    private fun invokeCallback(callback: String, code: Int, out: String, err: String) {
        val callee = if (CB_IDENTIFIER.matches(callback)) "window['$callback']" else "($callback)"
        val js = "javascript:(function(){try{$callee($code,${JSONObject.quote(out)},${JSONObject.quote(err)})}catch(e){console.error('[ZAMR] cb',e)}})()"
        webView.post { try { webView.loadUrl(js) } catch (_: Throwable) { } }
    }

    private fun buildEnvPrefix(params: String): String {
        if (params.isBlank()) return ""
        return try {
            val o = JSONObject(params)
            val sb = StringBuilder()
            o.optJSONObject("env")?.let { env ->
                val keys = env.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    // Env names become shell identifiers; reject anything that
                    // could inject commands (e.g. "x;rm -rf /").
                    if (!ENV_KEY.matches(k)) continue
                    sb.append("export ").append(k).append('=').append(quoteShell(env.optString(k))).append("; ")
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

    private fun joinArgs(args: String): String {
        if (args.isBlank()) return ""
        return try {
            val a = JSONArray(args)
            (0 until a.length()).joinToString(" ") { quoteShell(a.getString(it)) }
        } catch (_: Exception) {
            ""
        }
    }

    private fun quoteShell(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}

/** `ksu.io` factory — mirrors the KernelSU/APatch client library. */
class KsuIo {
    @JavascriptInterface
    fun version(): Int = 1

    @JavascriptInterface
    fun File(path: String): KsuFile = KsuFile(path)

    @JavascriptInterface
    fun FileInputStream(): KsuStream = KsuStream()

    @JavascriptInterface
    fun FileOutputStream(): KsuStream = KsuStream()

    @JavascriptInterface
    fun RandomAccessFile(): KsuStream = KsuStream()
}

/** Minimal stream stand-in; most module UIs never touch it. */
class KsuStream {
    @JavascriptInterface fun open(path: String, mode: String = "r"): Boolean = true
    @JavascriptInterface fun read(path: String = ""): Int = 0
    @JavascriptInterface fun available(path: String = ""): Int = 0
    @JavascriptInterface fun write(path: String = "", data: String = ""): Boolean = true
    @JavascriptInterface fun writeByte(path: String = "", data: Int = 0): Boolean = true
    @JavascriptInterface fun flush(): Boolean = true
    @JavascriptInterface fun close(): Boolean = true
    @JavascriptInterface fun seek(path: String = "", pos: Long = 0): Boolean = true
    @JavascriptInterface fun length(path: String = ""): Long = 0L
    @JavascriptInterface fun setLength(path: String = "", len: Long = 0): Boolean = true
}

/** Minimal `ksu.io.File` implementation backed by `su` shell calls. */
class KsuFile(private val path: String) {

    private fun out(cmd: String): String? = when (val r = runBlocking { Su.exec(cmd, timeoutSeconds = 60L) }) {
        is OpResult.Success -> r.value
        is OpResult.Failure -> null
    }

    private fun test(flag: String): Boolean =
        out("test $flag ${quote(path)} && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface fun exists(): Boolean = test("-e")
    @JavascriptInterface fun isFile(): Boolean = test("-f")
    @JavascriptInterface fun isDirectory(): Boolean = test("-d")
    @JavascriptInterface fun canRead(): Boolean = test("-r")
    @JavascriptInterface fun canWrite(): Boolean = test("-w")
    @JavascriptInterface fun canExecute(): Boolean = test("-x")

    @JavascriptInterface
    fun length(): Long = out("stat -c %s ${quote(path)} 2>/dev/null")?.trim()?.toLongOrNull() ?: 0L

    @JavascriptInterface
    fun lastModified(): Long = out("stat -c %Y ${quote(path)} 2>/dev/null")?.trim()?.toLongOrNull() ?: 0L

    @JavascriptInterface fun getName(): String = path.substringAfterLast('/', path)
    @JavascriptInterface fun getAbsolutePath(): String = path
    @JavascriptInterface fun getParent(): String? = path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }

    @JavascriptInterface
    fun list(): String =
        out("ls -A ${quote(path)} 2>/dev/null")?.lineSequence()?.filter { it.isNotBlank() }?.toList()
            ?.let { JSONArray(it).toString() } ?: "[]"

    @JavascriptInterface
    fun listFiles(): String {
        val names = run {
            val raw = out("ls -A ${quote(path)} 2>/dev/null") ?: return "[]"
            raw.lineSequence().filter { it.isNotBlank() }.toList()
        }
        val arr = JSONArray()
        for (n in names) arr.put(if (path.endsWith("/")) path + n else "$path/$n")
        return arr.toString()
    }

    @JavascriptInterface
    fun delete(): Boolean = out("rm -rf ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun deleteRecursive(): Boolean = out("rm -rf ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun createNewFile(): Boolean = out("touch ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun mkdir(): Boolean = out("mkdir -p ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun mkdirs(): Boolean = out("mkdir -p ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun renameTo(dest: String): Boolean =
        out("mv ${quote(path)} ${quote(dest)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun setLastModified(time: Long): Boolean =
        out("touch -m -d \"@$time\" ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface fun getCanonicalPath(): String = path
    @JavascriptInterface fun getPath(): String = path
    @JavascriptInterface fun toString2(): String = path
    @JavascriptInterface fun isHidden(): Boolean = getName().startsWith(".")
    @JavascriptInterface fun isBlock(): Boolean = test("-b")
    @JavascriptInterface fun isCharacter(): Boolean = test("-c")
    @JavascriptInterface fun isSymlink(): Boolean = test("-L")

    @JavascriptInterface
    fun createNewSymlink(target: String): Boolean =
        out("ln -s ${quote(target)} ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun createNewLink(target: String): Boolean =
        out("ln ${quote(target)} ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun clear(): Boolean = out("truncate -s 0 ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun setReadOnly(): Boolean = out("chmod a-w ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"

    @JavascriptInterface
    fun setReadable(readable: Boolean, ownerOnly: Boolean = true): Boolean {
        val mode = if (readable) "r" else "-r"
        val scope = if (ownerOnly) "u" else "ugo"
        return out("chmod $scope$mode ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"
    }

    @JavascriptInterface
    fun setWritable(writable: Boolean, ownerOnly: Boolean = true): Boolean {
        val mode = if (writable) "w" else "-w"
        val scope = if (ownerOnly) "u" else "ugo"
        return out("chmod $scope$mode ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"
    }

    @JavascriptInterface
    fun setExecutable(executable: Boolean, ownerOnly: Boolean = true): Boolean {
        val mode = if (executable) "x" else "-x"
        val scope = if (ownerOnly) "u" else "ugo"
        return out("chmod $scope$mode ${quote(path)} 2>/dev/null && echo 1 || echo 0")?.trim() == "1"
    }

    @JavascriptInterface
    fun getFreeSpace(): Long =
        out("df -k ${quote(path)} 2>/dev/null")?.lineSequence()?.lastOrNull()
            ?.split(Regex("\\s+"))?.getOrNull(3)?.toLongOrNull() ?: 0L

    @JavascriptInterface
    fun getTotalSpace(): Long =
        out("df -k ${quote(path)} 2>/dev/null")?.lineSequence()?.lastOrNull()
            ?.split(Regex("\\s+"))?.getOrNull(1)?.toLongOrNull() ?: 0L

    @JavascriptInterface
    fun getUsableSpace(): Long = getFreeSpace()

    @JavascriptInterface
    fun newInputStream(): KsuStream = KsuStream()

    @JavascriptInterface
    fun newOutputStream(append: Boolean = false): KsuStream = KsuStream()

    private fun quote(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}

/** Minimal `ksu.pm` implementation. */
class KsuPm {

    @JavascriptInterface
    fun version(): Int = 1

    @JavascriptInterface
    fun listPackages(type: String): String {
        val cmd = when (type) {
            "-3" -> "pm list packages -3"
            "-s" -> "pm list packages -s"
            else -> "pm list packages"
        }
        val res = runBlocking { Su.exec(cmd, timeoutSeconds = 60L) }
        val raw = when (res) {
            is OpResult.Success -> res.value
            is OpResult.Failure -> return "[]"
        }
        val names = raw.lineSequence().mapNotNull {
            Regex("^package:(.+)$").find(it)?.groupValues?.get(1)
        }.toList()
        return JSONArray(names).toString()
    }

    @JavascriptInterface
    fun getPackagesInfo(json: String): String = "[]"
}
