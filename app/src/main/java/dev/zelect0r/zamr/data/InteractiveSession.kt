package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
                    session.process.inputStream.bufferedReader().forEachLine { line ->
                        onLine(line)
                    }
                    exit = session.process.exitValue()
                } catch (_: Exception) {
                    // process already gone or stream closed
                }
                exit
            }
    }
}
