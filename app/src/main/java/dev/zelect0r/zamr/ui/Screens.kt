package dev.zelect0r.zamr.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.zelect0r.zamr.data.RootManager

enum class MainTab(val label: String) {
    REPO("Repo"),
    INSTALLED("Installed"),
    UPDATES("Updates"),
    SETTINGS("Settings"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainTabs(
    vm: MainViewModel,
    repoListState: LazyListState,
    installedListState: LazyListState,
    updatesListState: LazyListState,
    onOpenDetail: (String) -> Unit,
    onOpenWebUi: (String) -> Unit,
    onOpenZipImport: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val tab = state.selectedTab
    var repoSearch by remember { mutableStateOf("") }
    var repoSearching by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val pagerState = rememberPagerState(initialPage = state.selectedTab.ordinal, pageCount = { MainTab.entries.size })
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != state.selectedTab.ordinal) {
            vm.selectTab(MainTab.entries[pagerState.currentPage])
        }
    }

    LaunchedEffect(repoListState) {
        snapshotFlow { repoListState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                repoSearching = false
                repoSearch = ""
            }
        }
    }
    LaunchedEffect(installedListState) {
        snapshotFlow { installedListState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                repoSearching = false
                repoSearch = ""
            }
        }
    }
    LaunchedEffect(updatesListState) {
        snapshotFlow { updatesListState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                repoSearching = false
                repoSearch = ""
            }
        }
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().height(64.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "ZAMR · Module Manager",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (tab == MainTab.REPO || tab == MainTab.INSTALLED) {
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { repoSearching = !repoSearching; if (!repoSearching) repoSearch = "" }, modifier = Modifier.size(40.dp).offset(y = 4.dp)) {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                }
                if (tab == MainTab.REPO) {
                    IconButton(onClick = onOpenZipImport, modifier = Modifier.size(40.dp).offset(y = 4.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "Install ZIP")
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { scope.launch { pagerState.animateScrollToPage(t.ordinal) } },
                        icon = {
                            Icon(
                                imageVector = when (t) {
                                    MainTab.REPO -> Icons.Default.Download
                                    MainTab.INSTALLED -> Icons.Default.FolderOpen
                                    MainTab.UPDATES -> Icons.Default.SystemUpdate
                                    MainTab.SETTINGS -> Icons.Default.Settings
                                },
                                contentDescription = t.label,
                            )
                        },
                        label = { Text(when (t) {
                            MainTab.REPO -> "Repo"
                            MainTab.INSTALLED -> "Installed"
                            MainTab.UPDATES -> "Updates"
                            MainTab.SETTINGS -> "Settings"
                        }) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.busy != null) {
                CircularProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    strokeWidth = 3.dp,
                )
            }
            if ((tab == MainTab.REPO || tab == MainTab.INSTALLED) && repoSearching) {
                // Request focus only once the field is actually composed; the
                // keyboard then opens reliably. The search closes via the
                // scroll listeners or the X icon, not on focus loss.
                LaunchedEffect(Unit) {
                    searchFocusRequester.requestFocus()
                    delay(100)
                    searchFocusRequester.requestFocus()
                }
                OutlinedTextField(
                    value = repoSearch,
                    onValueChange = { repoSearch = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .focusRequester(searchFocusRequester),
                    placeholder = { Text("Search…") },
                    singleLine = true,
                    trailingIcon = {
                        if (repoSearch.isNotEmpty()) {
                            IconButton(onClick = { repoSearch = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                )
            }
            // Compute the merged module rows once per state change; the search
            // filter and per-tab slices reuse the cached list instead of
            // rebuilding the O(n·m) pairing on every recomposition.
            val rows = remember(state) { state.rows }
            val repoRows = remember(rows, repoSearch) {
                val filtered = if (repoSearch.isBlank()) rows else rows.filter { r ->
                    val q = repoSearch.trim().lowercase()
                    r.name.lowercase().contains(q) || r.description.lowercase().contains(q) ||
                        r.author.lowercase().contains(q) || r.id.lowercase().contains(q)
                }
                // Installed modules first, then the remaining ones — each group alphabetical.
                filtered.sortedWith(compareBy<ModuleRow> { !it.isInstalled }.thenBy { it.name.lowercase() })
            }
            val installedRows = remember(repoRows) { repoRows.filter { it.isInstalled } }
            val updatesRows = remember(rows) { rows.filter { it.updateAvailable } }
            HorizontalPager(state = pagerState) { page ->
                val tab = MainTab.entries[page]
                when (tab) {
                    MainTab.REPO -> RepoList(
                        vm = vm,
                        rows = repoRows,
                        listState = repoListState,
                        onOpenDetail = onOpenDetail,
                        onInstall = vm::installModule,
                        onRefresh = { vm.refreshAndNotify() },
                    )
                    MainTab.INSTALLED -> InstalledList(
                        vm = vm,
                        rows = installedRows,
                        listState = installedListState,
                        isRefreshing = state.loadingRepo,
                        onOpenDetail = onOpenDetail,
                        onOpenWebUi = onOpenWebUi,
                        onRefresh = { vm.refreshAndNotify() },
                    )
                    MainTab.UPDATES -> UpdatesList(
                        rows = updatesRows,
                        listState = updatesListState,
                        isRefreshing = state.loadingRepo,
                        onRefresh = { vm.refreshAndNotify() },
                        onOpenDetail = onOpenDetail,
                        onInstall = vm::installModule,
                    )
                    MainTab.SETTINGS -> SettingsScreen(vm)
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun UpdatesList(
    rows: List<ModuleRow>,
    listState: LazyListState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onInstall: (String) -> Unit,
) {
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            if (isRefreshing || pullState.distanceFraction > 0.001f) {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isRefreshing,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        },
    ) {
        if (rows.isEmpty()) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val viewportHeight = maxHeight
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    item {
                        Box(Modifier.fillMaxWidth().height(viewportHeight), contentAlignment = Alignment.Center) {
                            if (isRefreshing) {
                                CircularProgressIndicator()
                            } else {
                                Text("You are up to date.\nNo module updates available.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(rows, key = { it.id }) { row ->
                        ModuleCard(
                            row = row,
                            onClick = { onOpenDetail(row.id) },
                            primaryAction = {
                                Button(onClick = { onInstall(row.id) }, modifier = Modifier.weight(1f).height(40.dp)) {
                                    Icon(Icons.Default.Update, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Update", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                        )
                    }
                }
                FadingAccentScrollbar(listState, Modifier.align(Alignment.CenterEnd))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
private fun RepoList(
    vm: MainViewModel,
    rows: List<ModuleRow>,
    listState: LazyListState,
    onOpenDetail: (String) -> Unit,
    onInstall: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = state.loadingRepo,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            if (state.loadingRepo || pullState.distanceFraction > 0.001f) {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = state.loadingRepo,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            if (state.loadingRepo && rows.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (rows.isEmpty()) {
                EmptyState("No modules loaded.\nCheck the repo URL in Settings.")
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("%s modules in repo".replace("%s", rows.size.toString()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } }
        items(rows, key = { it.id }) { row ->
            ModuleCard(
                row = row,
                onClick = { onOpenDetail(row.id) },
                primaryAction = {
                    when {
                        !row.isInstalled -> Button(onClick = { onInstall(row.id) }, modifier = Modifier.weight(1f).height(40.dp)) {
                            Icon(Icons.Default.Download, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Install", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        row.updateAvailable -> Button(onClick = { onInstall(row.id) }, modifier = Modifier.weight(1f).height(40.dp)) {
                            Icon(Icons.Default.Update, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Update", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        else -> OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { onOpenDetail(row.id) }, modifier = Modifier.weight(1f).height(40.dp)) {
                            Text("Installed", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
            )
        }
        }
        FadingAccentScrollbar(listState, Modifier.align(Alignment.CenterEnd))
        }
        }
        if (state.loadingRepo) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(64.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 5.dp,
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun InstalledList(
    vm: MainViewModel,
    rows: List<ModuleRow>,
    listState: LazyListState,
    isRefreshing: Boolean,
    onOpenDetail: (String) -> Unit,
    onOpenWebUi: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    if (rows.isEmpty()) {
        EmptyState("No modules installed.")
        return
    }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.installFromZip(uri)
    }
    var reinstallTarget by remember { mutableStateOf<ModuleRow?>(null) }
    var disableTarget by remember { mutableStateOf<ModuleRow?>(null) }
    var uninstallTarget by remember { mutableStateOf<ModuleRow?>(null) }
    var askRebootAfterUninstall by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            if (isRefreshing || pullState.distanceFraction > 0.001f) {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isRefreshing,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(rows, key = { it.id }) { row ->
                ModuleCard(
                    row = row,
                    onClick = { onOpenDetail(row.id) },
                    primaryAction = {
                        if (row.hasWebUi) {
                            OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { onOpenWebUi(row.deviceId) }, modifier = Modifier.weight(1f).height(40.dp)) {
                                Icon(Icons.Default.Web, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("WebUI", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (row.hasAction) {
                            OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.runModuleAction(row.deviceId) }, modifier = Modifier.weight(1f).height(40.dp)) {
                                Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Action", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            
                            onClick = { reinstallTarget = row },
                            modifier = Modifier.weight(1f).height(40.dp),
                        ) {
                            Icon(Icons.Default.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Re-install", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (row.isEnabled) {
                            OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { disableTarget = row }, modifier = Modifier.weight(1f).height(40.dp)) {
                                Icon(Icons.Default.PowerOff, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Disable", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            Button(onClick = { vm.setModuleEnabled(row.deviceId, true) }, modifier = Modifier.weight(1f).height(40.dp)) {
                                Text("Enable")
                            }
                        }
                        OutlinedButton(
                            onClick = { uninstallTarget = row },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
                            border = BorderStroke(0.dp, Color.Transparent),
                            modifier = Modifier.weight(1f).height(40.dp),
                        ) {
                            Icon(Icons.Default.Delete, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Uninstall", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                )
            }
            }
            FadingAccentScrollbar(listState, Modifier.align(Alignment.CenterEnd))
        }
        if (isRefreshing) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(64.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 5.dp,
                )
            }
        }
    }

    reinstallTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { reinstallTarget = null },
            title = { Text("Re-install?" + " ${row.name}?") },
            text = {
                Text(
                    if (row.repo != null) "Download and re-install the latest version?" + " ${row.name}?"
                    else "Choose a ZIP file to re-install." + " ${row.name}.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    reinstallTarget = null
                    if (row.repo != null) {
                        vm.installModule(row.id)
                    } else {
                        zipLauncher.launch(
                            arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
                        )
                    }
                }) { Text("Re-install") }
            },
            dismissButton = { TextButton(onClick = { reinstallTarget = null }) { Text("Cancel") } },
        )
    }

    disableTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { disableTarget = null },
            title = { Text("Disable?" + " ${row.name}?") },
            text = { Text("The module stays disabled until it is enabled again.") },
            confirmButton = {
                TextButton(onClick = {
                    disableTarget = null
                    vm.setModuleEnabled(row.deviceId, false)
                }) { Text("Disable") }
            },
            dismissButton = { TextButton(onClick = { disableTarget = null }) { Text("Cancel") } },
        )
    }

    uninstallTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { uninstallTarget = null },
            title = { Text("Uninstall?" + " ${row.name}?") },
            text = { Text("The module will be removed from the device.") },
            confirmButton = {
                TextButton(onClick = {
                    uninstallTarget = null
                    vm.uninstallModule(row.deviceId) { askRebootAfterUninstall = true }
                }) { Text("Uninstall") }
            },
            dismissButton = { TextButton(onClick = { uninstallTarget = null }) { Text("Cancel") } },
        )
    }

    if (askRebootAfterUninstall) {
        AlertDialog(
            onDismissRequest = { askRebootAfterUninstall = false },
            title = { Text("Reboot now?") },
            text = { Text("A reboot is required. Reboot now?") },
            confirmButton = {
                TextButton(onClick = {
                    askRebootAfterUninstall = false
                    vm.reboot()
                }) { Text("Reboot") }
            },
            dismissButton = { TextButton(onClick = { askRebootAfterUninstall = false }) { Text("Later") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModuleCard(row: ModuleRow, onClick: () -> Unit, primaryAction: @Composable RowScope.() -> Unit, secondaryAction: (@Composable () -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            if (row.isInstalled) {
                StatusChip(if (row.isEnabled) "active" else "disabled", enabled = row.isEnabled)
            }
            if (row.updateAvailable) {
                Spacer(Modifier.width(6.dp))
                StatusChip("Update", enabled = true)
            }
        }
        if (row.author.isNotBlank()) {
            Text(row.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            row.description.ifEmpty { "No description." },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (row.isInstalled) {
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    append("Installed: ").append(row.installedVersion)
                    if (row.latestVersion.isNotBlank() && !row.updateAvailable) append(" · up to date")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            primaryAction()
        }
        if (secondaryAction != null) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                secondaryAction()
            }
        }
    }
}

@Composable
fun StatusChip(text: String, enabled: Boolean) {
    val color = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text,
        modifier = Modifier
            .background(color.copy(alpha = 0.18f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun EmptyState(message: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
