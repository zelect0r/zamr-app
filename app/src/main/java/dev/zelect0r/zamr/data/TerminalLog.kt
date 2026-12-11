package dev.zelect0r.zamr.data

/**
 * Bounded terminal line buffer. Keeps only the most recent [maxLines] lines so
 * very long install logs cannot grow without limit in memory/state.
 */
object TerminalLog {

    const val DEFAULT_MAX_LINES = 2000

    fun append(lines: List<String>, line: String, maxLines: Int = DEFAULT_MAX_LINES): List<String> =
        (lines + line).takeLast(maxLines)
}
