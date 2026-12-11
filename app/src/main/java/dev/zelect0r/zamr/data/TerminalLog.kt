package dev.zelect0r.zamr.data

/**
 * Bounded terminal line buffer. Keeps only the most recent [maxLines] lines so
 * very long install logs cannot grow without limit in memory/state.
 */
object TerminalLog {

    const val DEFAULT_MAX_LINES = 2000

    /** Strips ANSI escape sequences and carriage returns from a terminal line. */
    fun sanitize(line: String): String =
        line.replace(ANSI_REGEX, "").replace("\r", "")

    fun append(lines: List<String>, line: String, maxLines: Int = DEFAULT_MAX_LINES): List<String> =
        (lines + sanitize(line)).takeLast(maxLines)

    private val ANSI_REGEX =
        Regex("\u001B\\[[0-9;?]*[a-zA-Z]|\u001B\\].*?\u0007|\u001B")
}
