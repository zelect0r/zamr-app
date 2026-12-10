package dev.zelect0r.zamr.ui

import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zelect0r.zamr.BuildConfig
import dev.zelect0r.zamr.data.AppRelease
import dev.zelect0r.zamr.data.AppUpdateChecker
import dev.zelect0r.zamr.data.InstalledModule
import dev.zelect0r.zamr.data.InstalledModules
import dev.zelect0r.zamr.data.ModuleService
import dev.zelect0r.zamr.data.OpResult
import dev.zelect0r.zamr.data.RepoApi
import dev.zelect0r.zamr.data.RepoModule
import dev.zelect0r.zamr.data.RootEnv
import dev.zelect0r.zamr.data.RootManager
import dev.zelect0r.zamr.data.RootStatus
import dev.zelect0r.zamr.data.Su
import dev.zelect0r.zamr.data.WebUiServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface Route {
    data object Tabs : Route
    data class Detail(val moduleId: String) : Route
    data class WebUi(val moduleId: String) : Route
    data object ZipImport : Route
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
private fun normalizeModuleName(s: String): String =
    s.filter { it.isLetterOrDigit() }.lowercase()

/** Combined view for the UI: repo module + installation status. */
data class ModuleRow(
    val repo: RepoModule?,
    val installed: InstalledModule?,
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
    val latestVersion: String get() = repo?.versions?.firstOrNull()?.version ?: ""
    val latestVersionCode: Int get() = repo?.versions?.firstOrNull()?.versionCode ?: 0
    val updateAvailable: Boolean
        get() = isInstalled && repo != null && latestVersionCode > 0 && (installed?.versionCode ?: 0) < latestVersionCode
}

data class UiState(
    val rootStatus: RootStatus? = null,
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
    val selectedTab: MainTab = MainTab.REPO,
    val webUiUrl: String? = null,
    // In-app updater
    val updateChecking: Boolean = false,
    val appUpdate: AppRelease? = null,
    val updateDownloading: Boolean = false,
    val updateProgress: Float = 0f,
    val updateDownloadedFile: File? = null,
    val updateDownloadedVersion: String = "",
) {
    val rows: List<ModuleRow>
        get() {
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
            for (m in installed) {
                if (m.id in usedInstalledIds) continue
                val byName = repoModules.filter {
                    it.id !in usedRepoIds &&
                        normalizeModuleName(it.name ?: "") == normalizeModuleName(m.name)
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
                if (m.id !in usedInstalledIds) rows += ModuleRow(null, m)
            }
            return rows.sortedBy { it.name.lowercase() }
        }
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
        }
        maybeAutoCheckUpdate()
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
                "Everything is up to date"
            } else {
                "$updates update(s) available"
            }
            appContext?.let { Toast.makeText(it, message, Toast.LENGTH_SHORT).show() }
        }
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
                RepoApi.fetchIndex(_state.value.repoBaseUrl)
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
            when (repoResult) {
                is OpResult.Success -> {
                    _state.value = _state.value.copy(
                        repoModules = repoResult.value.modules.sortedBy { (it.name ?: it.id).lowercase() },
                    )
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(snackbar = repoResult.message)
                }
            }
                _state.value = _state.value.copy(loadingRepo = false)
            }
        } finally {
            // Never leave the refresh flag set, even if an operation throws.
            _state.value = _state.value.copy(loadingRepo = false)
        }
    }

    private suspend fun loadInstalled() {
        val installed = withContext(Dispatchers.IO) { InstalledModules.list() }
        _state.value = _state.value.copy(installed = installed)
    }

    private suspend fun fetchRepo() {
        val r = withContext(Dispatchers.IO) { RepoApi.fetchIndex(_state.value.repoBaseUrl) }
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
        if (route is Route.WebUi) {
            val installed = _state.value.installed.firstOrNull { it.id == route.moduleId }
            val repo = _state.value.repoModules.firstOrNull { it.id == route.moduleId }
            val isBuiltIn = (installed?.id ?: route.moduleId) in BUILTIN_WEBUI_MODULES
            val hasWebUi = installed?.hasWebUi == true || isBuiltIn
            if (!hasWebUi) {
                _state.value = _state.value.copy(snackbar = "This module has no WebUI.")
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
                    snackbar = "No WebUI files installed.",
                )
                return
            }
            // Register under both the device folder id and the repo id, so the
            // URL works regardless which id a screen passes in.
            webUiServer.register(deviceId, root)
            if (repo != null && repo.id != deviceId) webUiServer.register(repo.id, root)
            if (!webUiServer.ensureStarted()) {
                _state.value = _state.value.copy(snackbar = "Could not start WebUI server.")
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
                _state.value = _state.value.copy(snackbar = "No WebUI files installed." + ": " + res.message)
                null
            }
        }
    }

    /** Installs (or updates) a repo module: download + modules_update, streamed into a terminal view. */
    fun installModule(moduleId: String) {
        val module = _state.value.repoModules.firstOrNull { it.id == moduleId } ?: return
        val version = module.versions.firstOrNull() ?: run {
            openTerminal("Installing ${module.name}", rebootNeeded = true)
            terminalAppend("No downloadable version available for ${module.name}.")
            terminalFinish(TerminalStatus.FAILED)
            return
        }
        val url = version.zipUrl ?: run {
            openTerminal("Installing ${module.name}", rebootNeeded = true)
            terminalAppend("No ZIP URL available for ${module.name}.")
            terminalFinish(TerminalStatus.FAILED)
            return
        }
        openTerminal("Installing ${module.name}", rebootNeeded = true)
        viewModelScope.launch {
            terminalAppend("Module: ${module.name}")
            terminalAppend("Version: ${version.version}")
            terminalAppend("Source: $url")
            terminalAppend("Downloading …")
            when (val dl = download(url, "install_$moduleId.zip")) {
                is OpResult.Success -> {
                    terminalAppend("Download complete (${dl.value.length() / 1024} KB).")
                    terminalAppend("Copying to /data/adb/modules_update/$moduleId.zip …")
                    when (val inst = ModuleService.installZipToModulesUpdate(dl.value, moduleId)) {
                        is OpResult.Success -> {
                            loadInstalled()
                            terminalAppend("Installation successful.")
                            terminalAppend("A reboot is required for the module to take effect.")
                            terminalFinish(TerminalStatus.SUCCESS)
                        }
                        is OpResult.Failure -> {
                            terminalAppend("Installation failed: ${inst.message}")
                            terminalFinish(TerminalStatus.FAILED)
                        }
                    }
                }
                is OpResult.Failure -> {
                    terminalAppend("Download failed: ${dl.message}")
                    terminalFinish(TerminalStatus.FAILED)
                }
            }
        }
    }

    /** Imports a ZIP via a file URI (SAF), streamed into a terminal view. */
    fun installFromZip(uri: Uri) {
        val ctx = appContext ?: return
        openTerminal("ZIP installation", rebootNeeded = true)
        viewModelScope.launch {
            terminalAppend("Copying ZIP file …")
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
                terminalAppend("Could not read the ZIP file.")
                terminalFinish(TerminalStatus.FAILED)
                return@launch
            }
            terminalAppend("Reading module.prop from ZIP …")
            val props = ModuleService.readModulePropFromZip(target)
            val id = props["id"] ?: run {
                terminalAppend("No valid module.prop found in the ZIP.")
                terminalFinish(TerminalStatus.FAILED)
                target.delete()
                return@launch
            }
            val name = props["name"] ?: id
            terminalAppend("Module: $name (id: $id)")
            terminalAppend("Copying to /data/adb/modules_update/$id.zip …")
            when (val inst = ModuleService.installZipToModulesUpdate(target, id)) {
                is OpResult.Success -> {
                    loadInstalled()
                    terminalAppend("Installation successful.")
                    terminalAppend("A reboot is required for the module to take effect.")
                    terminalFinish(TerminalStatus.SUCCESS)
                }
                is OpResult.Failure -> {
                    terminalAppend("Installation failed: ${inst.message}")
                    terminalFinish(TerminalStatus.FAILED)
                }
            }
        }
    }

    fun uninstallModule(moduleId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = "Uninstalling $moduleId …")
            when (val r = ModuleService.uninstall(moduleId)) {
                is OpResult.Success -> {
                    loadInstalled()
                    _state.value = _state.value.copy(busy = null, snackbar = "Module uninstalled" + " ($moduleId)")
                    onSuccess()
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(busy = null, snackbar = "Error" + ": " + r.message)
                }
            }
        }
    }

    fun setModuleEnabled(moduleId: String, enabled: Boolean) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = if (enabled) "Enabling $moduleId …" else "Disabling $moduleId …")
            when (val r = ModuleService.setEnabled(moduleId, enabled)) {
                is OpResult.Success -> {
                    loadInstalled()
                    _state.value = _state.value.copy(busy = null, snackbar = r.output ?: "OK")
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(busy = null, snackbar = "Error" + ": " + r.message)
                }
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
            _state.value = _state.value.copy(busy = "Rebooting …")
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
            val target = File(dir, "zamr-app-${release.version}.apk")
            val result = withContext(Dispatchers.IO) {
                downloadApk(release.apkUrl, target) { progress ->
                    _state.value = _state.value.copy(updateProgress = progress)
                }
            }
            when (result) {
                is OpResult.Success -> _state.value = _state.value.copy(
                    updateDownloading = false,
                    updateProgress = 1f,
                    updateDownloadedFile = result.value,
                    updateDownloadedVersion = release.version,
                )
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
        try {
            if (!ctx.packageManager.canRequestPackageInstalls()) {
                ctx.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${ctx.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                _state.value = _state.value.copy(
                    snackbar = "Allow ZAMR to install unknown apps, then tap Install again.",
                )
                return
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(intent)
        } catch (e: Exception) {
            _state.value = _state.value.copy(snackbar = "Could not open installer: ${e.message}")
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
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 20000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "ZAMR-App")
            val code = conn.responseCode
            if (code !in 200..299) return OpResult.Failure("Download failed (HTTP $code)")
            val total = conn.contentLengthLong
            val tmp = File(target.parentFile, target.name + ".part")
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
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
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            OpResult.Success(target)
        } catch (e: Exception) {
            OpResult.Failure("Download failed: ${e.message}")
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun download(url: String, fileName: String): OpResult<File> = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext OpResult.Failure("no context")
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 20000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = true
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext OpResult.Failure("HTTP $code")
            }
            val file = File(ctx.cacheDir, fileName)
            conn.inputStream.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
            conn.disconnect()
            OpResult.Success(file)
        } catch (e: Exception) {
            OpResult.Failure(e.message ?: "Download error")
        }
    }

    private fun openTerminal(title: String, rebootNeeded: Boolean = false) {
        _state.value = _state.value.copy(
            route = Route.Terminal(title),
            terminalTitle = title,
            terminalLines = emptyList(),
            terminalStatus = TerminalStatus.RUNNING,
            terminalRebootNeeded = rebootNeeded,
        )
    }

    private fun terminalAppend(line: String) {
        _state.value = _state.value.copy(terminalLines = _state.value.terminalLines + line)
    }

    private fun terminalFinish(status: TerminalStatus) {
        _state.value = _state.value.copy(terminalStatus = status)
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
        private const val AUTO_UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    }
}
