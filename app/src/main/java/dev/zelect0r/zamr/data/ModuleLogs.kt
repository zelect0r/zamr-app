package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A single log file found on the device (root manager or module logs). */
data class LogSource(val name: String, val path: String)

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
