package dev.zelect0r.zamr.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Log
import android.widget.Toast
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zelect0r.zamr.BuildConfig
import dev.zelect0r.zamr.data.ApkVerifier
import dev.zelect0r.zamr.data.AppRelease
import dev.zelect0r.zamr.data.AppUpdateChecker
import dev.zelect0r.zamr.data.Hashes
import dev.zelect0r.zamr.data.HomeInfo
import dev.zelect0r.zamr.data.InteractiveSession
import dev.zelect0r.zamr.data.ExternalUpdate
import dev.zelect0r.zamr.data.InstalledModule
import dev.zelect0r.zamr.data.InstalledModules
import dev.zelect0r.zamr.data.LogSource
import dev.zelect0r.zamr.data.ModuleCompatibility
import dev.zelect0r.zamr.data.ModuleLogs
import dev.zelect0r.zamr.data.ModuleService
import dev.zelect0r.zamr.data.OpResult
import dev.zelect0r.zamr.data.RepoApi
import dev.zelect0r.zamr.data.UpdateJsonChecker
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import dev.zelect0r.zamr.R
import dev.zelect0r.zamr.data.RepoModule
import dev.zelect0r.zamr.data.RootEnv
import dev.zelect0r.zamr.data.RootManager
import dev.zelect0r.zamr.data.RootStatus
import dev.zelect0r.zamr.data.CertPinner
import dev.zelect0r.zamr.data.CompatibilityReport
import dev.zelect0r.zamr.data.DownloadRanges
import dev.zelect0r.zamr.data.SafeModeGuard
import dev.zelect0r.zamr.data.ZamrWidgetProvider
import dev.zelect0r.zamr.data.Su
import dev.zelect0r.zamr.data.TerminalLog
import dev.zelect0r.zamr.data.UpdateWorker
import dev.zelect0r.zamr.data.WebUiServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface Route {
    data object Tabs : Route
    data class Detail(val moduleId: String) : Route
    data class WebUi(val moduleId: String) : Route
    data object ZipImport : Route
    data object Logs : Route
    data class Terminal(val title: String) : Route
}

/** Live status of the install terminal. */
enum class TerminalStatus { RUNNING, SUCCESS, FAILED }

/**
 * Modules that have no webroot on the device but ship a built-in WebUI
 * inside this app's assets (`assets/webui/<moduleId>/index.html`).
 */
private val BUILTIN_WEBUI_MODULES = setOf("zygisk_vector")

/** Strips Unicode/emoji styling so names like ".𝙄𝙣𝙩𝙚𝙜𝙧𝙞𝙩𝙮 𝘽𝙤𝙭 📦" can be compared. */
internal fun normalizeModuleName(s: String): String =
    s.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

/**
 * Builds the displayed rows by pairing feed modules with installed modules.
 * Matching order: unambiguous normalized name (ASCII only, empty names never
 * match) → exact folder id → unambiguous versionCode. Installed modules that
 * pair with nothing become standalone third-party rows (repo == null).
 */
internal fun buildRows(
    repoModules: List<RepoModule>,
    installed: List<InstalledModule>,
    externalUpdates: Map<String, ExternalUpdate> = emptyMap(),
): List<ModuleRow> {
    val usedRepoIds = mutableSetOf<String>()
    val usedInstalledIds = mutableSetOf<String>()
    val paired = mutableMapOf<String, InstalledModule>() // repoId -> installed

    fun pair(repoId: String, m: InstalledModule) {
        paired[repoId] = m
        usedRepoIds += repoId
        usedInstalledIds += m.id
    }

    // 1) Prefer an unambiguous match by normalized name – the user-visible
    //    identity (e.g. Integrity Box installed under a legacy folder id).
    //    Names that normalize to nothing (pure symbols/unicode) never match.
    for (m in installed) {
        if (m.id in usedInstalledIds) continue
        val normName = normalizeModuleName(m.name)
        if (normName.isEmpty()) continue
        val byName = repoModules.filter {
            it.id !in usedRepoIds &&
                normalizeModuleName(it.name ?: "") == normName
        }
        if (byName.size == 1) pair(byName.single().id, m)
    }

    // 2) Exact folder id match for everything left over.
    for (m in installed) {
        if (m.id in usedInstalledIds) continue
        val byId = repoModules.firstOrNull { it.id == m.id && it.id !in usedRepoIds }
        if (byId != null) pair(byId.id, m)
    }

    // 3) Last resort: unambiguous versionCode match.
    for (m in installed) {
        if (m.id in usedInstalledIds) continue
        if (m.versionCode <= 0) continue
        val byVersion = repoModules.filter {
            it.id !in usedRepoIds && it.versionCode == m.versionCode && it.versionCode > 0
        }
        if (byVersion.size == 1) pair(byVersion.single().id, m)
    }

    val rows = repoModules.map { ModuleRow(it, paired[it.id]) }.toMutableList()
    for (m in installed) {
        if (m.id !in usedInstalledIds) rows += ModuleRow(null, m, externalUpdates[m.id])
    }
    return rows.sortedBy { it.name.lowercase() }
}

/** Combined view for the UI: repo module + installation status. */
@Immutable
data class ModuleRow(
    val repo: RepoModule?,
    val installed: InstalledModule?,
    val externalUpdate: ExternalUpdate? = null,
) {
    val id: String get() = repo?.id ?: installed!!.id
    val deviceId: String get() = installed?.id ?: repo?.id ?: ""
    val name: String get() = repo?.name ?: installed!!.name
    val author: String get() = repo?.author ?: installed!!.author
    val description: String get() = repo?.description ?: installed!!.description
    val isInstalled: Boolean get() = installed != null
    val isEnabled: Boolean get() = installed?.enabled ?: true
    val hasWebUi: Boolean get() = installed?.hasWebUi == true
    val hasAction: Boolean get() = installed?.hasAction == true || repo?.features?.action == true
    val installedVersion: String get() = installed?.version ?: ""
    val latestVersion: String
        get() = repo?.let(ModuleCompatibility::newestVersion)?.version ?: externalUpdate?.version.orEmpty()
    val latestVersionCode: Int
        get() = repo?.let(ModuleCompatibility::newestVersion)?.versionCode ?: externalUpdate?.versionCode ?: 0
    val installedSizeBytes: Long get() = installed?.sizeBytes ?: 0L
    val installedAt: Long get() = installed?.installedAt ?: 0L
    val repoSizeBytes: Long get() = repo?.size ?: repo?.let(ModuleCompatibility::newestVersion)?.size ?: 0L
    val categories: List<String>
        get() = (repo?.categories ?: listOfNotNull(repo?.category))
            .filter { it.isNotBlank() }
            .distinct()
    val updateAvailable: Boolean
        get() {
            if (!isInstalled) return false
            if (repo != null) {
                val latest = ModuleCompatibility.newestVersion(repo) ?: return false
                return ModuleCompatibility.isOutdated(installed!!, latest)
            }
            val external = externalUpdate ?: return false
            return UpdateJsonChecker.isOutdated(installed!!, external)
        }
}

/** A single-module install paused until the user accepts compatibility warnings. */
data class PendingInstall(
    val moduleId: String,
    val moduleName: String,
    val warnings: List<String>,
)

data class UiState(
    val rootStatus: RootStatus? = null,
    val homeInfo: HomeInfo = HomeInfo(),
    val loadingRepo: Boolean = false,
    val repoModules: List<RepoModule> = emptyList(),
    val installed: List<InstalledModule> = emptyList(),
    val busy: String? = null,
    val snackbar: String? = null,
    val actionOutput: String? = null,
    val route: Route = Route.Tabs,
    val repoBaseUrl: String = "",
    val themeIndex: Int = 0,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val rootMethod: String = "", // "" = auto-detect (Magisk/KernelSU/APatch)
    val rootSelectionDismissed: Boolean = false,
    val terminalTitle: String = "",
    val terminalLines: List<String> = emptyList(),
    val terminalStatus: TerminalStatus? = null,
    val terminalRebootNeeded: Boolean = false,
    val terminalInteractive: Boolean = false,
    val selectedTab: MainTab = MainTab.HOME,
    val webUiUrl: String? = null,
    // In-app updater
    val updateChecking: Boolean = false,
    val appUpdate: AppRelease? = null,
    val updateDownloading: Boolean = false,
    val updateProgress: Float = 0f,
    val updateDownloadedFile: File? = null,
    val updateDownloadedVersion: String = "",
    val updateDownloadedSha256: String? = null,
    // Background module-update notifications (Settings toggle)
    val moduleUpdateNotifications: Boolean = true,
    // Third-party (feed-foreign) module update checks via updateJson (Settings toggle)
    val thirdPartyUpdatesEnabled: Boolean = false,
    // Detected updates of feed-foreign modules (moduleId -> update)
    val externalUpdates: Map<String, ExternalUpdate> = emptyMap(),
    // Background update check interval in hours (Settings dropdown)
    val updateCheckIntervalHours: Long = 6L,
    // Background update checks only on unmetered (Wi-Fi) networks (Settings toggle)
    val wifiOnlyBackgroundChecks: Boolean = true,
    // Use the accent color as the widget background (Settings toggle)
    val widgetAccentBackground: Boolean = false,
    // Recently viewed module ids (most recent first, max 10)
    val recentModules: List<String> = emptyList(),
    // Show the recently viewed row in the repo tab (Settings toggle)
    val recentModulesEnabled: Boolean = true,
    // Post-update "What's new" dialog (populated once after an update)
    val whatsNewVersion: String = "",
    val whatsNewNotes: String = "",
    // Appearance
    val dynamicColor: Boolean = false,
    val language: String = "system",
    // Module install / download progress
    val moduleProgress: Map<String, Float> = emptyMap(),
    val installingModules: Set<String> = emptySet(),
    val rebootRequired: Boolean = false,
    // Safe-mode guard boot counter (bootloop protection)
    val safeModeBootCount: Int = 0,
    // Install confirmation (compatibility warnings)
    val pendingInstall: PendingInstall? = null,
    // Repo index cache
    val repoFromCache: Boolean = false,
    val repoCacheTimestamp: Long = 0L,
    // Logs viewer
    val logSources: List<LogSource> = emptyList(),
    val selectedLog: LogSource? = null,
    val logContent: String = "",
    val loadingLogs: Boolean = false,
) {
    val rows: List<ModuleRow>
        get() = buildRows(repoModules, installed, externalUpdates)
}

class MainViewModel : ViewModel() {

    private val _state = MutableStateFlow(UiState(repoBaseUrl = DEFAULT_REPO_URL))
    val state: StateFlow<UiState> = _state.asStateFlow()

    val webUiServer = WebUiServer()

    private var appContext: Context? = null

    fun attach(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
            val prefs = appContext!!.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getString(KEY_REPO_URL, null)
            if (!saved.isNullOrBlank() && saved != _state.value.repoBaseUrl) {
                _state.value = _state.value.copy(repoBaseUrl = saved.trimEnd('/'))
            }
            val savedTheme = prefs.getInt(KEY_THEME, 0)
            if (savedTheme >= 0 && savedTheme < THEMES.size && savedTheme != _state.value.themeIndex) {
                _state.value = _state.value.copy(themeIndex = savedTheme)
            }
            val savedMode = prefs.getString(KEY_THEME_MODE, null)
            if (!savedMode.isNullOrBlank()) {
                val parsed = runCatching { ThemeMode.valueOf(savedMode) }.getOrNull()
                if (parsed != null && parsed != _state.value.themeMode) {
                    _state.value = _state.value.copy(themeMode = parsed)
                }
            }
            val savedRootMethod = prefs.getString(KEY_ROOT_METHOD, null)
            if (!savedRootMethod.isNullOrBlank() && savedRootMethod != _state.value.rootMethod) {
                _state.value = _state.value.copy(rootMethod = savedRootMethod)
            }
            val savedSelDismissed = prefs.getBoolean(KEY_ROOT_SELECTION_DISMISSED, false)
            if (savedSelDismissed != _state.value.rootSelectionDismissed) {
                _state.value = _state.value.copy(rootSelectionDismissed = savedSelDismissed)
            }
            val savedDynamic = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)
            if (savedDynamic != _state.value.dynamicColor) {
                _state.value = _state.value.copy(dynamicColor = savedDynamic)
            }
            val savedLanguage = prefs.getString(KEY_LANGUAGE, "system") ?: "system"
            if (savedLanguage != _state.value.language) {
                _state.value = _state.value.copy(language = savedLanguage)
            }
            val savedModuleNotifs = prefs.getBoolean(KEY_MODULE_UPDATE_NOTIFICATIONS, true)
            if (savedModuleNotifs != _state.value.moduleUpdateNotifications) {
                _state.value = _state.value.copy(moduleUpdateNotifications = savedModuleNotifs)
            }
            val savedThirdParty = prefs.getBoolean(KEY_THIRD_PARTY_UPDATES, false)
            if (savedThirdParty != _state.value.thirdPartyUpdatesEnabled) {
                _state.value = _state.value.copy(thirdPartyUpdatesEnabled = savedThirdParty)
            }
            val savedIntervalHours = prefs.getLong(KEY_UPDATE_CHECK_INTERVAL, 6L)
            if (savedIntervalHours != _state.value.updateCheckIntervalHours) {
                _state.value = _state.value.copy(updateCheckIntervalHours = savedIntervalHours)
            }
            val savedWifiOnly = prefs.getBoolean(KEY_UPDATE_WIFI_ONLY, true)
            if (savedWifiOnly != _state.value.wifiOnlyBackgroundChecks) {
                _state.value = _state.value.copy(wifiOnlyBackgroundChecks = savedWifiOnly)
            }
            val savedWidgetAccent = prefs.getBoolean(KEY_WIDGET_ACCENT, false)
            if (savedWidgetAccent != _state.value.widgetAccentBackground) {
                _state.value = _state.value.copy(widgetAccentBackground = savedWidgetAccent)
            }
            val savedRecent = prefs.getString(KEY_RECENT_MODULES, null)
            if (!savedRecent.isNullOrBlank()) {
                val parsed = savedRecent.split("|").filter { it.isNotBlank() }.take(MAX_RECENT_MODULES)
                if (parsed != _state.value.recentModules) {
                    _state.value = _state.value.copy(recentModules = parsed)
                }
            }
            val savedRecentEnabled = prefs.getBoolean(KEY_RECENT_MODULES_ENABLED, true)
            if (savedRecentEnabled != _state.value.recentModulesEnabled) {
                _state.value = _state.value.copy(recentModulesEnabled = savedRecentEnabled)
            }
            // Detect a completed app update and offer the changelog once.
            val knownVersion = prefs.getString(KEY_KNOWN_VERSION, null)
            if (knownVersion != BuildConfig.VERSION_NAME) {
                if (prefs.getString(KEY_PENDING_CHANGELOG_VERSION, null) == BuildConfig.VERSION_NAME) {
                    val notes = prefs.getString(KEY_PENDING_CHANGELOG_NOTES, null)
                    if (!notes.isNullOrBlank()) {
                        _state.value = _state.value.copy(
                            whatsNewVersion = BuildConfig.VERSION_NAME,
                            whatsNewNotes = notes,
                        )
                    }
                }
                prefs.edit().putString(KEY_KNOWN_VERSION, BuildConfig.VERSION_NAME).apply()
            }
        }
        maybeAutoCheckUpdate()
        appContext?.let { UpdateWorker.schedule(it) }
    }

    /** Dismisses the "What's new" dialog. */
    fun dismissWhatsNew() {
        if (_state.value.whatsNewVersion.isNotEmpty()) {
            _state.value = _state.value.copy(whatsNewVersion = "", whatsNewNotes = "")
        }
    }

    /** Toggles background module-update notifications. */
    fun setModuleUpdateNotifications(enabled: Boolean) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_MODULE_UPDATE_NOTIFICATIONS, enabled)?.apply()
        if (_state.value.moduleUpdateNotifications != enabled) {
            _state.value = _state.value.copy(moduleUpdateNotifications = enabled)
        }
    }

    /** Toggles update checks for third-party modules (their own updateJson feed). */
    fun setThirdPartyUpdatesEnabled(enabled: Boolean) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_THIRD_PARTY_UPDATES, enabled)?.apply()
        if (_state.value.thirdPartyUpdatesEnabled != enabled) {
            _state.value = _state.value.copy(
                thirdPartyUpdatesEnabled = enabled,
                externalUpdates = if (enabled) _state.value.externalUpdates else emptyMap(),
            )
        }
    }

    /** Sets the background update-check interval and reschedules the worker. */
    fun setUpdateCheckInterval(hours: Long) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putLong(KEY_UPDATE_CHECK_INTERVAL, hours)?.apply()
        if (_state.value.updateCheckIntervalHours != hours) {
            _state.value = _state.value.copy(updateCheckIntervalHours = hours)
        }
        appContext?.let { UpdateWorker.schedule(it) }
    }

    /** Toggles the Wi-Fi-only constraint for background update checks. */
    fun setUpdateWifiOnly(enabled: Boolean) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_UPDATE_WIFI_ONLY, enabled)?.apply()
        if (_state.value.wifiOnlyBackgroundChecks != enabled) {
            _state.value = _state.value.copy(wifiOnlyBackgroundChecks = enabled)
        }
        appContext?.let { UpdateWorker.schedule(it) }
    }

    /** Toggles the accent-colored widget background. */
    fun setWidgetAccentBackground(enabled: Boolean) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_WIDGET_ACCENT, enabled)?.apply()
        if (_state.value.widgetAccentBackground != enabled) {
            _state.value = _state.value.copy(widgetAccentBackground = enabled)
        }
    }

    /** Remembers a module as recently viewed (deduplicated, most recent first). */
    fun markRecent(moduleId: String) {
        val current = _state.value.recentModules
        if (current.firstOrNull() == moduleId) return
        val updated = (listOf(moduleId) + current.filter { it != moduleId }).take(MAX_RECENT_MODULES)
        _state.value = _state.value.copy(recentModules = updated)
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putString(KEY_RECENT_MODULES, updated.joinToString("|"))?.apply()
    }

    /** Toggles the recently viewed modules row in the repo tab. */
    fun setRecentModulesEnabled(enabled: Boolean) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_RECENT_MODULES_ENABLED, enabled)?.apply()
        if (_state.value.recentModulesEnabled != enabled) {
            _state.value = _state.value.copy(recentModulesEnabled = enabled)
        }
    }

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            doRefresh()
        }
    }

    /** Refresh, then show a system toast about the update status. */
    fun refreshAndNotify() {
        viewModelScope.launch {
            doRefresh()
            val updates = _state.value.rows.count { it.updateAvailable }
            val message = if (updates == 0) {
                str(R.string.vm_everything_up_to_date)
            } else {
                str(R.string.vm_updates_count, updates)
            }
            appContext?.let { Toast.makeText(it, message, Toast.LENGTH_SHORT).show() }
        }
    }

    /** Show a brief system toast (used for short-lived UI feedback). */
    fun toast(message: String) {
        appContext?.let { Toast.makeText(it, message, Toast.LENGTH_SHORT).show() }
    }

    private suspend fun doRefresh() {
        _state.value = _state.value.copy(loadingRepo = true)
        // The three independent blocking operations (root detection, installed
        // modules, repo index) run in parallel on IO and are joined below.
        try {
            coroutineScope {
            val detectedRootDeferred = async(Dispatchers.IO) { RootEnv.detect() }
            val installedDeferred = async(Dispatchers.IO) { InstalledModules.list() }
            val repoResultDeferred = async(Dispatchers.IO) {
                val ctx = appContext
                if (ctx != null) {
                    RepoApi.fetchIndex(_state.value.repoBaseUrl, ctx, repoCacheFile())
                } else {
                    OpResult.Failure("No application context")
                }
            }
            val detectedRoot = detectedRootDeferred.await()
            val root = if (_state.value.rootMethod.isBlank()) {
                detectedRoot
            } else {
                val mgr = when (_state.value.rootMethod) {
                    "magisk" -> RootManager.MAGISK
                    "kernelsu" -> RootManager.KERNELSU
                    "apatch" -> RootManager.APATCH
                    else -> detectedRoot.manager
                }
                detectedRoot.copy(manager = mgr)
            }
            webUiServer.setBridgeManager(_state.value.rootMethod.ifBlank { null })
            val installed = installedDeferred.await()
            val repoResult = repoResultDeferred.await()
            _state.value = _state.value.copy(rootStatus = root, installed = installed)
            refreshWidgets()
            when (repoResult) {
                is OpResult.Success -> {
                    val fromCache = repoResult.output == RepoApi.CACHE_MARKER
                    _state.value = _state.value.copy(
                        repoModules = repoResult.value.modules.sortedBy { (it.name ?: it.id).lowercase() },
                        repoFromCache = fromCache,
                        repoCacheTimestamp = repoCacheFile()?.lastModified() ?: 0L,
                        snackbar = if (fromCache) str(R.string.vm_offline_cache) else _state.value.snackbar,
                    )
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(
                        snackbar = repoResult.message,
                        repoFromCache = false,
                        repoCacheTimestamp = repoCacheFile()?.lastModified() ?: 0L,
                    )
                }
            }
                _state.value = _state.value.copy(loadingRepo = false)
            checkExternalUpdates()
            refreshHomeInfo()
            }
        } finally {
            // Never leave the refresh flag set, even if an operation throws.
            _state.value = _state.value.copy(loadingRepo = false)
        }
    }

    private suspend fun loadInstalled() {
        val installed = withContext(Dispatchers.IO) { InstalledModules.list() }
        _state.value = _state.value.copy(installed = installed)
        refreshHomeInfo()
        refreshWidgets()
    }

    /**
     * Fetches the updateJson feeds of feed-foreign installed modules (when the
     * Settings toggle is on). Results land in [UiState.externalUpdates]; per-
     * module failures are silent (no feed, unreachable, or invalid payload).
     */
    private suspend fun checkExternalUpdates() {
        val updates = if (!_state.value.thirdPartyUpdatesEnabled) {
            emptyMap()
        } else {
            val candidates = _state.value.installed.filter { it.updateJson.isNotBlank() }
            if (candidates.isEmpty()) {
                emptyMap()
            } else {
                withContext(Dispatchers.IO) { UpdateJsonChecker.check(candidates) }
            }
        }
        _state.value = _state.value.copy(externalUpdates = updates)
    }

    /**
     * Collects the device/system information shown on the Home tab: kernel
     * version and SELinux state via su, fingerprint/architecture from Build,
     * storage usage via StorageStatsManager + StatFs, and the cumulative
     * module-update counter from prefs.
     */
    private suspend fun refreshHomeInfo() {
        val st = _state.value
        val info = withContext(Dispatchers.IO) {
            val ctx = appContext
            var appBytes = 0L
            var totalBytes = 0L
            if (ctx != null) {
                try {
                    val ai = ctx.packageManager.getApplicationInfo(ctx.packageName, 0)
                    appBytes = File(ai.sourceDir).length()
                } catch (_: Throwable) {
                    // PackageManager may fail on some devices; appBytes stays 0.
                }
                try {
                    totalBytes = StatFs(Environment.getDataDirectory().absolutePath).totalBytes
                } catch (_: Throwable) {
                    // Ignore; the storage bar is simply hidden when total is 0.
                }
            }
            val selinuxRes = Su.exec("getenforce", timeoutSeconds = 10)
            val selinux = (selinuxRes as? OpResult.Success)?.value?.trim().orEmpty()
            val kernelRes = Su.exec("uname -r", timeoutSeconds = 10)
            val kernel = (kernelRes as? OpResult.Success)?.value?.trim().orEmpty()
                .ifBlank { System.getProperty("os.version").orEmpty() }
            val updateCount = ctx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.getLong(KEY_MODULE_UPDATE_COUNT, 0L) ?: 0L
            HomeInfo(
                rootAvailable = st.rootStatus?.available == true,
                rootManager = st.rootStatus?.manager ?: RootManager.UNKNOWN,
                rootVersion = st.rootStatus?.managerVersion,
                kernelVersion = kernel,
                fingerprint = Build.FINGERPRINT,
                architecture = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
                selinux = selinux.ifBlank { str(R.string.home_unknown) },
                installedCount = st.installed.size,
                updateCount = updateCount,
                activeCount = st.installed.count { it.enabled },
                disabledCount = st.installed.count { !it.enabled },
                modulesBytes = st.installed.sumOf { it.sizeBytes },
                appBytes = appBytes,
                totalBytes = totalBytes,
            )
        }
        _state.value = _state.value.copy(homeInfo = info)
    }

    /** Increments the cumulative module-update counter (persisted). */
    private fun bumpUpdateCount() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val count = prefs.getLong(KEY_MODULE_UPDATE_COUNT, 0L) + 1L
        prefs.edit().putLong(KEY_MODULE_UPDATE_COUNT, count).apply()
    }

    private suspend fun fetchRepo() {
        val r = withContext(Dispatchers.IO) {
            val ctx = appContext
            if (ctx != null) {
                RepoApi.fetchIndex(_state.value.repoBaseUrl, ctx)
            } else {
                OpResult.Failure("No application context")
            }
        }
        when (r) {
            is OpResult.Success -> {
                _state.value = _state.value.copy(
                    repoModules = r.value.modules.sortedBy { (it.name ?: it.id).lowercase() },
                )
            }
            is OpResult.Failure -> {
                _state.value = _state.value.copy(snackbar = r.message)
            }
        }
    }

    fun navigate(route: Route) {
        if (route == _state.value.route) return
        viewModelScope.launch { doNavigate(route) }
    }

    /** Opens a module detail screen from a deep link (`zamr://module/<id>`). */
    fun openDeepLink(moduleId: String) {
        if (_state.value.repoModules.none { it.id == moduleId }) {
            _state.value = _state.value.copy(
                route = Route.Tabs,
                snackbar = str(R.string.detail_not_found),
            )
            return
        }
        navigate(Route.Detail(moduleId))
    }

    /** Switches the bottom navigation tab (only meaningful on the Tabs screen). */
    fun selectTab(tab: MainTab) {
        if (_state.value.route !is Route.Tabs) return
        if (tab == _state.value.selectedTab) return
        _state.value = _state.value.copy(selectedTab = tab)
    }

    /** Back navigation: returns to the previously active tab instead of exiting. */
    fun navigateBack() {
        if (_state.value.route is Route.Tabs) return
        _state.value = _state.value.copy(route = Route.Tabs)
    }

    private suspend fun doNavigate(route: Route) {
        val current = _state.value.route
        if (route is Route.Detail) markRecent(route.moduleId)
        if (route is Route.WebUi) {
            val installed = _state.value.installed.firstOrNull { it.id == route.moduleId }
            val repo = _state.value.repoModules.firstOrNull { it.id == route.moduleId }
            val isBuiltIn = (installed?.id ?: route.moduleId) in BUILTIN_WEBUI_MODULES
            val hasWebUi = installed?.hasWebUi == true || isBuiltIn
            if (!hasWebUi) {
                _state.value = _state.value.copy(snackbar = str(R.string.vm_no_webui))
                return
            }
            val deviceId = installed?.id ?: route.moduleId
            Log.i("ZAMR-WebUI", "navigate WebUI deviceId=$deviceId")
            val root =
                if (isBuiltIn) {
                    ensureBuiltInWebUi(route.moduleId)
                } else {
                    val src = File("/data/adb/modules/$deviceId/webroot")
                    cacheWebrootFor(src, deviceId) ?: src
                }
            if (root == null || !root.isDirectory || !File(root, "index.html").exists()) {
                _state.value = _state.value.copy(
                    snackbar = str(R.string.vm_no_webui_files),
                )
                return
            }
            // Register under both the device folder id and the repo id, so the
            // URL works regardless which id a screen passes in.
            webUiServer.register(deviceId, root)
            if (repo != null && repo.id != deviceId) webUiServer.register(repo.id, root)
            if (!webUiServer.ensureStarted()) {
                _state.value = _state.value.copy(snackbar = str(R.string.vm_webui_server_failed))
                return
            }
        }
        if (current is Route.WebUi) {
            val curRepo = _state.value.repoModules.firstOrNull { it.id == current.moduleId }
            if (curRepo != null && curRepo.id != current.moduleId) webUiServer.unregister(curRepo.id)
            webUiServer.unregister(current.moduleId)
        }
        if (route is Route.WebUi) {
            _state.value = _state.value.copy(
                route = route,
                webUiUrl = "http://127.0.0.1:${webUiServer.listeningPort}/${route.moduleId}/index.html",
            )
        } else {
            _state.value = _state.value.copy(route = route, webUiUrl = null)
        }
    }

    /**
     * Copies the module's built-in WebUI (shipped in app assets under
     * `assets/webui/<moduleId>/`) into the webui cache dir. This replaces the
     * missing webroot for modules like Vector that have no static WebUI.
     * Returns the cache directory, or null on failure.
     */
    private fun ensureBuiltInWebUi(moduleId: String): File? {
        val ctx = appContext ?: return null
        return try {
            val target = File(File(ctx.cacheDir, "webui"), moduleId)
            if (!File(target, "index.html").exists()) {
                target.deleteRecursively()
                target.mkdirs()
                val base = "webui/$moduleId"
                ctx.assets.list(base)?.forEach { name ->
                    ctx.assets.open("$base/$name").use { input ->
                        File(target, name).outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
            target
        } catch (e: Exception) {
            Log.e("ZAMR-WebUI", "built-in WebUI copy failed", e)
            null
        }
    }

    /**
     * Copies a module's webroot into the app cache via su, so the local HTTP
     * server can read it without filesystem permission on /data/adb.
     * Returns the cache directory, or null (with a snackbar) on failure.
     */
    private suspend fun cacheWebrootFor(src: File, moduleId: String): File? {
        val cache = appContext?.let { File(it.cacheDir, "webui") } ?: return null
        val dst = File(cache, moduleId)
        val parent = dst.parentFile?.path ?: return null
        val res = Su.exec(
            "rm -rf '${dst.path}' && mkdir -p '$parent' && cp -r '${src.path}'/. '${dst.path}/'",
        )
        return when (res) {
            is OpResult.Success -> dst
            is OpResult.Failure -> {
                _state.value = _state.value.copy(snackbar = str(R.string.vm_no_webui_files) + ": " + res.message)
                null
            }
        }
    }

    /** Installs (or updates) a repo module, showing progress on the module card. */
    /** Installs every outdated module with a newer feed or updateJson version. */
    fun autoUpdateAll() {
        viewModelScope.launch {
            loadInstalled()
            fetchRepo()
            checkExternalUpdates()
            val s = _state.value
            val byId = s.installed.associateBy { it.id }
            val ids = buildList {
                addAll(
                    s.repoModules.mapNotNull { module ->
                        val installedModule = byId[module.id] ?: return@mapNotNull null
                        val latest = ModuleCompatibility.newestVersion(module) ?: return@mapNotNull null
                        if (ModuleCompatibility.isOutdated(installedModule, latest)) module.id else null
                    },
                )
                if (s.thirdPartyUpdatesEnabled) {
                    addAll(
                        s.externalUpdates.keys.filter { id ->
                            val m = byId[id] ?: return@filter false
                            UpdateJsonChecker.isOutdated(m, s.externalUpdates.getValue(id))
                        },
                    )
                }
            }.distinct()
            if (ids.isEmpty()) {
                _state.value = _state.value.copy(snackbar = str(R.string.updates_up_to_date))
            } else {
                installModules(ids)
            }
        }
    }

    fun installModule(moduleId: String) {
        val module = _state.value.repoModules.firstOrNull { it.id == moduleId }
        val warnings = if (module != null) {
            ModuleCompatibility.preflight(module, Build.VERSION.SDK_INT)
        } else {
            emptyList()
        }
        if (warnings.isNotEmpty() && module != null) {
            _state.value = _state.value.copy(
                pendingInstall = PendingInstall(moduleId, module.name ?: moduleId, warnings),
            )
            return
        }
        startInstall(moduleId)
    }

    /** Continues a single install after the user accepted the compatibility warnings. */
    fun confirmPendingInstall() {
        val pending = _state.value.pendingInstall ?: return
        _state.value = _state.value.copy(pendingInstall = null)
        startInstall(pending.moduleId)
    }

    fun dismissPendingInstall() {
        if (_state.value.pendingInstall == null) return
        _state.value = _state.value.copy(pendingInstall = null)
    }

    private fun startInstall(moduleId: String) {
        viewModelScope.launch {
            val error = installOne(moduleId)
            if (error != null) {
                _state.value = _state.value.copy(snackbar = str(R.string.vm_install_failed, error))
            } else {
                _state.value = _state.value.copy(
                    snackbar = str(R.string.vm_install_success_reboot),
                    rebootRequired = true,
                )
            }
        }
    }

    /** Installs/updates several modules sequentially (batch mode). */
    fun installModules(moduleIds: List<String>) {
        if (moduleIds.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            var failed = 0
            for (id in moduleIds) {
                if (installOne(id) == null) ok++ else failed++
            }
            val message = buildString {
                append(str(R.string.vm_batch_ok, ok))
                if (failed > 0) append(str(R.string.vm_batch_failed, failed))
                append(str(R.string.vm_batch_dot))
                if (ok > 0) append(str(R.string.vm_batch_reboot))
            }
            _state.value = _state.value.copy(
                snackbar = message,
                rebootRequired = ok > 0 || _state.value.rebootRequired,
            )
        }
    }

    /** Downloads + installs one module; returns an error message or null on success. */
    private suspend fun installOne(moduleId: String): String? {
        val state = _state.value
        val wasUpdate = state.installed.any { it.id == moduleId }
        val module = state.repoModules.firstOrNull { it.id == moduleId }
        val external = if (module == null) state.externalUpdates[moduleId] else null
        if (module == null && external == null) return "module not found"
        val version = if (module != null) {
            ModuleCompatibility.newestVersion(module) ?: return "no downloadable version"
        } else {
            null
        }
        val url = if (module != null) {
            version!!.zipUrl ?: return "no ZIP URL"
        } else {
            external!!.zipUrl.takeIf { it.isNotBlank() } ?: return "no ZIP URL"
        }
        if (moduleId in state.installingModules) return "already installing"
        setModuleProgress(moduleId, 0f, installing = true)
        val dl = download(url, "install_$moduleId.zip") { p -> setModuleProgress(moduleId, p, installing = true) }
        return when (dl) {
            is OpResult.Success -> {
                setModuleProgress(moduleId, 1f, installing = true)
                val zip = dl.value
                val expectedSha = version?.sha256
                val shaOk = if (expectedSha != null) {
                    withContext(Dispatchers.IO) { Hashes.matches(zip, expectedSha) }
                } else {
                    true
                }
                if (!shaOk) {
                    zip.delete()
                    setModuleProgress(moduleId, null, installing = false)
                    return "SHA-256 verification failed for $moduleId."
                }
                // Hashing and ZIP inspection can take a long time for large
                // modules; keep them off the main thread to avoid ANRs. For
                // third-party modules there is no repo metadata to check against,
                // so only the ZIP-level checks would apply; we skip them (the
                // feed is unverified anyway).
                val report = if (module != null) {
                    withContext(Dispatchers.IO) {
                        ModuleCompatibility.check(
                            module = module,
                            zipInfo = ModuleCompatibility.inspectZip(zip),
                            sdkInt = Build.VERSION.SDK_INT,
                            abis = Build.SUPPORTED_ABIS.toList(),
                            installedIds = _state.value.installed.map { it.id }.toSet(),
                            manager = _state.value.rootStatus?.manager ?: RootManager.UNKNOWN,
                            managerVersion = _state.value.rootStatus?.managerVersion,
                        )
                    }
                } else {
                    CompatibilityReport()
                }
                if (!report.ok) {
                    zip.delete()
                    setModuleProgress(moduleId, null, installing = false)
                    return report.errors.joinToString(" ")
                }
                if (report.warnings.isNotEmpty()) {
                    Log.w("ZAMR-Install", "$moduleId: ${report.warnings.joinToString(" ")}")
                }
                // After the download (progress bar), the install runs visibly in the
                // terminal screen with a live interactive shell (stdin open), so
                // modules that prompt for input during installation can be answered.
                // Verify root is actually available before handing over to the
                // interactive shell; otherwise the copy will fail with a
                // generic "Installation failed" error.
                val rootCheck = Su.exec("id", timeoutSeconds = 10)
                val rootOutput = (rootCheck as? OpResult.Success)?.output.orEmpty()
                // Accept both `uid=0(root) …` and space-separated variants.
                val rootOk = rootCheck is OpResult.Success &&
                    (rootOutput.contains("uid=0") || rootOutput.contains("uid 0") || rootOutput.contains("(root)"))

                openTerminal("Installing · $moduleId", rebootNeeded = true)
                terminalAppend(str(R.string.term_installing, moduleId))
                if (!rootOk) {
                    // Do not hard-block on a possibly misparsed pre-check; the
                    // hardened shell below prints ROOT_UID and fails loudly if
                    // root is actually unavailable.
                    Log.w("ZAMR-Install", "$moduleId: root pre-check not confirmed, continuing")
                    val detail = when (rootCheck) {
                        is OpResult.Failure ->
                            listOfNotNull(rootCheck.output?.takeIf { it.isNotBlank() }, rootCheck.message)
                                .joinToString(" | ")
                        else -> rootCheck.toString()
                    }
                    terminalAppend("ROOT_CHECK: ${detail.take(300)}")
                }
                val manager = _state.value.rootStatus?.manager ?: RootManager.UNKNOWN
                // APatch installs modules through its own CLI (`apd module install`);
                // Magisk/KernelSU pick up a ZIP copied to /data/adb/modules_update
                // on the next boot. Keep both paths working.
                val installCmd = if (manager == RootManager.APATCH) {
                    """
                    echo ROOT_UID=$(id -u)
                    if apd module install '${zip.path}'; then echo INSTALL_OK; else echo INSTALL_FAILED; exit 1; fi
                    """.trimIndent()
                } else {
                    """
                    set -e
                    echo ROOT_UID=$(id -u)
                    mkdir -p /data/adb/modules_update
                    rm -f /data/adb/modules_update/$moduleId.zip
                    cat '${zip.path}' > /data/adb/modules_update/$moduleId.zip
                    chmod 644 /data/adb/modules_update/$moduleId.zip
                    [ -f /data/adb/modules_update/$moduleId.zip ] && echo INSTALL_OK || { echo INSTALL_FAILED; exit 1; }
                    """.trimIndent()
                }
                runInteractive(installCmd) { ok ->
                    if (ok && wasUpdate) bumpUpdateCount()
                    loadInstalled()
                    setModuleProgress(moduleId, null, installing = false)
                    if (ok) {
                        terminalAppend(str(R.string.term_success_reboot))
                        terminalFinish(TerminalStatus.SUCCESS)
                    } else {
                        terminalAppend(str(R.string.term_failed))
                        terminalFinish(TerminalStatus.FAILED)
                    }
                }
                null
            }
            is OpResult.Failure -> {
                setModuleProgress(moduleId, null, installing = false)
                dl.message
            }
        }
    }

    /** Restores a module tar.gz backup into /data/adb/modules (root). */
    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            val ctx = appContext ?: return@launch
            val ok = withContext(Dispatchers.IO) {
                try {
                    val tmp = File(ctx.cacheDir, "zamr_restore.tar.gz")
                    val input = ctx.contentResolver.openInputStream(uri)
                    if (input == null) {
                        false
                    } else {
                        input.use { stream -> tmp.outputStream().use { out -> stream.copyTo(out) } }
                        val r = Su.exec("tar -xzf '${tmp.path}' -C /data/adb/modules && echo RESTORE_OK", 120)
                        val success = r is OpResult.Success && r.output?.contains("RESTORE_OK") == true
                        if (success) tmp.delete()
                        success
                    }
                } catch (_: Exception) {
                    false
                }
            }
            if (ok) {
                loadInstalled()
                _state.value = _state.value.copy(
                    rebootRequired = true,
                    snackbar = str(R.string.vm_backup_restored),
                )
            } else {
                _state.value = _state.value.copy(snackbar = str(R.string.vm_backup_restore_failed))
            }
        }
    }

    private fun refreshWidgets() {
        val ctx = appContext ?: return
        // Refreshing reads the repo index (network) — never do that on the main
        // thread, or large installs could stall the UI.
        viewModelScope.launch(Dispatchers.IO) { ZamrWidgetProvider.updateAll(ctx) }
    }

    /** progress == null removes the entry; otherwise updates it. */
    private fun setModuleProgress(moduleId: String, progress: Float?, installing: Boolean) {
        val progressMap = if (progress == null) {
            _state.value.moduleProgress - moduleId
        } else {
            _state.value.moduleProgress + (moduleId to progress)
        }
        val installingSet = if (installing) {
            _state.value.installingModules + moduleId
        } else {
            _state.value.installingModules - moduleId
        }
        _state.value = _state.value.copy(
            moduleProgress = progressMap,
            installingModules = installingSet,
        )
    }

    /** Imports a ZIP via a file URI (SAF), streamed into a terminal view. */
    fun installFromZip(uri: Uri) {
        val ctx = appContext ?: return
        openTerminal("ZIP installation", rebootNeeded = true)
        viewModelScope.launch {
            terminalAppend(str(R.string.term_copying_zip))
            val target = File(ctx.cacheDir, "import_${System.currentTimeMillis()}.zip")
            val ok = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } != null
                } catch (e: Exception) {
                    false
                }
            }
            if (!ok) {
                terminalAppend(str(R.string.term_read_zip_failed))
                terminalFinish(TerminalStatus.FAILED)
                return@launch
            }
            terminalAppend(str(R.string.term_reading_props))
            val props = ModuleService.readModulePropFromZip(target)
            val id = props["id"] ?: run {
                terminalAppend(str(R.string.term_no_module_prop))
                terminalFinish(TerminalStatus.FAILED)
                target.delete()
                return@launch
            }
            val name = props["name"] ?: id
            terminalAppend(str(R.string.term_module_id_line, name, id))
            val manager = _state.value.rootStatus?.manager ?: RootManager.UNKNOWN
            // Verification: when the imported module exists in the configured feed,
            // check its SHA-256 against the newest published version and run the
            // compatibility preflight (API, ABI, conflicts). Third-party modules
            // that are not part of the repository are accepted as-is.
            val repoModule = _state.value.repoModules.firstOrNull { it.id == id }
            if (repoModule != null) {
                val version = ModuleCompatibility.newestVersion(repoModule)
                val expectedSha = version?.sha256
                if (expectedSha != null) {
                    terminalAppend(str(R.string.term_verifying_sha))
                    val shaOk = withContext(Dispatchers.IO) { Hashes.matches(target, expectedSha) }
                    if (!shaOk) {
                        terminalAppend(str(R.string.term_sha_failed))
                        terminalFinish(TerminalStatus.FAILED)
                        target.delete()
                        return@launch
                    }
                }
                terminalAppend(str(R.string.term_verifying_compat))
                val report = withContext(Dispatchers.IO) {
                    ModuleCompatibility.check(
                        module = repoModule,
                        zipInfo = ModuleCompatibility.inspectZip(target),
                        sdkInt = Build.VERSION.SDK_INT,
                        abis = Build.SUPPORTED_ABIS.toList(),
                        installedIds = _state.value.installed.map { it.id }.toSet(),
                        manager = manager,
                        managerVersion = _state.value.rootStatus?.managerVersion,
                    )
                }
                if (!report.ok) {
                    terminalAppend(report.errors.joinToString(" "))
                    terminalFinish(TerminalStatus.FAILED)
                    target.delete()
                    return@launch
                }
                if (report.warnings.isNotEmpty()) {
                    terminalAppend("Warnings: " + report.warnings.joinToString(" "))
                }
            } else {
                terminalAppend(str(R.string.term_third_party_skip_verify))
            }
            val installCmd = if (manager == RootManager.APATCH) {
                // APatch installs modules through its own CLI; Magisk/KernelSU
                // pick up a ZIP copied to /data/adb/modules_update on boot.
                """
                if apd module install '${target.path}'; then echo INSTALL_OK; else echo INSTALL_FAILED; exit 1; fi
                """.trimIndent()
            } else {
                """
                mkdir -p /data/adb/modules_update
                rm -f /data/adb/modules_update/$id.zip
                cat '${target.path}' > /data/adb/modules_update/$id.zip
                chmod 644 /data/adb/modules_update/$id.zip
                [ -f /data/adb/modules_update/$id.zip ] && echo INSTALL_OK || { echo INSTALL_FAILED; exit 1; }
                """.trimIndent()
            }
            terminalAppend("Copying to modules directory …")
            runInteractive(installCmd) { ok ->
                target.delete()
                loadInstalled()
                if (ok) {
                    terminalAppend(str(R.string.term_success_reboot))
                    terminalFinish(TerminalStatus.SUCCESS)
                } else {
                    terminalAppend(str(R.string.term_failed))
                    terminalFinish(TerminalStatus.FAILED)
                }
            }
        }
    }

    fun uninstallModule(moduleId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = str(R.string.busy_uninstalling_module, moduleId))
            when (val r = ModuleService.uninstall(moduleId)) {
                is OpResult.Success -> {
                    loadInstalled()
                    _state.value = _state.value.copy(busy = null, snackbar = str(R.string.vm_module_uninstalled, moduleId))
                    onSuccess()
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(busy = null, snackbar = str(R.string.vm_error_prefix, r.message))
                }
            }
        }
    }

    fun setModuleEnabled(moduleId: String, enabled: Boolean) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = if (enabled) str(R.string.busy_enabling_module, moduleId) else str(R.string.busy_disabling_module, moduleId))
            when (val r = ModuleService.setEnabled(moduleId, enabled)) {
                is OpResult.Success -> {
                    loadInstalled()
                    _state.value = _state.value.copy(busy = null, snackbar = r.output ?: str(R.string.vm_ok))
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(busy = null, snackbar = str(R.string.vm_error_prefix, r.message))
                }
            }
        }
    }

    /** Enables/disables several modules in one go (batch mode). */
    fun setModulesEnabled(moduleIds: List<String>, enabled: Boolean) {
        if (moduleIds.isEmpty()) return
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = if (enabled) str(R.string.busy_enabling_modules) else str(R.string.busy_disabling_modules))
            var ok = 0
            var failed = 0
            for (id in moduleIds) {
                when (ModuleService.setEnabled(id, enabled)) {
                    is OpResult.Success -> ok++
                    is OpResult.Failure -> failed++
                }
            }
            loadInstalled()
            _state.value = _state.value.copy(
                busy = null,
                snackbar = buildString {
                    append(if (enabled) str(R.string.vm_enabled_ok, ok) else str(R.string.vm_disabled_ok, ok))
                    if (failed > 0) append(str(R.string.vm_batch_failed, failed))
                    append(str(R.string.vm_batch_dot))
                },
            )
        }
    }

    /** Uninstalls several modules in one go (batch mode). */
    fun uninstallModules(moduleIds: List<String>) {
        if (moduleIds.isEmpty()) return
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = str(R.string.busy_uninstalling_modules, moduleIds.size))
            var ok = 0
            var failed = 0
            for (id in moduleIds) {
                when (ModuleService.uninstall(id)) {
                    is OpResult.Success -> ok++
                    is OpResult.Failure -> failed++
                }
            }
            loadInstalled()
            _state.value = _state.value.copy(
                busy = null,
                snackbar = buildString {
                    append(str(R.string.vm_uninstalled_ok, ok))
                    if (failed > 0) append(str(R.string.vm_batch_failed, failed))
                    append(str(R.string.vm_batch_dot))
                    if (ok > 0) append(str(R.string.vm_batch_reboot))
                },
                rebootRequired = ok > 0 || _state.value.rebootRequired,
            )
        }
    }

    /** Safe mode: creates the `disable` flag for every installed module. */
    fun disableAllModules() {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = str(R.string.busy_disabling_all))
            val command = "for d in /data/adb/modules/*/; do " +
                "[ -d \"${'$'}d\" ] || continue; " +
                "[ -f \"${'$'}d/module.prop\" ] || continue; " +
                "touch \"${'$'}d/disable\"; done; echo done"
            when (val r = Su.exec(command, timeoutSeconds = 60)) {
                is OpResult.Success -> {
                    SafeModeGuard.activate()
                    loadInstalled()
                    _state.value = _state.value.copy(
                        busy = null,
                        snackbar = str(R.string.vm_safe_mode_on),
                        rebootRequired = true,
                        safeModeBootCount = 0,
                    )
                }
                is OpResult.Failure -> _state.value = _state.value.copy(
                    busy = null,
                    snackbar = str(R.string.vm_safe_mode_failed, r.message),
                )
            }
        }
    }

    /** Inverse of safe mode: removes the `disable` flag from every module. */
    fun restoreModules() {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = str(R.string.busy_reenabling))
            val command = "for d in /data/adb/modules/*/; do " +
                "[ -f \"${'$'}d/disable\" ] && rm -f \"${'$'}d/disable\"; done; echo done"
            when (val r = Su.exec(command, timeoutSeconds = 60)) {
                is OpResult.Success -> {
                    SafeModeGuard.deactivate()
                    loadInstalled()
                    _state.value = _state.value.copy(
                        busy = null,
                        snackbar = str(R.string.vm_reenabled),
                        rebootRequired = true,
                        safeModeBootCount = 0,
                    )
                }
                is OpResult.Failure -> _state.value = _state.value.copy(
                    busy = null,
                    snackbar = str(R.string.vm_reenable_failed, r.message),
                )
            }
        }
    }

    /** Re-reads the safe-mode boot counter for display. */
    fun refreshSafeModeStatus() {
        viewModelScope.launch {
            val active = SafeModeGuard.isActive()
            val count = if (active) SafeModeGuard.currentBootCount() else 0
            if (_state.value.safeModeBootCount != count) {
                _state.value = _state.value.copy(safeModeBootCount = count)
            }
        }
    }

    fun consumeRebootRequired() {
        if (!_state.value.rebootRequired) return
        _state.value = _state.value.copy(rebootRequired = false)
    }

    // ---- Logs viewer ----------------------------------------------------

    fun openLogs() {
        _state.value = _state.value.copy(route = Route.Logs, logContent = "")
        refreshLogList()
    }

    fun refreshLogList() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loadingLogs = true)
            val sources = ModuleLogs.list()
            _state.value = _state.value.copy(logSources = sources, loadingLogs = false)
            val current = _state.value.selectedLog
            val target = sources.firstOrNull { it.path == current?.path } ?: sources.firstOrNull()
            if (target != null) selectLog(target) else _state.value = _state.value.copy(logContent = "")
        }
    }

    fun selectLog(source: LogSource) {
        viewModelScope.launch {
            _state.value = _state.value.copy(selectedLog = source, loadingLogs = true, logContent = "")
            when (val r = ModuleLogs.read(source)) {
                is OpResult.Success -> _state.value = _state.value.copy(
                    logContent = r.value.ifBlank { "(log is empty)" },
                    loadingLogs = false,
                )
                is OpResult.Failure -> _state.value = _state.value.copy(
                    logContent = str(R.string.vm_log_read_failed, r.message),
                    loadingLogs = false,
                )
            }
        }
    }

    // ---- Backup / export ------------------------------------------------

    /** Writes a JSON list of installed modules to the user-picked document. */
    fun exportModuleList(uri: Uri) {
        val ctx = appContext ?: return
        viewModelScope.launch {
            val payload = withContext(Dispatchers.IO) {
                val array = JSONArray()
                for (m in _state.value.installed) {
                    array.put(
                        JSONObject()
                            .put("id", m.id)
                            .put("name", m.name)
                            .put("version", m.version)
                            .put("versionCode", m.versionCode)
                            .put("author", m.author)
                            .put("description", m.description)
                            .put("enabled", m.enabled)
                            .put("sizeBytes", m.sizeBytes)
                            .put("installedAt", m.installedAt),
                    )
                }
                array.toString(2)
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray())
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            _state.value = _state.value.copy(
                snackbar = if (ok) str(R.string.vm_exported) else str(R.string.vm_export_failed),
            )
        }
    }

    /** Packs `/data/adb/modules` into a tar.gz and copies it to the picked document. */
    fun backupModules(uri: Uri) {
        val ctx = appContext ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = str(R.string.busy_backup))
            val cache = File(ctx.cacheDir, "zamr-modules-backup.tar.gz")
            if (cache.exists()) cache.delete()
            val command = "cd /data/adb/modules && tar -czf '${cache.absolutePath}' ."
            val result = Su.exec(command, timeoutSeconds = 300)
            if (result is OpResult.Failure || !cache.exists()) {
                _state.value = _state.value.copy(
                    busy = null,
                    snackbar = str(R.string.vm_backup_failed, (result as? OpResult.Failure)?.message.orEmpty()),
                )
                return@launch
            }
            val bytes = cache.length()
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        cache.inputStream().use { input -> input.copyTo(out) }
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            cache.delete()
            _state.value = _state.value.copy(
                busy = null,
                snackbar = if (ok) {
                    "Backup saved (%.1f MB).".format(bytes / 1024.0 / 1024.0)
                } else {
                    "Could not write the backup file."
                },
            )
        }
    }

    /** Writes current settings to a JSON document picked by the user. */
    fun exportSettings(uri: Uri) {
        val ctx = appContext ?: return
        viewModelScope.launch {
            val payload = withContext(Dispatchers.IO) {
                val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                JSONObject()
                    .put("repoBaseUrl", prefs.getString(KEY_REPO_URL, null) ?: DEFAULT_REPO_URL)
                    .put("themeIndex", prefs.getInt(KEY_THEME, 0))
                    .put("themeMode", prefs.getString(KEY_THEME_MODE, null) ?: ThemeMode.SYSTEM.name)
                    .put("dynamicColor", prefs.getBoolean(KEY_DYNAMIC_COLOR, false))
                    .put("language", prefs.getString(KEY_LANGUAGE, null) ?: "system")
                    .put("moduleUpdateNotifications", prefs.getBoolean(KEY_MODULE_UPDATE_NOTIFICATIONS, true))
                    .put("thirdPartyUpdatesEnabled", prefs.getBoolean(KEY_THIRD_PARTY_UPDATES, false))
                    .put("updateCheckIntervalHours", prefs.getLong(KEY_UPDATE_CHECK_INTERVAL, 6L))
                    .put("wifiOnlyBackgroundChecks", prefs.getBoolean(KEY_UPDATE_WIFI_ONLY, true))
                    .put("widgetAccentBackground", prefs.getBoolean(KEY_WIDGET_ACCENT, false))
                    .put("recentModulesEnabled", prefs.getBoolean(KEY_RECENT_MODULES_ENABLED, true))
                    .toString(2)
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray())
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            _state.value = _state.value.copy(
                snackbar = if (ok) str(R.string.vm_settings_exported) else str(R.string.vm_settings_export_failed, ""),
            )
        }
    }

    /** Restores settings from a JSON document picked by the user. */
    fun importSettings(uri: Uri) {
        val ctx = appContext ?: return
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                _state.value = _state.value.copy(snackbar = str(R.string.vm_settings_import_failed, "empty"))
                return@launch
            }
            try {
                val obj = JSONObject(text)
                val editor = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                obj.optString("repoBaseUrl").takeIf { it.isNotBlank() }?.let { editor.putString(KEY_REPO_URL, it) }
                if (obj.has("themeIndex")) editor.putInt(KEY_THEME, obj.optInt("themeIndex", 0))
                obj.optString("themeMode").takeIf { it.isNotBlank() }?.let { editor.putString(KEY_THEME_MODE, it) }
                if (obj.has("dynamicColor")) editor.putBoolean(KEY_DYNAMIC_COLOR, obj.optBoolean("dynamicColor"))
                obj.optString("language").takeIf { it.isNotBlank() }?.let { editor.putString(KEY_LANGUAGE, it) }
                if (obj.has("moduleUpdateNotifications")) editor.putBoolean(KEY_MODULE_UPDATE_NOTIFICATIONS, obj.optBoolean("moduleUpdateNotifications"))
                if (obj.has("thirdPartyUpdatesEnabled")) editor.putBoolean(KEY_THIRD_PARTY_UPDATES, obj.optBoolean("thirdPartyUpdatesEnabled"))
                if (obj.has("updateCheckIntervalHours")) editor.putLong(KEY_UPDATE_CHECK_INTERVAL, obj.optLong("updateCheckIntervalHours", 6L))
                if (obj.has("wifiOnlyBackgroundChecks")) editor.putBoolean(KEY_UPDATE_WIFI_ONLY, obj.optBoolean("wifiOnlyBackgroundChecks"))
                if (obj.has("widgetAccentBackground")) editor.putBoolean(KEY_WIDGET_ACCENT, obj.optBoolean("widgetAccentBackground"))
                if (obj.has("recentModulesEnabled")) editor.putBoolean(KEY_RECENT_MODULES_ENABLED, obj.optBoolean("recentModulesEnabled"))
                editor.apply()

                val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val savedMode = prefs.getString(KEY_THEME_MODE, null)
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
                _state.value = _state.value.copy(
                    repoBaseUrl = prefs.getString(KEY_REPO_URL, null) ?: DEFAULT_REPO_URL,
                    themeIndex = prefs.getInt(KEY_THEME, 0),
                    themeMode = savedMode,
                    dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
                    language = prefs.getString(KEY_LANGUAGE, null) ?: "system",
                    moduleUpdateNotifications = prefs.getBoolean(KEY_MODULE_UPDATE_NOTIFICATIONS, true),
                    thirdPartyUpdatesEnabled = prefs.getBoolean(KEY_THIRD_PARTY_UPDATES, false),
                    updateCheckIntervalHours = prefs.getLong(KEY_UPDATE_CHECK_INTERVAL, 6L),
                    wifiOnlyBackgroundChecks = prefs.getBoolean(KEY_UPDATE_WIFI_ONLY, true),
                    widgetAccentBackground = prefs.getBoolean(KEY_WIDGET_ACCENT, false),
                    recentModulesEnabled = prefs.getBoolean(KEY_RECENT_MODULES_ENABLED, true),
                    snackbar = str(R.string.vm_settings_imported),
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(snackbar = str(R.string.vm_settings_import_failed, e.message ?: ""))
            }
        }
    }

    fun runModuleAction(moduleId: String) {
        if (moduleId in BUILTIN_WEBUI_MODULES) {
            // Built-in WebUI modules: open the built-in WebUI instead of
            // running action.sh (the manager stays reachable from inside it).
            viewModelScope.launch { doNavigate(Route.WebUi(moduleId)) }
            return
        }
        viewModelScope.launch {
            openTerminal("Running action · $moduleId")
            terminalAppend("Running $moduleId/action.sh …")
            when (val r = ModuleService.runActionStreaming(moduleId, onLine = { line -> terminalAppend(line) })) {
                is OpResult.Success -> {
                    terminalAppend("Action completed successfully.")
                    terminalFinish(TerminalStatus.SUCCESS)
                }
                is OpResult.Failure -> {
                    terminalAppend("Action failed: ${r.message}")
                    terminalFinish(TerminalStatus.FAILED)
                }
            }
        }
    }

    fun clearActionOutput() {
        _state.value = _state.value.copy(actionOutput = null)
    }

    fun consumeSnackbar() {
        _state.value = _state.value.copy(snackbar = null)
    }

    fun reboot() {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = str(R.string.busy_rebooting))
            ModuleService.reboot()
        }
    }

    /** Sets and persists the accent color theme. */
    fun setTheme(index: Int) {
        if (index < 0 || index >= THEMES.size || index == _state.value.themeIndex) return
        _state.value = _state.value.copy(themeIndex = index)
        try {
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()?.putInt(KEY_THEME, index)?.apply()
        } catch (_: Exception) {
            // Persisting is optional
        }
    }

    /** Enables/disables Material You dynamic colors and persists the choice. */
    fun setDynamicColor(enabled: Boolean) {
        if (enabled == _state.value.dynamicColor) return
        _state.value = _state.value.copy(dynamicColor = enabled)
        try {
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()?.putBoolean(KEY_DYNAMIC_COLOR, enabled)?.apply()
        } catch (_: Exception) {
            // Persisting is optional
        }
    }

    /** Sets the app language ("system" or a BCP-47 tag) and persists it. */
    fun setLanguage(code: String) {
        if (code == _state.value.language) return
        _state.value = _state.value.copy(language = code)
        try {
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()?.putString(KEY_LANGUAGE, code)?.apply()
        } catch (_: Exception) {
            // Persisting is optional
        }
    }

    /** Sets and persists the user-selected root manager ("" = auto-detect). */
    fun setRootMethod(method: String) {
        _state.value = _state.value.copy(rootMethod = method, rootSelectionDismissed = true)
        try {
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putString(KEY_ROOT_METHOD, method)
                ?.putBoolean(KEY_ROOT_SELECTION_DISMISSED, true)
                ?.apply()
        } catch (_: Exception) {
            // Persisting is optional
        }
        viewModelScope.launch { doRefresh() }
    }

    /** Dismisses the first-run root method dialog without selecting a manager. */
    fun dismissRootSelection() {
        if (_state.value.rootSelectionDismissed) return
        _state.value = _state.value.copy(rootSelectionDismissed = true)
        try {
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()?.putBoolean(KEY_ROOT_SELECTION_DISMISSED, true)?.apply()
        } catch (_: Exception) {
            // Persisting is optional
        }
    }

    /** Sets and persists the theme mode (system/dark/light/amoled). */
    fun setThemeMode(mode: ThemeMode) {
        if (mode == _state.value.themeMode) return
        _state.value = _state.value.copy(themeMode = mode)
        try {
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()?.putString(KEY_THEME_MODE, mode.name)?.apply()
        } catch (_: Exception) {
            // Persisting is optional
        }
    }

    fun setRepoBaseUrl(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            val clean = url.trimEnd('/')
            _state.value = _state.value.copy(repoBaseUrl = clean)
            try {
                appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    ?.edit()?.putString(KEY_REPO_URL, clean)?.apply()
            } catch (_: Exception) {
                // Persisting is optional
            }
            fetchRepo()
        }
    }

    // ---- In-app updater -------------------------------------------------

    /** Checks GitHub for a newer ZAMR release; [manual] shows snackbars for results. */
    fun checkAppUpdate(manual: Boolean = false) {
        if (_state.value.updateChecking) return
        _state.value = _state.value.copy(updateChecking = true)
        viewModelScope.launch {
            when (val result = AppUpdateChecker.fetchLatest()) {
                is OpResult.Success -> {
                    val release = result.value
                    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        ?.edit()
                        ?.putLong(KEY_UPDATE_CHECK_TS, System.currentTimeMillis())
                        ?.apply()
                    if (AppUpdateChecker.isNewer(release.version, BuildConfig.VERSION_NAME)) {
                        val cached = _state.value.updateDownloadedFile
                        val keepCached = cached != null && cached.exists() &&
                            _state.value.updateDownloadedVersion == release.version
                        _state.value = _state.value.copy(
                            updateChecking = false,
                            appUpdate = release,
                            updateDownloadedFile = if (keepCached) cached else null,
                            updateDownloadedSha256 = if (keepCached) _state.value.updateDownloadedSha256 else null,
                        )
                    } else {
                        _state.value = _state.value.copy(
                            updateChecking = false,
                            appUpdate = null,
                            snackbar = if (manual) {
                                "You're on the latest version (v${BuildConfig.VERSION_NAME})."
                            } else {
                                _state.value.snackbar
                            },
                        )
                    }
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(
                        updateChecking = false,
                        snackbar = if (manual) result.message else _state.value.snackbar,
                    )
                }
            }
        }
    }

    /** Hides the update dialog; a downloaded APK stays available for later install. */
    fun dismissAppUpdate() {
        if (_state.value.appUpdate == null) return
        _state.value = _state.value.copy(appUpdate = null)
    }

    /** Downloads the update APK into the cache directory, reporting progress. */
    fun downloadAppUpdate() {
        val release = _state.value.appUpdate ?: return
        if (_state.value.updateDownloading) return
        val ctx = appContext ?: return
        _state.value = _state.value.copy(updateDownloading = true, updateProgress = 0f)
        viewModelScope.launch {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
            // Drop stale downloads so the cache does not grow unboundedly.
            runCatching {
                dir.listFiles()?.filter { it.isFile && it.name.endsWith(".apk") }?.forEach { it.delete() }
            }
            val target = File(dir, "zamrm-${release.version}.apk")
            val result = withContext(Dispatchers.IO) {
                downloadApk(release.apkUrl, target) { progress ->
                    _state.value = _state.value.copy(updateProgress = progress)
                }
            }
            when (result) {
                is OpResult.Success -> {
                    val apk = result.value
                    val hashOk = release.sha256 == null ||
                        withContext(Dispatchers.IO) { Hashes.matches(apk, release.sha256) }
                    val signerOk = hashOk &&
                        withContext(Dispatchers.IO) { ApkVerifier.hasSameSigner(ctx, apk.path) }
                    if (!hashOk || !signerOk) {
                        apk.delete()
                        _state.value = _state.value.copy(
                            updateDownloading = false,
                            updateProgress = 0f,
                            updateDownloadedFile = null,
                            updateDownloadedSha256 = null,
                            snackbar = if (!hashOk) {
                                "Update APK failed SHA-256 verification."
                            } else {
                                "Update APK is not signed by the installed ZAMR build."
                            },
                        )
                    } else {
                        _state.value = _state.value.copy(
                            updateDownloading = false,
                            updateProgress = 1f,
                            updateDownloadedFile = apk,
                            updateDownloadedVersion = release.version,
                            updateDownloadedSha256 = Hashes.sha256(apk),
                        )
                    }
                }
                is OpResult.Failure -> _state.value = _state.value.copy(
                    updateDownloading = false,
                    updateProgress = 0f,
                    snackbar = result.message,
                )
            }
        }
    }

    /** Launches the system package installer for the downloaded update. */
    fun installAppUpdate() {
        val ctx = appContext ?: return
        val file = _state.value.updateDownloadedFile?.takeIf { it.exists() } ?: return
        // Re-check the cached APK: guards against tampering and truncated files.
        val expectedSha = _state.value.updateDownloadedSha256
        val verifyOk = runBlocking(Dispatchers.IO) {
            val shaOk = expectedSha == null || Hashes.matches(file, expectedSha)
            shaOk && ApkVerifier.hasSameSigner(ctx, file.path)
        }
        if (!verifyOk) {
            file.delete()
            _state.value = _state.value.copy(
                updateDownloadedFile = null,
                updateDownloadedSha256 = null,
                snackbar = str(R.string.vm_update_verify_failed),
            )
            return
        }
        try {
            if (!ctx.packageManager.canRequestPackageInstalls()) {
                ctx.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${ctx.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                _state.value = _state.value.copy(
                    snackbar = str(R.string.vm_allow_unknown),
                )
                return
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            // Remember the release info for the post-update "What's new" dialog.
            _state.value.appUpdate?.let { rel ->
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(KEY_PENDING_CHANGELOG_VERSION, rel.version)
                    .putString(KEY_PENDING_CHANGELOG_NOTES, rel.notes)
                    .apply()
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(intent)
        } catch (e: Exception) {
            _state.value = _state.value.copy(snackbar = str(R.string.vm_installer_open_failed, e.message))
        }
    }

    private fun maybeAutoCheckUpdate() {
        val ctx = appContext ?: return
        val last = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_UPDATE_CHECK_TS, 0L)
        if (System.currentTimeMillis() - last < AUTO_UPDATE_CHECK_INTERVAL_MS) return
        checkAppUpdate(manual = false)
    }

    private fun downloadApk(url: String, target: File, onProgress: (Float) -> Unit): OpResult<File> {
        val tmp = File(target.parentFile, target.name + ".part")
        var offset = if (tmp.exists()) tmp.length() else 0L
        var attempt = 0
        while (true) {
            if (attempt >= 3) return OpResult.Failure("Download failed (HTTP 416)")
            attempt++
            var conn: HttpURLConnection? = null
            val result = try {
                conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 20000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                if (offset > 0) conn.setRequestProperty("Range", "bytes=$offset-")
                val code = conn.responseCode
                when {
                    code == 416 -> {
                        offset = 0
                        tmp.delete()
                        null // retry without a range
                    }
                    code == 206 -> {
                        downloadApkStream(conn, tmp, offset, onProgress)
                        finishApk(tmp, target)
                    }
                    code in 200..299 -> {
                        if (tmp.exists()) tmp.delete()
                        offset = 0
                        downloadApkStream(conn, tmp, 0L, onProgress)
                        finishApk(tmp, target)
                    }
                    else -> OpResult.Failure("Download failed (HTTP $code)")
                }
            } catch (e: Exception) {
                OpResult.Failure("Download failed: ${e.message}")
            } finally {
                conn?.disconnect()
            }
            if (result != null) return result
        }
    }

    private fun downloadApkStream(conn: HttpURLConnection, tmp: File, offset: Long, onProgress: (Float) -> Unit) {
        val total = if (conn.responseCode == 206) {
            DownloadRanges.totalFromContentRange(conn.getHeaderField("Content-Range")) ?: -1L
        } else {
            conn.contentLengthLong
        }
        conn.inputStream.use { input ->
            FileOutputStream(tmp, offset > 0).use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = offset
                var lastProgress = -1f
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    done += read
                    if (total > 0) {
                        val progress = (done.toFloat() / total).coerceIn(0f, 1f)
                        if (progress - lastProgress >= 0.01f || progress >= 1f) {
                            lastProgress = progress
                            onProgress(progress)
                        }
                    }
                }
            }
        }
    }

    private fun finishApk(tmp: File, target: File): OpResult<File> {
        if (target.exists()) target.delete()
        if (tmp.renameTo(target)) return OpResult.Success(target)
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
        return OpResult.Success(target)
    }

    /** Loads a remote text resource (e.g. a module README) as UTF-8. */
    suspend fun loadReadme(url: String): String? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
            if (conn.responseCode !in 200..299 || !CertPinner.verify(conn)) {
                conn.disconnect()
                return@withContext null
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            text.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun download(
        url: String,
        fileName: String,
        onProgress: ((Float) -> Unit)? = null,
    ): OpResult<File> = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext OpResult.Failure("no context")
        val file = File(ctx.cacheDir, fileName)
        var offset = if (file.exists()) file.length() else 0L
        var attempt = 0
        var result: OpResult<File> = OpResult.Failure("HTTP 416")
        while (true) {
            if (attempt >= 3) break
            attempt++
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 20000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                if (offset > 0) conn.setRequestProperty("Range", "bytes=$offset-")
                val code = conn.responseCode
                when {
                    code == 416 -> {
                        // Stored range is no longer valid: restart from scratch.
                        offset = 0
                        file.delete()
                        continue
                    }
                    code == 206 -> Unit // partial content, append to existing file
                    code in 200..299 -> offset = 0 // full response replaces the partial file
                    else -> {
                        result = OpResult.Failure("HTTP $code")
                        break
                    }
                }
                if (!CertPinner.verify(conn)) {
                    result = OpResult.Failure("Certificate verification failed.")
                    break
                }
                val total = if (code == 206) {
                    DownloadRanges.totalFromContentRange(conn.getHeaderField("Content-Range")) ?: -1L
                } else {
                    conn.contentLengthLong
                }
                conn.inputStream.use { input ->
                    FileOutputStream(file, offset > 0).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = offset
                        var lastProgress = -1f
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (onProgress != null && total > 0) {
                                val progress = (done.toFloat() / total).coerceIn(0f, 1f)
                                if (progress - lastProgress >= 0.01f || progress >= 1f) {
                                    lastProgress = progress
                                    onProgress(progress)
                                }
                            }
                        }
                    }
                }
                result = OpResult.Success(file)
                break
            } catch (e: Exception) {
                result = OpResult.Failure(e.message ?: "Download error")
                break
            } finally {
                conn.disconnect()
            }
        }
        result
    }

    
    private fun str(@androidx.annotation.StringRes res: Int, vararg args: Any?): String =
        appContext?.getString(res, *args) ?: ""

    private fun repoCacheFile(): File? = appContext?.let { File(it.cacheDir, "repo_index.json") }

    private fun openTerminal(title: String, rebootNeeded: Boolean = false) {
        _state.value = _state.value.copy(
            route = Route.Terminal(title),
            terminalTitle = title,
            terminalLines = emptyList(),
            terminalStatus = TerminalStatus.RUNNING,
            terminalRebootNeeded = rebootNeeded,
            terminalInteractive = false,
        )
    }

    private fun terminalAppend(line: String) {
        _state.value = _state.value.copy(
            terminalLines = TerminalLog.append(_state.value.terminalLines, line),
        )
    }

    private fun terminalFinish(status: TerminalStatus) {
        _state.value = _state.value.copy(terminalStatus = status)
    }

    private var activeSession: InteractiveSession? = null

    /** Sends one line to the active interactive install shell (if any). */
    fun terminalSend(input: String) {
        val text = input.trimEnd()
        if (text.isEmpty()) return
        activeSession?.let { session ->
            if (session.isAlive) {
                terminalAppend("> $text")
                session.write(text)
            }
        }
    }

    /**
     * Runs [command] in an interactive root shell streaming its output into the
     * terminal; [onExit] is called with true when the process exited with code 0.
     */
    private suspend fun runInteractive(command: String, onExit: suspend (Boolean) -> Unit) {
        val session = InteractiveSession.launch(command)
        if (session == null) {
            terminalAppend(str(R.string.term_session_failed))
            terminalFinish(TerminalStatus.FAILED)
            _state.value = _state.value.copy(terminalInteractive = false)
            onExit(false)
            return
        }
        activeSession = session
        _state.value = _state.value.copy(terminalInteractive = true)
        val exit = InteractiveSession.streamLines(session) { line -> terminalAppend(line) }
        activeSession = null
        _state.value = _state.value.copy(terminalInteractive = false)
        onExit(exit == 0)
    }

    companion object {
        private const val DEFAULT_REPO_URL = "https://zelect0r.github.io/zamr"
        private const val PREFS_NAME = "zamr_prefs"
        private const val KEY_REPO_URL = "repo_base_url"
        private const val KEY_THEME = "theme_index"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ROOT_METHOD = "root_method"
        private const val KEY_ROOT_SELECTION_DISMISSED = "root_selection_dismissed"
        private const val KEY_UPDATE_CHECK_TS = "update_check_ts"
        private const val KEY_UPDATE_CHECK_INTERVAL = "update_check_interval"
        private const val KEY_UPDATE_WIFI_ONLY = "update_wifi_only"
        private const val KEY_MODULE_UPDATE_NOTIFICATIONS = "module_update_notifications"
        private const val KEY_THIRD_PARTY_UPDATES = "third_party_updates"
        private const val KEY_MODULE_UPDATE_COUNT = "module_update_count"
        private const val KEY_WIDGET_ACCENT = "widget_accent_background"
        private const val KEY_RECENT_MODULES = "recent_modules"
        private const val KEY_RECENT_MODULES_ENABLED = "recent_modules_enabled"
        private const val MAX_RECENT_MODULES = 10
        private const val KEY_KNOWN_VERSION = "known_version"
        private const val KEY_PENDING_CHANGELOG_VERSION = "pending_changelog_version"
        private const val KEY_PENDING_CHANGELOG_NOTES = "pending_changelog_notes"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_LANGUAGE = "language"
        private const val AUTO_UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    }
}
