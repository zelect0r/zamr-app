package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Führt Shell-Kommandos als root aus. */
object Su {

    /** Führt `su -c command` aus. Liefert bei Timeout eine Fehler-Operation. */
    suspend fun exec(command: String, timeoutSeconds: Long = 60): OpResult<String> = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(false)
                .start()
            val out = StringBuilder()
            val err = StringBuilder()
            val outThread = thread { process.inputStream.bufferedReader().forEachLine { out.appendLine(it) } }
            val errThread = thread { process.errorStream.bufferedReader().forEachLine { err.appendLine(it) } }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                OpResult.Failure("Timeout nach ${timeoutSeconds}s", out.toString())
            } else {
                outThread.join()
                errThread.join()
                val exit = process.exitValue()
                if (exit == 0) OpResult.Success(out.toString().trim())
                else OpResult.Failure("Exit-Code $exit", (out.toString() + "\n" + err.toString()).trim())
            }
        } catch (e: Exception) {
            OpResult.Failure("su nicht verfügbar: ${e.message}")
        }
    }

    /** Prüft, ob root-Shell verfügbar ist. */
    suspend fun isRootAvailable(): Boolean {
        val r = exec("id", timeoutSeconds = 10)
        return r is OpResult.Success && r.output?.contains("uid=0") == true
    }

    private fun thread(block: () -> Unit): Thread {
        val t = Thread(block)
        t.isDaemon = true
        t.start()
        return t
    }
}
