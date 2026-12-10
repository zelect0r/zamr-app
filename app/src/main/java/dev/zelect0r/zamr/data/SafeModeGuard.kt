package dev.zelect0r.zamr.data

/**
 * Safe-mode guard backed by marker files under /data/adb/modules (root-owned).
 *
 * When safe mode is activated, a marker plus a boot counter are written. On every
 * boot after that, [bootTick] increments the counter; after [MAX_BOOTS] boots
 * without a re-enable, all modules are automatically re-enabled and the marker is
 * cleared — this protects the device from a disabled-safe-mode bootloop.
 */
object SafeModeGuard {
    const val MODULES_DIR = "/data/adb/modules"
    const val MARKER = "$MODULES_DIR/.zamr_safe_mode"
    const val BOOT_COUNT = "$MODULES_DIR/.zamr_boot_count"
    const val MAX_BOOTS = 3

    /** Marks safe mode as active and resets the boot counter. */
    suspend fun activate(): OpResult<String> =
        Su.exec("touch $MARKER && echo 0 > $BOOT_COUNT; echo done")

    /** Clears the marker and the boot counter. */
    suspend fun deactivate(): OpResult<String> =
        Su.exec("rm -f $MARKER $BOOT_COUNT; echo done")

    /** Runs a root command and returns its trimmed stdout (or the error text). */
    private suspend fun shellOut(command: String): String =
        when (val r = Su.exec(command)) {
            is OpResult.Success -> r.value
            is OpResult.Failure -> r.output ?: ""
        }

    /** Whether safe mode is currently active (marker exists). */
    suspend fun isActive(): Boolean =
        shellOut("test -f $MARKER && echo yes || echo no").contains("yes")

    /** Current number of boots recorded while safe mode is active. */
    suspend fun currentBootCount(): Int =
        shellOut("cat $BOOT_COUNT 2>/dev/null").trim().toIntOrNull() ?: 0

    /**
     * Records one more boot. If [MAX_BOOTS] is reached, re-enables every module
     * (removes `disable` flags) and clears the safe-mode state.
     *
     * @return true when automatic recovery was triggered.
     */
    suspend fun bootTick(): Boolean {
        val next = currentBootCount() + 1
        Su.exec("echo $next > $BOOT_COUNT")
        if (next < MAX_BOOTS) return false
        Su.exec(
            """
            for d in $MODULES_DIR/*/; do
                [ -d "${'$'}d" ] || continue
                [ -f "${'$'}d/module.prop" ] || continue
                [ -f "${'$'}d/disable" ] && rm -f "${'$'}d/disable"
            done
            rm -f $MARKER $BOOT_COUNT
            echo recovered
            """.trimIndent(),
        )
        return true
    }
}
