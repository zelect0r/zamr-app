package dev.zelect0r.zamr.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Watches for completed boots while safe mode is active. After a few consecutive
 * boots without a manual re-enable, modules are automatically re-enabled so the
 * device cannot get stuck in a bootloop caused by safe mode.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (SafeModeGuard.isActive()) {
                    val recovered = SafeModeGuard.bootTick()
                    Log.i(TAG, if (recovered) "auto-recovered after bootloop" else "boot tick recorded")
                }
            } catch (e: Exception) {
                Log.e(TAG, "safe-mode boot tick failed", e)
            }
        }
    }

    private companion object {
        const val TAG = "ZAMR-SafeMode"
    }
}
