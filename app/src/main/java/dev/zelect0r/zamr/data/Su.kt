package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Executes shell commands as root. */
object Su {

    /** Exit code plus the separated stdout/stderr of a root command. */
    data class CommandResult(
        val code: Int,
        val stdout: String,
        val stderr: String,
        val message: String? = null,
    )

    /** Runs `su -c command`. Returns an error operation on timeout. */
    suspend fun exec(command: String, timeoutSeconds: Long = 60): OpResult<String> {
        val r = execSplit(command, timeoutSeconds)
        return when {
            r.message != null -> OpResult.Failure(r.message, r.stdout)
            r.code == 0 -> OpResult.Success(r.stdout.trim())
            else -> OpResult.Failure("Exit-Code ${r.code}", (r.stdout + "\n" + r.stderr).trim())
        }
    }

    /**
     * Runs `su -c command` and returns the exit code together with the
     * untouched stdout/stderr buffers. The WebUI bridge uses this so the
     * stderr channel can be propagated to pages; [exec] stays as the
     * combined-result convenience wrapper.
     */
    suspend fun execSplit(command: String, timeoutSeconds: Long = 60): CommandResult =
        withContext(Dispatchers.IO) {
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
                    CommandResult(1, out.toString(), "", "Timeout nach ${timeoutSeconds}s")
                } else {
                    outThread.join()
                    errThread.join()
                    CommandResult(process.exitValue(), out.toString(), err.toString())
                }
            } catch (e: Exception) {
                CommandResult(1, "", "", "su not available: ${e.message}")
            }
        }

    /** Checks whether a root shell is available. */
    suspend fun isRootAvailable(): Boolean {
        val r = exec("id", timeoutSeconds = 10)
        return r is OpResult.Success && r.output?.contains("uid=0") == true
    }

    /**
     * Runs `su -c command` and forwards each output line to [onLine] as it
     * arrives (stdout + stderr merged). Used by the terminal view so actions
     * and installs can show live progress instead of a single buffered blob.
     */
    suspend fun execStreaming(
        command: String,
        timeoutSeconds: Long = 60,
        onLine: (String) -> Unit,
    ): CommandResult = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val out = StringBuilder()
            val readerThread = thread {
                process.inputStream.bufferedReader().forEachLine { line ->
                    synchronized(out) { out.appendLine(line) }
                    onLine(line)
                }
            }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                CommandResult(1, out.toString(), "", "Timeout nach ${timeoutSeconds}s")
            } else {
                readerThread.join()
                CommandResult(process.exitValue(), out.toString(), "")
            }
        } catch (e: Exception) {
            CommandResult(1, "", "", "su not available: ${e.message}")
        }
    }

    private fun thread(block: () -> Unit): Thread {
        val t = Thread(block)
        t.isDaemon = true
        t.start()
        return t
    }
}
