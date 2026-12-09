package dev.zelect0r.zamr.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zelect0r.zamr.data.InstalledModule
import dev.zelect0r.zamr.data.InstalledModules
import dev.zelect0r.zamr.data.ModuleService
import dev.zelect0r.zamr.data.OpResult
import dev.zelect0r.zamr.data.RepoApi
import dev.zelect0r.zamr.data.RepoModule
import dev.zelect0r.zamr.data.RootEnv
import dev.zelect0r.zamr.data.RootStatus
import dev.zelect0r.zamr.data.WebUiServer
import kotlinx.coroutines.Dispatchers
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
}

/** Kombinierte Sicht für die UI: Repo-Modul + Installationsstatus. */
data class ModuleRow(
    val repo: RepoModule?,
    val installed: InstalledModule?,
) {
    val id: String get() = repo?.id ?: installed!!.id
    val name: String get() = repo?.name ?: installed!!.name
    val author: String get() = repo?.author ?: installed!!.author
    val description: String get() = repo?.description ?: installed!!.description
    val isInstalled: Boolean get() = installed != null
    val isEnabled: Boolean get() = installed?.enabled ?: true
    val hasWebUi: Boolean get() = installed?.hasWebUi ?: (repo?.features?.webroot == true)
    val hasAction: Boolean get() = installed?.hasAction ?: (repo?.features?.action == true)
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
) {
    val rows: List<ModuleRow>
        get() {
            val byId = installed.associateBy { it.id }
            val rows = repoModules.map { ModuleRow(it, byId[it.id]) }.toMutableList()
            val knownIds = repoModules.mapTo(HashSet()) { it.id }
            for (m in installed) {
                if (m.id !in knownIds) rows += ModuleRow(null, m)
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
        }
    }

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loadingRepo = true)
            val root = RootEnv.detect()
            _state.value = _state.value.copy(rootStatus = root)
            loadInstalled()
            fetchRepo()
            _state.value = _state.value.copy(loadingRepo = false)
        }
    }

    private suspend fun loadInstalled() {
        val installed = InstalledModules.list()
        _state.value = _state.value.copy(installed = installed)
    }

    private suspend fun fetchRepo() {
        when (val r = RepoApi.fetchIndex(_state.value.repoBaseUrl)) {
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
        val current = _state.value.route
        if (route == current) return
        if (route is Route.WebUi) {
            val installed = _state.value.installed.firstOrNull { it.id == route.moduleId }
            if (installed?.hasWebUi == true) {
                val webroot = File("/data/adb/modules/${route.moduleId}/webroot")
                webUiServer.register(route.moduleId, webroot)
                if (!webUiServer.ensureStarted()) {
                    _state.value = _state.value.copy(snackbar = "WebUI-Server konnte nicht gestartet werden")
                    return
                }
            }
        }
        if (current is Route.WebUi) {
            webUiServer.unregister(current.moduleId)
        }
        _state.value = _state.value.copy(route = route)
    }

    fun webUiUrl(moduleId: String): String? {
        val installed = _state.value.installed.firstOrNull { it.id == moduleId } ?: return null
        if (!installed.hasWebUi) return null
        if (!webUiServer.ensureStarted()) return null
        return "http://127.0.0.1:${webUiServer.listeningPort}/$moduleId/index.html"
    }

    /** Installiert (oder aktualisiert) ein Repo-Modul: Download + modules_update. */
    fun installModule(moduleId: String) {
        val module = _state.value.repoModules.firstOrNull { it.id == moduleId } ?: return
        val version = module.versions.firstOrNull() ?: run {
            _state.value = _state.value.copy(snackbar = "Kein Download für ${module.name} verfügbar")
            return
        }
        val url = version.zipUrl ?: run {
            _state.value = _state.value.copy(snackbar = "Keine ZIP-URL für ${module.name}")
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = "Lade ${module.name} …")
            when (val dl = download(url, "install_$moduleId.zip")) {
                is OpResult.Success -> {
                    _state.value = _state.value.copy(busy = "Installiere ${module.name} …")
                    when (val inst = ModuleService.installZipToModulesUpdate(dl.value, moduleId)) {
                        is OpResult.Success -> {
                            loadInstalled()
                            _state.value = _state.value.copy(
                                busy = null,
                                snackbar = "${module.name} installiert – Neustart erforderlich",
                            )
                        }
                        is OpResult.Failure -> {
                            _state.value = _state.value.copy(busy = null, snackbar = "Installation fehlgeschlagen: ${inst.message}")
                        }
                    }
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(busy = null, snackbar = "Download fehlgeschlagen: ${dl.message}")
                }
            }
        }
    }

    /** Importiert ein ZIP per Datei-URI (SAF). */
    fun installFromZip(uri: Uri) {
        val ctx = appContext ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = "Kopiere ZIP-Datei …")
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
                _state.value = _state.value.copy(busy = null, snackbar = "ZIP konnte nicht gelesen werden")
                return@launch
            }
            val props = ModuleService.readModulePropFromZip(target)
            val id = props["id"] ?: run {
                _state.value = _state.value.copy(busy = null, snackbar = "Keine gültige module.prop im ZIP")
                target.delete()
                return@launch
            }
            _state.value = _state.value.copy(busy = "Installiere $id …")
            when (val inst = ModuleService.installZipToModulesUpdate(target, id)) {
                is OpResult.Success -> {
                    loadInstalled()
                    _state.value = _state.value.copy(
                        busy = null,
                        snackbar = "$id installiert – Neustart erforderlich",
                    )
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(busy = null, snackbar = "Installation fehlgeschlagen: ${inst.message}")
                }
            }
        }
    }

    fun uninstallModule(moduleId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = "Deinstalliere $moduleId …")
            when (val r = ModuleService.uninstall(moduleId)) {
                is OpResult.Success -> {
                    loadInstalled()
                    _state.value = _state.value.copy(busy = null, snackbar = "$moduleId deinstalliert")
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(busy = null, snackbar = "Fehler: ${r.message}")
                }
            }
        }
    }

    fun setModuleEnabled(moduleId: String, enabled: Boolean) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = if (enabled) "Aktiviere $moduleId …" else "Deaktiviere $moduleId …")
            when (val r = ModuleService.setEnabled(moduleId, enabled)) {
                is OpResult.Success -> {
                    loadInstalled()
                    _state.value = _state.value.copy(busy = null, snackbar = r.output ?: "OK")
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(busy = null, snackbar = "Fehler: ${r.message}")
                }
            }
        }
    }

    fun runModuleAction(moduleId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = "Führe Aktion aus …")
            when (val r = ModuleService.runAction(moduleId)) {
                is OpResult.Success -> {
                    _state.value = _state.value.copy(
                        busy = null,
                        actionOutput = r.value.ifEmpty { "(keine Ausgabe)" },
                    )
                }
                is OpResult.Failure -> {
                    _state.value = _state.value.copy(
                        busy = null,
                        actionOutput = "Fehler: ${r.message}\n\n${r.output ?: ""}",
                    )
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
            _state.value = _state.value.copy(busy = "Starte neu …")
            ModuleService.reboot()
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
                // Persistieren ist optional
            }
            fetchRepo()
        }
    }

    private suspend fun download(url: String, fileName: String): OpResult<File> = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext OpResult.Failure("kein Context")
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
            OpResult.Failure(e.message ?: "Download-Fehler")
        }
    }

    companion object {
        private const val DEFAULT_REPO_URL = "https://zelect0r.github.io/zamr"
        private const val PREFS_NAME = "zamr_prefs"
        private const val KEY_REPO_URL = "repo_base_url"
    }
}
