package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the installed modules from `/data/adb/modules`. */
object InstalledModules {

    suspend fun list(): List<InstalledModule> = withContext(Dispatchers.IO) {
        val r = Su.exec(
            """
            find /data/adb/modules -mindepth 1 -maxdepth 1 -type d | while IFS= read -r d; do
              [ -n "${'$'}d" ] || continue
              echo "###BEGIN ${'$'}d"
              if [ -f "${'$'}d/module.prop" ]; then cat "${'$'}d/module.prop"; else echo "###FOREIGN"; fi
              if [ -f "${'$'}d/disable" ]; then echo "###DISABLED"; fi
              if [ -f "${'$'}d/webroot/index.html" ]; then echo "###WEBUI"; fi
              if [ -f "${'$'}d/action.sh" ]; then echo "###ACTION"; fi
              echo "###SIZE $(du -sk "${'$'}d" 2>/dev/null | cut -f1)"
              echo "###DATE $(stat -c %Y "${'$'}d" 2>/dev/null || echo 0)"
              echo "###END"
            done
            """.trimIndent(),
            timeoutSeconds = 30,
        )
        val out = when (r) {
            is OpResult.Success -> r.value
            is OpResult.Failure -> r.output ?: ""
        }
        parse(out)
    }

    internal fun parse(raw: String): List<InstalledModule> {
        val modules = mutableListOf<InstalledModule>()
        var current: MutableMap<String, String>? = null
        var dir = ""
        var disabled = false
        var webui = false
        var action = false
        var sizeKb = 0L
        var installedAt = 0L
        var foreign = false

        for (rawLine in raw.lines()) {
            val line = rawLine.trim()
            when {
                line.startsWith("###BEGIN ") -> {
                    current = mutableMapOf()
                    dir = line.removePrefix("###BEGIN ").trim('/')
                    disabled = false
                    webui = false
                    action = false
                    sizeKb = 0L
                    installedAt = 0L
                    foreign = false
                }
                line == "###END" -> {
                    val map = current ?: continue
                    val id = map["id"] ?: dir.substringAfterLast('/')
                    modules += InstalledModule(
                        id = id,
                        dir = dir,
                        name = map["name"] ?: id,
                        version = map["version"] ?: "?",
                        versionCode = map["versionCode"]?.toIntOrNull() ?: 0,
                        author = map["author"] ?: "",
                        description = map["description"] ?: "",
                        enabled = !disabled,
                        hasWebUi = webui,
                        hasAction = action,
                        foreign = foreign,
                        sizeBytes = sizeKb * 1024L,
                        // Some module dirs carry bogus 1970s timestamps; hide those.
                        installedAt = if (installedAt > 946684800L) installedAt * 1000L else 0L,
                        updateJson = map["updateJson"] ?: "",
                    )
                    current = null
                }
                line == "###DISABLED" -> disabled = true
                line == "###FOREIGN" -> foreign = true
                line == "###WEBUI" -> webui = true
                line == "###ACTION" -> action = true
                line.startsWith("###SIZE") -> {
                    sizeKb = line.removePrefix("###SIZE").trim().toLongOrNull() ?: 0L
                }
                line.startsWith("###DATE") -> {
                    installedAt = line.removePrefix("###DATE").trim().toLongOrNull() ?: 0L
                }
                line.contains('=') && current != null -> {
                    val key = line.substringBefore('=').trim()
                    val value = line.substringAfter('=').trim()
                    current[key] = value
                }
            }
        }
        return modules
    }
}
