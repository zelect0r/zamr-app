package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

/** Module operations (install, uninstall, enable, actions, reboot). */
object ModuleService {

    /** Installs a ZIP via `/data/adb/modules_update` (standard mechanism, reboot required). */
    suspend fun installZipToModulesUpdate(zipFile: File, moduleId: String): OpResult<String> = withContext(Dispatchers.IO) {
        if (!zipFile.exists()) return@withContext OpResult.Failure("ZIP file not found: ${zipFile.path}")
        val target = "/data/adb/modules_update/$moduleId.zip"
        Su.exec(
            """
            mkdir -p /data/adb/modules_update
            cat '${zipFile.path}' > $target
            chmod 644 $target
            ls -l $target
            """.trimIndent(),
            timeoutSeconds = 120,
        )
    }

    /** Direct installation without reboot: extracts the ZIP to `/data/adb/modules/<id>`. */
    suspend fun installDirect(zipFile: File, moduleId: String): OpResult<String> = withContext(Dispatchers.IO) {
        if (!zipFile.exists()) return@withContext OpResult.Failure("ZIP file not found: ${zipFile.path}")
        Su.exec(
            """
            mkdir -p /data/adb/modules/$moduleId
            unzip -o '${zipFile.path}' -d /data/adb/modules/$moduleId
            chmod -R g+rwX,o+rwX /data/adb/modules/$moduleId 2>/dev/null || true
            ls /data/adb/modules/$moduleId
            """.trimIndent(),
            timeoutSeconds = 180,
        )
    }

    suspend fun uninstall(moduleId: String): OpResult<String> = withContext(Dispatchers.IO) {
        Su.exec(
            """
            rm -rf /data/adb/modules/$moduleId
            rm -f /data/adb/modules_update/$moduleId.zip
            [ ! -e /data/adb/modules/$moduleId ] && echo "OK removed" || echo "WARNING: could not be removed"
            """.trimIndent(),
            timeoutSeconds = 60,
        )
    }

    suspend fun setEnabled(moduleId: String, enabled: Boolean): OpResult<String> = withContext(Dispatchers.IO) {
        val flag = "/data/adb/modules/$moduleId/disable"
        if (enabled) {
            Su.exec("rm -f $flag && echo OK aktiviert", timeoutSeconds = 30)
        } else {
            Su.exec("touch $flag && echo OK deaktiviert", timeoutSeconds = 30)
        }
    }

    /** Runs the module's action script and returns its output. */
    suspend fun runAction(moduleId: String): OpResult<String> = withContext(Dispatchers.IO) {
        val script = "/data/adb/modules/$moduleId/action.sh"
        val exists = Su.exec("test -f $script && echo yes", timeoutSeconds = 10)
        if (exists !is OpResult.Success) {
            return@withContext OpResult.Failure("Module has no action.sh")
        }
        Su.exec("sh $script 2>&1", timeoutSeconds = 120)
    }

    /** Runs the module's action script, streaming each output line to [onLine]. */
    suspend fun runActionStreaming(
        moduleId: String,
        onLine: (String) -> Unit,
    ): OpResult<String> = withContext(Dispatchers.IO) {
        val script = "/data/adb/modules/$moduleId/action.sh"
        val exists = Su.exec("test -f $script && echo yes", timeoutSeconds = 10)
        if (exists !is OpResult.Success) {
            return@withContext OpResult.Failure("Module has no action.sh")
        }
        val r = Su.execStreaming("sh $script 2>&1", timeoutSeconds = 120, onLine = onLine)
        when {
            r.message != null -> OpResult.Failure(r.message, r.stdout)
            r.code == 0 -> OpResult.Success(r.stdout.trim())
            else -> OpResult.Failure("Exit-Code ${r.code}", (r.stdout + "\n" + r.stderr).trim())
        }
    }

    suspend fun reboot(): OpResult<String> = withContext(Dispatchers.IO) {
        Su.exec("reboot", timeoutSeconds = 10)
    }

    /** Reads module.prop directly from a ZIP (for the ZIP import view). */
    fun readModulePropFromZip(zipFile: File): Map<String, String> {
        val props = mutableMapOf<String, String>()
        try {
            ZipInputStream(zipFile.inputStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "module.prop") {
                        val text = zip.bufferedReader().readText()
                        text.lines().forEach { line ->
                            if (line.contains('=')) {
                                props[line.substringBefore('=').trim()] = line.substringAfter('=').trim()
                            }
                        }
                        break
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (_: Exception) {
        }
        return props
    }
}
