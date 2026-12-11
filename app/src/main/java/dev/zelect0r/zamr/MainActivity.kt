package dev.zelect0r.zamr
import dev.zelect0r.zamr.R
import androidx.compose.ui.res.stringResource

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import dev.zelect0r.zamr.ui.AppUpdateDialog
import dev.zelect0r.zamr.ui.MainTabs
import dev.zelect0r.zamr.ui.MainTab
import dev.zelect0r.zamr.ui.MainViewModel
import dev.zelect0r.zamr.ui.ModuleDetailScreen
import dev.zelect0r.zamr.ui.InstallZipScreen
import dev.zelect0r.zamr.ui.LogsScreen
import dev.zelect0r.zamr.ui.Route
import dev.zelect0r.zamr.ui.TerminalScreen
import dev.zelect0r.zamr.ui.WebUiScreen
import dev.zelect0r.zamr.ui.ZamrTheme
import dev.zelect0r.zamr.data.UpdateWorker
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        val lang = newBase.getSharedPreferences("zamr_prefs", Context.MODE_PRIVATE)
            .getString("language", "system") ?: "system"
        if (lang != "system") {
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(Locale.forLanguageTag(lang))
            super.attachBaseContext(newBase.createConfigurationContext(config))
        } else {
            super.attachBaseContext(newBase)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        vm.attach(this)
        when (intent?.getStringExtra("open_tab")) {
            "repo" -> vm.selectTab(MainTab.REPO)
            "installed" -> vm.selectTab(MainTab.INSTALLED)
            "updates" -> vm.selectTab(MainTab.UPDATES)
        }
        // Deep links: zamr://module/<id> opens the module detail screen.
        intent?.data?.let { data ->
            if (data.scheme == "zamr" && data.host == "module") {
                data.pathSegments.firstOrNull()?.let(vm::openDeepLink)
            }
        }
        if (intent?.getBooleanExtra(UpdateWorker.EXTRA_AUTO_UPDATE_ALL, false) == true) {
            vm.autoUpdateAll()
        }
        UpdateWorker.ensureChannel(this, description = getString(R.string.notify_channel_desc))
        UpdateWorker.ensureChannel(this, UpdateWorker.MODULE_CHANNEL_ID, "Module updates", getString(R.string.notify_module_channel_desc))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        setContent {
            val state by vm.state.collectAsState()
            ZamrTheme(
                themeMode = state.themeMode,
                themeIndex = state.themeIndex,
                dynamicColor = state.dynamicColor,
            ) {
                val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
                }
                AppRoot(vm)
            }
        }
    }
}

@Composable
private fun AppRoot(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val repoListState = rememberLazyListState()
    val installedListState = rememberLazyListState()
    val updatesListState = rememberLazyListState()

    LaunchedEffect(state.snackbar) {
        state.snackbar?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeSnackbar()
        }
    }

    val activity = LocalContext.current as? Activity
    var lastBackPress by remember { mutableStateOf(0L) }

    if (state.route is Route.Tabs) {
        BackHandler {
            val now = SystemClock.elapsedRealtime()
            if (now - lastBackPress < 2000) {
                activity?.finish()
            } else {
                lastBackPress = now
                Toast.makeText(activity, activity?.getString(R.string.common_press_back_twice) ?: "Press back again to exit", Toast.LENGTH_SHORT).show()
            }
        }
    } else {
        BackHandler { vm.navigateBack() }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        when (val route = state.route) {
            is Route.Tabs -> MainTabs(
                vm = vm,
                repoListState = repoListState,
                installedListState = installedListState,
                updatesListState = updatesListState,
                onOpenDetail = { vm.navigate(Route.Detail(it)) },
                onOpenWebUi = { vm.navigate(Route.WebUi(it)) },
                onOpenZipImport = { vm.navigate(Route.ZipImport) },
            )
            is Route.Detail -> ModuleDetailScreen(
                vm = vm,
                moduleId = route.moduleId,
                onBack = { vm.navigateBack() },
                onOpenWebUi = { vm.navigate(Route.WebUi(it)) },
            )
            is Route.WebUi -> WebUiScreen(
                vm = vm,
                moduleId = route.moduleId,
                onBack = { vm.navigateBack() },
            )
            is Route.ZipImport -> InstallZipScreen(
                vm = vm,
                onBack = { vm.navigateBack() },
            )
            is Route.Logs -> LogsScreen(
                vm = vm,
                onBack = { vm.navigateBack() },
            )
            is Route.Terminal -> TerminalScreen(
                vm = vm,
                title = route.title,
                onBack = { vm.navigateBack() },
            )
        }
    }

    // In-app update: offer download + install when a newer release was found.
    state.appUpdate?.let { update ->
        AppUpdateDialog(
            update = update,
            downloading = state.updateDownloading,
            progress = state.updateProgress,
            ready = state.updateDownloadedFile != null,
            onDownload = { vm.downloadAppUpdate() },
            onInstall = { vm.installAppUpdate() },
            onDismiss = { vm.dismissAppUpdate() },
        )
    }

    // A module was installed/uninstalled/disabled: offer an immediate reboot.
    if (state.rebootRequired) {
        AlertDialog(
            onDismissRequest = { vm.consumeRebootRequired() },
            title = { Text(stringResource(R.string.common_reboot_question)) },
            text = { Text(stringResource(R.string.dialog_reboot_changes_text)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.consumeRebootRequired()
                    vm.reboot()
                }) { Text(stringResource(R.string.common_reboot)) }
            },
            dismissButton = {
                TextButton(onClick = { vm.consumeRebootRequired() }) { Text(stringResource(R.string.common_later)) }
            },
        )
    }

    // Compatibility preflight produced warnings: confirm before installing.
    state.pendingInstall?.let { pending ->
        AlertDialog(
            onDismissRequest = { vm.dismissPendingInstall() },
            title = { Text(stringResource(R.string.dialog_install_question, pending.moduleName)) },
            text = {
                Column {
                    Text(stringResource(R.string.dialog_compat_checks))
                    Spacer(Modifier.height(8.dp))
                    pending.warnings.forEach { warning ->
                        Text(
                            "• $warning",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmPendingInstall() }) { Text(stringResource(R.string.dialog_install_anyway)) }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissPendingInstall() }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    // Show output of module actions
    state.actionOutput?.let { output ->
        AlertDialog(
            onDismissRequest = { vm.clearActionOutput() },
            title = { Text(stringResource(R.string.dialog_action_output)) },
            text = {
                Text(
                    output,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.clearActionOutput() }) { Text(stringResource(R.string.common_close)) }
            },
        )
    }

    // Post-update "What's new" dialog
    if (state.whatsNewVersion.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { vm.dismissWhatsNew() },
            title = { Text(stringResource(R.string.whatsnew_title, state.whatsNewVersion)) },
            text = {
                Text(state.whatsNewNotes)
            },
            confirmButton = {
                TextButton(onClick = { vm.dismissWhatsNew() }) { Text(stringResource(R.string.whatsnew_gotit)) }
            },
        )
    }

    // First-run: ask the user to link the root manager (like MMRL)
    if (state.rootMethod.isEmpty() && !state.rootSelectionDismissed) {
        AlertDialog(
            onDismissRequest = { vm.dismissRootSelection() },
            title = { Text(stringResource(R.string.welcome_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.welcome_root_method_text),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    val rootOptions = listOf(
                        "" to stringResource(R.string.root_auto),
                        "magisk" to stringResource(R.string.root_magisk),
                        "kernelsu" to stringResource(R.string.root_kernelsu),
                        "apatch" to stringResource(R.string.root_apatch),
                    )
                    rootOptions.forEach { (value, label) ->
                        TextButton(
                            onClick = { vm.setRootMethod(value) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { vm.dismissRootSelection() }) { Text(stringResource(R.string.welcome_skip)) }
            },
        )
    }
}
