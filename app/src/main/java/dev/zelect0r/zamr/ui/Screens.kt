package dev.zelect0r.zamr.ui
import dev.zelect0r.zamr.R
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.zelect0r.zamr.data.RootManager
import dev.zelect0r.zamr.data.ModuleCompatibility
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MainTab(@StringRes val label: Int) {
    HOME(R.string.tab_home),
    REPO(R.string.tab_repo),
    INSTALLED(R.string.tab_installed),
    UPDATES(R.string.tab_updates),
    SETTINGS(R.string.tab_settings),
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
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBatchUninstall by remember { mutableStateOf(false) }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var sortMode by remember { mutableStateOf(RepoSort.INSTALLED_FIRST) }
    var sortMenu by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val pagerState = rememberPagerState(initialPage = state.selectedTab.ordinal, pageCount = { MainTab.entries.size })
    val scope = rememberCoroutineScope()

    val rows = remember(state.repoModules, state.installed) { state.rows }
    val allCategories by remember(rows) {
        derivedStateOf { rows.flatMap { it.categories }.distinct().sorted() }
    }
    val repoRows by remember(rows) {
        derivedStateOf {
            val q = repoSearch.trim().lowercase()
            val filtered = rows.filter { r ->
                (q.isBlank() || r.name.lowercase().contains(q) || r.description.lowercase().contains(q) ||
                    r.author.lowercase().contains(q) || r.id.lowercase().contains(q)) &&
                    (categoryFilter == null || r.categories.contains(categoryFilter))
            }
            when (sortMode) {
                RepoSort.INSTALLED_FIRST -> filtered.sortedWith(
                    compareBy<ModuleRow>(::installedFirstGroup).thenBy { it.name.lowercase() },
                )
                RepoSort.NAME -> filtered.sortedBy { it.name.lowercase() }
                RepoSort.RECENT -> filtered.sortedByDescending {
                    it.repo?.let(ModuleCompatibility::newestVersion)?.timestamp ?: it.repo?.added ?: 0.0
                }
                RepoSort.SIZE -> filtered.sortedByDescending { it.repoSizeBytes }
            }
        }
    }
    val installedRows by remember(repoRows) {
        derivedStateOf { repoRows.filter { it.isInstalled } }
    }
    val updatesRows by remember(rows) {
        derivedStateOf { rows.filter { it.updateAvailable } }
    }
    val selectableRows by remember(tab) {
        derivedStateOf {
            when (tab) {
                MainTab.REPO -> repoRows.filter { it.repo != null }
                MainTab.INSTALLED -> installedRows
                else -> emptyList()
            }
        }
    }

    fun exitSelection() {
        selecting = false
        selectedIds = emptySet()
    }

    fun toggleSelection(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != state.selectedTab.ordinal) {
            vm.selectTab(MainTab.entries[pagerState.currentPage])
        }
        selecting = false
        selectedIds = emptySet()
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
                modifier = Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = 4.dp),
                horizontalArrangement = if (selecting) Arrangement.Start else Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selecting) {
                    IconButton(onClick = { exitSelection() }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.repo_exit_selection))
                    }
                    Text(
                        stringResource(R.string.repo_selected_count, selectedIds.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    val allSelected = selectableRows.isNotEmpty() && selectableRows.all { it.id in selectedIds }
                    TextButton(onClick = {
                        selectedIds = if (allSelected) emptySet() else selectableRows.map { it.id }.toSet()
                    }) { Text(if (allSelected) stringResource(R.string.repo_select_none) else stringResource(R.string.repo_select_all)) }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.app_title_line1),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(R.string.app_title_line2),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (tab == MainTab.REPO || tab == MainTab.INSTALLED) {
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = { repoSearching = !repoSearching; if (!repoSearching) repoSearch = "" }, modifier = Modifier.size(40.dp).offset(y = 4.dp)) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.common_search))
                        }
                    }
                    if (tab == MainTab.REPO) {
                        IconButton(onClick = onOpenZipImport, modifier = Modifier.size(40.dp).offset(y = 4.dp)) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.repo_install_zip_cd))
                        }
                        IconButton(onClick = { selecting = true }, modifier = Modifier.size(40.dp).offset(y = 4.dp)) {
                            Icon(Icons.Default.Checklist, contentDescription = stringResource(R.string.repo_select_modules_cd))
                        }
                    }
                    if (tab == MainTab.INSTALLED) {
                        IconButton(onClick = { selecting = true }, modifier = Modifier.size(40.dp).offset(y = 4.dp)) {
                            Icon(Icons.Default.Checklist, contentDescription = stringResource(R.string.repo_select_modules_cd))
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (selecting) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (tab) {
                            MainTab.REPO -> {
                                val ids = selectableRows.filter { it.id in selectedIds }.map { it.id }
                                val anyUpdate = selectableRows.any { it.id in selectedIds && it.updateAvailable }
                                Button(
                                    onClick = { exitSelection(); vm.installModules(ids) },
                                    enabled = ids.isNotEmpty(),
                                    modifier = Modifier.weight(1f),
                                ) { Text(if (anyUpdate) stringResource(R.string.common_update) else stringResource(R.string.common_install), maxLines = 1) }
                            }
                            MainTab.INSTALLED -> {
                                val ids = selectableRows.filter { it.id in selectedIds }.map { it.deviceId }
                                OutlinedButton(
                                    onClick = { exitSelection(); vm.setModulesEnabled(ids, true) },
                                    enabled = ids.isNotEmpty(),
                                    modifier = Modifier.weight(1f),
                                ) { Text(stringResource(R.string.common_enable), maxLines = 1) }
                                OutlinedButton(
                                    onClick = { exitSelection(); vm.setModulesEnabled(ids, false) },
                                    enabled = ids.isNotEmpty(),
                                    modifier = Modifier.weight(1f),
                                ) { Text(stringResource(R.string.common_disable), maxLines = 1) }
                                Button(
                                    onClick = { confirmBatchUninstall = true },
                                    enabled = ids.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StrongErrorRed,
                                        contentColor = Color.White,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) { Text(stringResource(R.string.common_uninstall), maxLines = 1) }
                            }
                            else -> {}
                        }
                    }
                }
            } else {
                NavigationBar {
                    MainTab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { scope.launch { pagerState.animateScrollToPage(t.ordinal) } },
                            icon = {
                                Icon(
                                    imageVector = when (t) {
                                        MainTab.HOME -> Icons.Default.Home
                                        MainTab.REPO -> Icons.Default.Download
                                        MainTab.INSTALLED -> Icons.Default.FolderOpen
                                        MainTab.UPDATES -> Icons.Default.SystemUpdate
                                        MainTab.SETTINGS -> Icons.Default.Settings
                                    },
                                    contentDescription = stringResource(t.label),
                                )
                            },
                            label = { Text(when (t) {
                                MainTab.HOME -> stringResource(R.string.tab_home)
                                MainTab.REPO -> stringResource(R.string.tab_repo)
                                MainTab.INSTALLED -> stringResource(R.string.tab_installed)
                                MainTab.UPDATES -> stringResource(R.string.tab_updates)
                                MainTab.SETTINGS -> stringResource(R.string.tab_settings)
                            }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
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
                    placeholder = { Text(stringResource(R.string.repo_search_placeholder)) },
                    singleLine = true,
                    trailingIcon = {
                        if (repoSearch.isNotEmpty()) {
                            IconButton(onClick = { repoSearch = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.repo_clear_search_cd))
                            }
                        }
                    },
                )
            }
            if (tab == MainTab.REPO) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            FilterChip(
                                selected = categoryFilter == null,
                                onClick = { categoryFilter = null },
                                label = { Text(stringResource(R.string.repo_category_all)) },
                            )
                        }
                        items(allCategories, key = { it }) { category ->
                            FilterChip(
                                selected = categoryFilter == category,
                                onClick = {
                                    categoryFilter = if (categoryFilter == category) null else category
                                },
                                label = { Text(category) },
                            )
                        }
                    }
                    Box {
                        TextButton(onClick = { sortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(sortMode.label), maxLines = 1)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            RepoSort.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(mode.label)) },
                                    onClick = { sortMode = mode; sortMenu = false },
                                )
                            }
                        }
                    }
                }
            }
            if (tab == MainTab.REPO && state.recentModulesEnabled && state.recentModules.isNotEmpty()) {
                val recentRows = state.recentModules.mapNotNull { id -> repoRows.firstOrNull { it.id == id } }
                if (recentRows.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.repo_recent_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recentRows, key = { it.id }) { row ->
                                FilterChip(
                                    selected = false,
                                    onClick = { vm.navigate(Route.Detail(row.id)) },
                                    label = { Text(row.name) },
                                )
                            }
                        }
                    }
                }
            }
            HorizontalPager(state = pagerState) { page ->
                val pageTab = MainTab.entries[page]
                when (pageTab) {
                    MainTab.HOME -> HomeScreen(info = state.homeInfo)
                    MainTab.REPO -> RepoList(
                        vm = vm,
                        rows = repoRows,
                        listState = repoListState,
                        selectionMode = selecting,
                        selectedIds = selectedIds,
                        onToggleSelection = ::toggleSelection,
                        onStartSelection = { id -> selecting = true; selectedIds = setOf(id) },
                        repoFromCache = state.repoFromCache,
                        repoCacheTimestamp = state.repoCacheTimestamp,
                        onOpenDetail = onOpenDetail,
                        onInstall = vm::installModule,
                        onRefresh = { vm.refreshAndNotify() },
                    )
                    MainTab.INSTALLED -> InstalledList(
                        vm = vm,
                        rows = installedRows,
                        listState = installedListState,
                        isRefreshing = state.loadingRepo,
                        selectionMode = selecting,
                        selectedIds = selectedIds,
                        onToggleSelection = ::toggleSelection,
                        onStartSelection = { id -> selecting = true; selectedIds = setOf(id) },
                        moduleProgress = state.moduleProgress,
                        installingModules = state.installingModules,
                        safeModeActive = state.installed.isNotEmpty() && state.installed.all { !it.enabled },
                        onOpenDetail = onOpenDetail,
                        onOpenWebUi = onOpenWebUi,
                        onRefresh = { vm.refreshAndNotify() },
                    )
                    MainTab.UPDATES -> UpdatesList(
                        rows = updatesRows,
                        listState = updatesListState,
                        isRefreshing = state.loadingRepo,
                        moduleProgress = state.moduleProgress,
                        installingModules = state.installingModules,
                        onRefresh = { vm.refreshAndNotify() },
                        onOpenDetail = onOpenDetail,
                        onInstall = vm::installModule,
                        onUpdateAll = { vm.installModules(updatesRows.map { it.id }) },
                    )
                    MainTab.SETTINGS -> SettingsScreen(vm)
                }
            }
        }
    }

    if (confirmBatchUninstall) {
        val targets = installedRows.filter { it.id in selectedIds }
        AlertDialog(
            onDismissRequest = { confirmBatchUninstall = false },
            title = { Text(stringResource(R.string.batch_uninstall_question, targets.size)) },
            text = { Text(stringResource(R.string.batch_uninstall_text, targets.joinToString(", ") { it.name })) },
            confirmButton = {
                TextButton(onClick = {
                    confirmBatchUninstall = false
                    val ids = targets.map { it.deviceId }
                    exitSelection()
                    vm.uninstallModules(ids)
                }) { Text(stringResource(R.string.common_uninstall)) }
            },
            dismissButton = { TextButton(onClick = { confirmBatchUninstall = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

enum class RepoSort(@StringRes val label: Int) {
    INSTALLED_FIRST(R.string.repo_sort_installed_first),
    NAME(R.string.repo_sort_name),
    RECENT(R.string.repo_sort_recent),
    SIZE(R.string.repo_sort_size),
}

/**
 * Group rank for the "Installed first" sorting: installed repo modules (0),
 * then third-party-only modules (1), then everything else (2).
 */
internal fun installedFirstGroup(row: ModuleRow): Int = when {
    row.isInstalled && row.repo != null -> 0
    row.isInstalled -> 1
    else -> 2
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun UpdatesList(
    rows: List<ModuleRow>,
    listState: LazyListState,
    isRefreshing: Boolean,
    moduleProgress: Map<String, Float>,
    installingModules: Set<String>,
    onRefresh: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onInstall: (String) -> Unit,
    onUpdateAll: () -> Unit,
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
                                Text(stringResource(R.string.updates_up_to_date), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Button(
                            onClick = onUpdateAll,
                            enabled = installingModules.isEmpty(),
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                        ) {
                            Icon(Icons.Default.Update, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.updates_update_all_count, rows.size))
                        }
                        if (installingModules.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Column(Modifier.fillMaxWidth()) {
                                val overall = installingModules.mapNotNull { moduleProgress[it] }.average().toFloat()
                                LinearProgressIndicator(
                                    progress = { overall },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.detail_installing_percent, (overall * 100).toInt()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    items(rows, key = { it.id }) { row ->
                        ModuleCard(
                            row = row,
                            onClick = { onOpenDetail(row.id) },
                            progress = if (row.id in installingModules) moduleProgress[row.id] ?: 0f else null,
                            primaryAction = {
                                Button(onClick = { onInstall(row.id) }, modifier = Modifier.weight(1f).height(40.dp)) {
                                    Icon(Icons.Default.Update, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.common_update), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    onStartSelection: (String) -> Unit,
    repoFromCache: Boolean,
    repoCacheTimestamp: Long,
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
                EmptyState(stringResource(R.string.repo_no_modules_loaded))
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.repo_modules_count, rows.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (repoFromCache) {
                    Spacer(Modifier.width(8.dp))
                    StatusChip(stringResource(R.string.repo_offline_cache), enabled = false)
                    if (repoCacheTimestamp > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text("· ${formatShortDate(repoCacheTimestamp)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } }
        items(rows, key = { it.id }) { row ->
            ModuleCard(
                row = row,
                selectionMode = selectionMode,
                selected = row.id in selectedIds,
                borderWidth = when {
                    row.isInstalled && row.repo != null -> 2.dp
                    row.isInstalled -> 1.dp
                    else -> 0.dp
                },
                onClick = { if (selectionMode) onToggleSelection(row.id) else onOpenDetail(row.id) },
                onLongClick = if (selectionMode) null else ({ onStartSelection(row.id) }),
                progress = if (row.id in state.installingModules) state.moduleProgress[row.id] ?: 0f else null,
                primaryAction = {
                    when {
                        !row.isInstalled -> Button(onClick = { onInstall(row.id) }, modifier = Modifier.weight(1f).height(40.dp)) {
                            Icon(Icons.Default.Download, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.common_install), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        row.updateAvailable -> Button(onClick = { onInstall(row.id) }, modifier = Modifier.weight(1f).height(40.dp)) {
                            Icon(Icons.Default.Update, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.common_update), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        else -> OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { onOpenDetail(row.id) }, modifier = Modifier.weight(1f).height(40.dp)) {
                            Text(stringResource(R.string.installed_chip), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    onStartSelection: (String) -> Unit,
    moduleProgress: Map<String, Float>,
    installingModules: Set<String>,
    safeModeActive: Boolean,
    onOpenDetail: (String) -> Unit,
    onOpenWebUi: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    if (rows.isEmpty()) {
        EmptyState(stringResource(R.string.installed_empty))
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
            if (safeModeActive) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.installed_safe_mode_banner),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { vm.restoreModules() }) {
                                Text(stringResource(R.string.installed_reenable_all), color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }
            items(rows, key = { it.id }) { row ->
                ModuleCard(
                    row = row,
                    selectionMode = selectionMode,
                    selected = row.id in selectedIds,
                    borderWidth = if (row.repo != null) 2.dp else 1.dp,
                    onClick = { if (selectionMode) onToggleSelection(row.id) else onOpenDetail(row.id) },
                    onLongClick = if (selectionMode) null else ({ onStartSelection(row.id) }),
                    progress = if (row.id in installingModules) moduleProgress[row.id] ?: 0f else null,
                    primaryAction = {
                        if (row.hasWebUi) {
                            OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { onOpenWebUi(row.deviceId) }, modifier = Modifier.weight(1f).height(40.dp)) {
                                Icon(Icons.Default.Web, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.detail_open_webui), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (row.hasAction) {
                            OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.runModuleAction(row.deviceId) }, modifier = Modifier.weight(1f).height(40.dp)) {
                                Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.detail_run_action), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            
                            onClick = { reinstallTarget = row },
                            modifier = Modifier.weight(1f).height(40.dp),
                        ) {
                            Icon(Icons.Default.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.common_reinstall), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (row.isEnabled) {
                            OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { disableTarget = row }, modifier = Modifier.weight(1f).height(40.dp)) {
                                Icon(Icons.Default.PowerOff, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.common_disable), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            Button(onClick = { vm.setModuleEnabled(row.deviceId, true) }, modifier = Modifier.weight(1f).height(40.dp)) {
                                Text(stringResource(R.string.common_enable))
                            }
                        }
                        OutlinedButton(
                            onClick = { uninstallTarget = row },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = StrongErrorRed, contentColor = Color.White),
                            border = BorderStroke(0.dp, Color.Transparent),
                            modifier = Modifier.weight(1f).height(40.dp),
                        ) {
                            Icon(Icons.Default.Delete, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.common_uninstall), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            title = { Text(stringResource(R.string.dialog_reinstall_question, row.name)) },
            text = {
                Text(
                    if (row.repo != null) stringResource(R.string.dialog_reinstall_download, row.name)
                    else stringResource(R.string.dialog_reinstall_choose, row.name),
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
                }) { Text(stringResource(R.string.common_reinstall)) }
            },
            dismissButton = { TextButton(onClick = { reinstallTarget = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    disableTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { disableTarget = null },
            title = { Text(stringResource(R.string.dialog_disable_question, row.name)) },
            text = { Text(stringResource(R.string.dialog_disable_text)) },
            confirmButton = {
                TextButton(onClick = {
                    disableTarget = null
                    vm.setModuleEnabled(row.deviceId, false)
                }) { Text(stringResource(R.string.common_disable)) }
            },
            dismissButton = { TextButton(onClick = { disableTarget = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    uninstallTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { uninstallTarget = null },
            title = { Text(stringResource(R.string.dialog_uninstall_question, row.name)) },
            text = { Text(stringResource(R.string.dialog_uninstall_text)) },
            confirmButton = {
                TextButton(onClick = {
                    uninstallTarget = null
                    vm.uninstallModule(row.deviceId) { askRebootAfterUninstall = true }
                }) { Text(stringResource(R.string.common_uninstall)) }
            },
            dismissButton = { TextButton(onClick = { uninstallTarget = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (askRebootAfterUninstall) {
        AlertDialog(
            onDismissRequest = { askRebootAfterUninstall = false },
            title = { Text(stringResource(R.string.common_reboot_question)) },
            text = { Text(stringResource(R.string.common_reboot_text)) },
            confirmButton = {
                TextButton(onClick = {
                    askRebootAfterUninstall = false
                    vm.reboot()
                }) { Text(stringResource(R.string.common_reboot)) }
            },
            dismissButton = { TextButton(onClick = { askRebootAfterUninstall = false }) { Text(stringResource(R.string.common_later)) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ModuleCard(
    row: ModuleRow,
    onClick: () -> Unit,
    primaryAction: @Composable RowScope.() -> Unit,
    secondaryAction: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    progress: Float? = null,
    borderWidth: Dp = 0.dp,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(
                if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                RoundedCornerShape(14.dp),
            )
            .border(
                width = borderWidth,
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(14.dp),
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { role = Role.Button }
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = null)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                row.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            if (row.isInstalled) {
                StatusChip(if (row.isEnabled) stringResource(R.string.status_active) else stringResource(R.string.status_disabled), enabled = row.isEnabled)
                if (row.repo == null || row.installed?.foreign == true) {
                    Spacer(Modifier.width(6.dp))
                    StatusChip(stringResource(R.string.status_third_party), enabled = false)
                }
            }
            if (row.updateAvailable) {
                Spacer(Modifier.width(6.dp))
                StatusChip(stringResource(R.string.updates_status_update), enabled = true)
            }
        }
        if (row.author.isNotBlank()) {
            Text(row.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            row.description.ifEmpty { stringResource(R.string.common_no_description) },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (row.isInstalled) {
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    append(stringResource(R.string.detail_installed_label)).append(": ").append(row.installedVersion)
                    if (row.installedSizeBytes > 0) append(" · ").append(formatSize(row.installedSizeBytes))
                    if (row.installedAt > 0) append(" · ").append(formatShortDate(row.installedAt))
                    if (row.latestVersion.isNotBlank() && !row.updateAvailable) append(" · up to date")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (progress != null) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            progress.coerceIn(0f, 1f),
                            0f..1f,
                        )
                    },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
            )
        }
        if (!selectionMode) {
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
}

internal fun formatSize(bytes: Long): String =
    if (bytes >= 1024L * 1024L) "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else "%d KB".format(bytes / 1024L)

internal fun formatShortDate(epochMillis: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(epochMillis))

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
