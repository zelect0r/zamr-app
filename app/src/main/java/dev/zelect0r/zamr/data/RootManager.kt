package dev.zelect0r.zamr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Detects the installed root manager (Magisk / KernelSU / APatch) via
 * the classic markers under `/data/adb` or `PATH`.
 */
object RootEnv {

    suspend fun detect(): RootStatus = withContext(Dispatchers.IO) {
        // Probe `su` patiently: the first call may wait for the superuser
        // grant dialog (Magisk/KernelSU/APatch), so allow up to 30 seconds.
        val probe = Su.exec("id", timeoutSeconds = 30)
        val rootOk = probe is OpResult.Success && probe.value.contains("uid=0")
        if (!rootOk) {
            val detail = when (probe) {
                is OpResult.Failure -> probe.output?.takeIf { it.isNotBlank() } ?: probe.message
                else -> "su did not return uid=0"
            }
            return@withContext RootStatus(available = false, manager = RootManager.UNKNOWN, detail = detail)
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
