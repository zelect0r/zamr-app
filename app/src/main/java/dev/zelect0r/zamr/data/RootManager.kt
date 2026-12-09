package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Erkennt den installierten Root-Manager (Magisk / KernelSU / APatch) über
 * die klassischen Marker unter `/data/adb` bzw. `PATH`.
 */
object RootEnv {

    suspend fun detect(): RootStatus = withContext(Dispatchers.IO) {
        val root = Su.isRootAvailable()
        if (!root) {
            return@withContext RootStatus(available = false, manager = RootManager.UNKNOWN)
        }
        val r = Su.exec(
            """
            for m in magisk ksud apd; do
              if command -v ${'$'}m >/dev/null 2>&1; then echo "CMD:${'$'}m:${'$'}(command -v ${'$'}m)"; fi
            done
            for d in /data/adb/magisk /data/adb/ksud /data/adb/apd; do
              if [ -d "${'$'}d" ] || [ -f "${'$'}d" ]; then echo "DIR:${'$'}d"; fi
            done
            """.trimIndent(),
            timeoutSeconds = 15,
        )
        val out = when (r) {
            is OpResult.Success -> r.value
            is OpResult.Failure -> r.output ?: ""
        }
        val lines = out.lines()

        suspend fun version(cmd: String): String? {
            val res = Su.exec("$cmd -v 2>/dev/null || $cmd -V 2>/dev/null || true", timeoutSeconds = 10)
            return (res as? OpResult.Success)?.value?.takeIf { it.isNotBlank() }
        }

        val hasDir = { s: String -> lines.any { it.startsWith("DIR:$s") } }
        val manager = when {
            hasDir("/data/adb/magisk") || lines.any { it.startsWith("CMD:magisk:") } -> RootManager.MAGISK
            hasDir("/data/adb/ksud") || lines.any { it.startsWith("CMD:ksud:") } -> RootManager.KERNELSU
            hasDir("/data/adb/apd") || lines.any { it.startsWith("CMD:apd:") } -> RootManager.APATCH
            else -> RootManager.UNKNOWN
        }
        val managerVersion = when (manager) {
            RootManager.MAGISK -> version("magisk")
            RootManager.KERNELSU -> version("ksud")
            RootManager.APATCH -> version("apd")
            else -> null
        }
        RootStatus(available = true, manager = manager, managerVersion = managerVersion)
    }
}
