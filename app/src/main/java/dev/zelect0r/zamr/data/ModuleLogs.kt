package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A single log file found on the device (root manager or module logs). */
data class LogSource(val name: String, val path: String)

/** Log severity level, extracted from a log line when recognizable. */
enum class LogLevel(val char: Char?, val label: String) {
    VERBOSE('V', "V"),
    DEBUG('D', "D"),
    INFO('I', "I"),
    WARN('W', "W"),
    ERROR('E', "E"),
    FATAL('F', "F"),
    OTHER(null, "·"),
}

private val LOGCAT_LEVEL = Regex("""^\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}\s+\d+\s+\d+\s+([VDIWEF])""")
private val DMESG_LEVEL = Regex("""^\[\s*\d+\.\d+\]\s+<([0-7])>""")

/** Best-effort detection of the severity level of a log line. */
fun logLevelOf(line: String): LogLevel? {
    LOGCAT_LEVEL.find(line)?.let {
        return when (it.groupValues[1][0]) {
            'V' -> LogLevel.VERBOSE
            'D' -> LogLevel.DEBUG
            'I' -> LogLevel.INFO
            'W' -> LogLevel.WARN
            'E' -> LogLevel.ERROR
            else -> LogLevel.FATAL
        }
    }
    DMESG_LEVEL.find(line)?.let {
        return when (it.groupValues[1][0]) {
            '0' -> LogLevel.FATAL
            '1' -> LogLevel.ERROR
            '2' -> LogLevel.WARN
            '3' -> LogLevel.INFO
            '4' -> LogLevel.DEBUG
            else -> LogLevel.VERBOSE
        }
    }
    val upper = line.trimStart().uppercase()
    return when {
        upper.startsWith("FATAL") -> LogLevel.FATAL
        upper.startsWith("E/") || upper.startsWith("ERROR") -> LogLevel.ERROR
        upper.startsWith("W/") || upper.startsWith("WARNING") -> LogLevel.WARN
        upper.startsWith("I/") || upper.startsWith("INFO") -> LogLevel.INFO
        upper.startsWith("D/") || upper.startsWith("DEBUG") -> LogLevel.DEBUG
        upper.startsWith("V/") || upper.startsWith("VERBOSE") -> LogLevel.VERBOSE
        else -> null
    }
}

/** Discovers and reads root-manager / module log files via `su`. */
object ModuleLogs {

    suspend fun list(): List<LogSource> = withContext(Dispatchers.IO) {
        val command = """
            for f in /data/adb/magisk.log /cache/magisk.log \
                     /data/adb/ksu/log/* /data/adb/ap/log/* \
                     /data/adb/modules/*/*.log; do
              [ -f "${'$'}f" ] && echo "${'$'}f"
            done
        """.trimIndent()
        val out = when (val r = Su.exec(command, timeoutSeconds = 20)) {
            is OpResult.Success -> r.value
            is OpResult.Failure -> r.output ?: ""
        }
        out.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .map { path ->
                val name = when {
                    path.endsWith("/magisk.log") -> "Magisk"
                    path.contains("/ksu/log/") -> "KernelSU · " + path.substringAfterLast('/')
                    path.contains("/ap/log/") -> "APatch · " + path.substringAfterLast('/')
                    path.startsWith("/data/adb/modules/") -> {
                        val parts = path.split('/')
                        val moduleId = parts.getOrNull(4) ?: "module"
                        "Module · $moduleId · " + path.substringAfterLast('/')
                    }
                    else -> path.substringAfterLast('/')
                }
                LogSource(name, path)
            }
    }

    suspend fun read(source: LogSource): OpResult<String> = withContext(Dispatchers.IO) {
        Su.exec("tail -n 2000 '${source.path}'", timeoutSeconds = 30)
    }
}
