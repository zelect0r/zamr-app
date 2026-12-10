package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * An interactive root shell session with an open stdin, so modules that prompt for
 * input during installation can be answered from the terminal screen.
 */
class InteractiveSession private constructor(
    private val process: Process,
) {
    val isAlive: Boolean get() = process.isAlive

    /** Sends one line to the process stdin. */
    fun write(line: String) {
        if (!process.isAlive) return
        try {
            process.outputStream.write((line + "\n").toByteArray())
            process.outputStream.flush()
        } catch (_: Exception) {
            // stdin closed (e.g. process already exiting)
        }
    }

    companion object {
        /** Starts a new root shell running `command`; returns null if launching failed. */
        suspend fun launch(command: String): InteractiveSession? = withContext(Dispatchers.IO) {
            try {
                val pb = ProcessBuilder("su", "-c", command)
                pb.redirectErrorStream(true)
                InteractiveSession(pb.start())
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Streams output lines until the process exits, then returns its exit code.
         * Runs on IO; calls [onLine] for each output line (may come from any thread).
         */
        suspend fun streamLines(session: InteractiveSession, onLine: (String) -> Unit): Int =
            withContext(Dispatchers.IO) {
                var exit = -1
                try {
                    val process = session.process
                    val reader = process.inputStream.bufferedReader()
                    val readerThread = Thread {
                        try {
                            reader.forEachLine { line -> onLine(line) }
                        } catch (_: Exception) {
                            // stream closed or process killed
                        }
                    }.apply { isDaemon = true; start() }
                    // Wait for the process itself, not just EOF on the output pipe:
                    // reading to EOF can finish a moment before the process exits,
                    // and exitValue() would then throw and report a phantom failure.
                    if (process.waitFor(60, TimeUnit.SECONDS)) {
                        readerThread.join()
                        exit = process.exitValue()
                    } else {
                        process.destroyForcibly()
                    }
                } catch (_: Exception) {
                    // process already gone or stream closed
                }
                exit
            }
    }
}
