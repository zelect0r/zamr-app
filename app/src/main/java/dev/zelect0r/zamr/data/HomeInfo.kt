package dev.zelect0r.zamr.data

/**
 * Aggregate system/device information shown on the Home tab:
 * root status, device properties, module statistics and storage usage.
 */
data class HomeInfo(
    val rootAvailable: Boolean = false,
    val rootManager: RootManager = RootManager.UNKNOWN,
    val rootVersion: String? = null,
    val kernelVersion: String = "",
    val fingerprint: String = "",
    val architecture: String = "",
    val selinux: String = "",
    val installedCount: Int = 0,
    val updateCount: Long = 0L,
    val activeCount: Int = 0,
    val disabledCount: Int = 0,
    val modulesBytes: Long = 0L,
    val appBytes: Long = 0L,
    val totalBytes: Long = 0L,
)
