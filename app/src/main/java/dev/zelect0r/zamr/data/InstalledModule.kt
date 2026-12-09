package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Liest die installierten Module aus `/data/adb/modules`. */
object InstalledModules {

    suspend fun list(): List<InstalledModule> = withContext(Dispatchers.IO) {
        val r = Su.exec(
            """
            for d in /data/adb/modules/*/; do
              [ -d "${'$'}d" ] || continue
              [ -f "${'$'}d/module.prop" ] || continue
              echo "###BEGIN ${'$'}d"
              cat "${'$'}d/module.prop"
              if [ -f "${'$'}d/disable" ]; then echo "###DISABLED"; fi
              if [ -f "${'$'}d/webroot/index.html" ]; then echo "###WEBUI"; fi
              if [ -f "${'$'}d/action.sh" ]; then echo "###ACTION"; fi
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

    private fun parse(raw: String): List<InstalledModule> {
        val modules = mutableListOf<InstalledModule>()
        var current: MutableMap<String, String>? = null
        var dir = ""
        var disabled = false
        var webui = false
        var action = false

        for (rawLine in raw.lines()) {
            val line = rawLine.trim()
            when {
                line.startsWith("###BEGIN ") -> {
                    current = mutableMapOf()
                    dir = line.removePrefix("###BEGIN ").trim('/')
                    disabled = false
                    webui = false
                    action = false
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
                    )
                    current = null
                }
                line == "###DISABLED" -> disabled = true
                line == "###WEBUI" -> webui = true
                line == "###ACTION" -> action = true
                line.contains('=') && current != null -> {
                    val key = line.substringBefore('=').trim()
                    val value = line.substringAfter('=').trim()
                    current!![key] = value
                }
            }
        }
        return modules
    }
}
