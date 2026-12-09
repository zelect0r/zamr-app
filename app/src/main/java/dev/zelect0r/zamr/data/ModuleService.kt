package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

/** Modul-Operationen (Installieren, Deinstallieren, Aktivieren, Aktionen, Reboot). */
object ModuleService {

    /** Installiert ein ZIP über `/data/adb/modules_update` (Standard-Mechanismus, Reboot nötig). */
    suspend fun installZipToModulesUpdate(zipFile: File, moduleId: String): OpResult<String> = withContext(Dispatchers.IO) {
        if (!zipFile.exists()) return@withContext OpResult.Failure("ZIP-Datei nicht gefunden: ${zipFile.path}")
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

    /** Direkte Installation ohne Reboot: entpackt das ZIP nach `/data/adb/modules/<id>`. */
    suspend fun installDirect(zipFile: File, moduleId: String): OpResult<String> = withContext(Dispatchers.IO) {
        if (!zipFile.exists()) return@withContext OpResult.Failure("ZIP-Datei nicht gefunden: ${zipFile.path}")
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
            [ ! -e /data/adb/modules/$moduleId ] && echo "OK entfernt" || echo "WARNUNG: konnte nicht entfernt werden"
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

    /** Führt die Action-Skript des Moduls aus und liefert die Ausgabe. */
    suspend fun runAction(moduleId: String): OpResult<String> = withContext(Dispatchers.IO) {
        val script = "/data/adb/modules/$moduleId/action.sh"
        val exists = Su.exec("test -f $script && echo yes", timeoutSeconds = 10)
        if (exists !is OpResult.Success) {
            return@withContext OpResult.Failure("Modul hat kein action.sh")
        }
        Su.exec("sh $script 2>&1", timeoutSeconds = 120)
    }

    suspend fun reboot(): OpResult<String> = withContext(Dispatchers.IO) {
        Su.exec("reboot", timeoutSeconds = 10)
    }

    /** Liest module.prop direkt aus einem ZIP (für die ZIP-Import-Ansicht). */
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
