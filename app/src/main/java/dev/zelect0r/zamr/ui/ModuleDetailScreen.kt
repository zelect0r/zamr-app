package dev.zelect0r.zamr.ui
import dev.zelect0r.zamr.R
import dev.zelect0r.zamr.data.CertPinner
import dev.zelect0r.zamr.data.ModuleCompatibility
import androidx.compose.ui.res.stringResource

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModuleDetailScreen(vm: MainViewModel, moduleId: String, onBack: () -> Unit, onOpenWebUi: (String) -> Unit) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val row = state.rows.firstOrNull { it.id == moduleId }
    val repo = row?.repo
    val installed = row?.installed
    val deviceId = installed?.id ?: moduleId

    var uninstallConfirm by remember { mutableStateOf(false) }
    var askRebootAfterUninstall by remember { mutableStateOf(false) }
    var reinstallConfirm by remember { mutableStateOf(false) }
    var expandedVersion by remember { mutableStateOf<String?>(null) }
    var fullscreenShot by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.installFromZip(uri)
    }

    if (row == null) {
        Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.detail_title)) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back)) } }) }) {
            Text(stringResource(R.string.detail_not_found), Modifier.padding(it).padding(16.dp))
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(row.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .imePadding(),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.author.ifEmpty { stringResource(R.string.detail_unknown_author) }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (repo?.verified == true) {
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.VerifiedUser, stringResource(R.string.detail_verified_cd), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(row.description.ifEmpty { stringResource(R.string.common_no_description) }, style = MaterialTheme.typography.bodyMedium)

            // Versions
            if (row.isInstalled) {
                Spacer(Modifier.height(12.dp))
                Row {
                    Text(stringResource(R.string.detail_installed_label) + ": ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(row.installedVersion, fontWeight = FontWeight.SemiBold)
                    if (row.updateAvailable) {
                        Spacer(Modifier.width(8.dp))
                        Text("(" + stringResource(R.string.detail_update_available) + ")", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!row.isEnabled) {
                    Text(stringResource(R.string.detail_module_disabled), color = MaterialTheme.colorScheme.error)
                }
                val facts = buildList {
                    if (installed != null && installed.sizeBytes > 0) add(stringResource(R.string.detail_size_label) + " " + formatSize(installed.sizeBytes))
                    if (installed != null && installed.installedAt > 0) add(stringResource(R.string.detail_installed_date_label) + " " + formatShortDate(installed.installedAt))
                }
                if (facts.isNotEmpty()) {
                    Text(
                        facts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Latest changelog for an available update
            if (row.updateAvailable) {
                repo?.let(ModuleCompatibility::newestVersion)?.changelog?.takeIf { it.isNotBlank() }?.let { changelog ->
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            stringResource(R.string.detail_whats_new, row.latestVersion),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(changelog, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Primary actions
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!row.isInstalled) {
                    Button(onClick = { vm.installModule(moduleId) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.common_install))
                    }
                } else {
                    if (row.updateAvailable) {
                        Button(onClick = { vm.installModule(moduleId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Update, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.detail_update_to, row.latestVersion))
                        }
                    }
                    OutlinedButton(
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        border = BorderStroke(0.dp, Color.Transparent),
                        onClick = { reinstallConfirm = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.common_reinstall))
                    }
                    if (row.hasWebUi) {
                        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { onOpenWebUi(deviceId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Web, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.detail_open_webui))
                        }
                    }
                    if (row.hasAction) {
                        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.runModuleAction(deviceId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.detail_run_action))
                        }
                    }
                    if (row.isEnabled) {
                        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.setModuleEnabled(deviceId, false) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PowerOff, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.common_disable))
                        }
                    } else {
                        Button(onClick = { vm.setModuleEnabled(deviceId, true) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.common_enable))
                        }
                    }
                    OutlinedButton(
                        onClick = { uninstallConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
        border = BorderStroke(0.dp, Color.Transparent),
                    ) {
                        Icon(Icons.Default.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.common_uninstall))
                    }
                }
                if (moduleId in state.installingModules) {
                    val progress = state.moduleProgress[moduleId] ?: 0f
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.detail_installing_percent, (progress * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (row.hasWebUi && !row.isInstalled) {
                    Text(
                        stringResource(R.string.detail_webui_after_install),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Metadata
            if (repo != null) {
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(16.dp))
                MetaRow(stringResource(R.string.detail_meta_category), (repo.categories ?: listOf(repo.category ?: "")).filter { it.isNotBlank() }.joinToString(" · "))
                repo.license?.let { Spacer(Modifier.height(6.dp)); MetaRow(stringResource(R.string.detail_meta_license), it) }
                ModuleCompatibility.newestVersion(repo)?.size?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow(stringResource(R.string.detail_meta_latest_size), formatSize(it))
                }
                repo.size?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow(stringResource(R.string.detail_meta_repo_size), formatSize(it))
                }
                installed?.let { m ->
                    if (m.sizeBytes > 0) {
                        Spacer(Modifier.height(6.dp))
                        MetaRow(stringResource(R.string.detail_meta_installed_size), formatSize(m.sizeBytes))
                    }
                    if (m.installedAt > 0) {
                        Spacer(Modifier.height(6.dp))
                        MetaRow(stringResource(R.string.detail_meta_installed_on), formatShortDate(m.installedAt))
                    }
                    Spacer(Modifier.height(6.dp))
                    MetaRow(stringResource(R.string.detail_meta_path), "/" + m.dir)
                }
                repo.added?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow(stringResource(R.string.detail_meta_added), formatShortDate((it * 1000).toLong()))
                }
                repo.maxApi?.let { Spacer(Modifier.height(6.dp)); MetaRow(stringResource(R.string.detail_meta_max_api), it.toString()) }
                repo.permissions?.takeIf { it.isNotEmpty() }?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow(stringResource(R.string.detail_meta_permissions), it.joinToString(", "))
                }

                val homepage = repo.homepage?.takeIf { it.isNotBlank() }
                val support = repo.support?.takeIf { it.isNotBlank() }
                val readme = repo.readme?.takeIf { it.isNotBlank() }
                val shots = repo.screenshots?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
                if (homepage != null || support != null || readme != null || shots != null) {
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.detail_links), fontWeight = FontWeight.SemiBold)
                    homepage?.let {
                        Spacer(Modifier.height(8.dp))
                        LinkRow(stringResource(R.string.detail_link_homepage), it)
                    }
                    support?.let {
                        Spacer(Modifier.height(8.dp))
                        LinkRow(stringResource(R.string.detail_link_support), it)
                    }
                    readme?.let {
                        Spacer(Modifier.height(8.dp))
                        LinkRow(stringResource(R.string.detail_link_readme), it)
                    }
                    shots?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.detail_screenshots), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            it.forEachIndexed { index, url ->
                                FilterChip(
                                    selected = false,
                                    onClick = { fullscreenShot = it to index },
                                    label = { Text(stringResource(R.string.detail_screenshot_n, index + 1)) },
                                )
                            }
                        }
                    }
                }

                val readmeUrl = repo.readme?.takeIf { it.isNotBlank() }
                var readmeContent by remember(moduleId, readmeUrl) { mutableStateOf<String?>(null) }
                LaunchedEffect(moduleId, readmeUrl) {
                    readmeContent = if (readmeUrl != null) vm.loadReadme(readmeUrl) else null
                }

                readmeContent?.let { content ->
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.detail_readme_section), fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    MarkdownText(content, baseUrl = readmeUrl)
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.detail_versions), fontWeight = FontWeight.SemiBold)
                repo.versions.forEachIndexed { index, v ->
                    Spacer(Modifier.height(8.dp))
                    val expanded = expandedVersion == v.version
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .clickable { expandedVersion = if (expanded) null else v.version }
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(v.version ?: "?", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(8.dp))
                            if (index == 0) StatusChip(stringResource(R.string.detail_latest), enabled = true)
                            Spacer(Modifier.weight(1f))
                            v.size?.let {
                                Text(formatSize(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(6.dp))
                            }
                            Icon(
                                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (expanded) stringResource(R.string.detail_collapse_version) else stringResource(R.string.detail_expand_version),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (expanded) {
                            v.timestamp?.let {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    formatShortDate((it * 1000).toLong()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!v.changelog.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(v.changelog, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            v.zipUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                Spacer(Modifier.height(6.dp))
                                LinkRow(stringResource(R.string.detail_link_download_zip), url)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    if (uninstallConfirm) {
        AlertDialog(
            onDismissRequest = { uninstallConfirm = false },
            title = { Text(stringResource(R.string.dialog_uninstall_question, row.name)) },
            text = { Text(stringResource(R.string.dialog_uninstall_text)) },
            confirmButton = {
                TextButton(onClick = {
                    uninstallConfirm = false
                    vm.uninstallModule(deviceId) { askRebootAfterUninstall = true }
                }) { Text(stringResource(R.string.common_uninstall)) }
            },
            dismissButton = { TextButton(onClick = { uninstallConfirm = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (reinstallConfirm) {
        AlertDialog(
            onDismissRequest = { reinstallConfirm = false },
            title = { Text(stringResource(R.string.dialog_reinstall_question, row.name)) },
            text = {
                Text(
                    if (repo != null) stringResource(R.string.dialog_reinstall_download)
                    else stringResource(R.string.dialog_reinstall_choose),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    reinstallConfirm = false
                    if (repo != null) {
                        vm.installModule(moduleId)
                    } else {
                        zipLauncher.launch(
                            arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
                        )
                    }
                }) { Text(stringResource(R.string.common_reinstall)) }
            },
            dismissButton = { TextButton(onClick = { reinstallConfirm = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (askRebootAfterUninstall) {
        AlertDialog(
            onDismissRequest = { askRebootAfterUninstall = false },
            title = { Text(stringResource(R.string.common_reboot_question)) },
            text = { Text(stringResource(R.string.detail_reboot_after_uninstall_text)) },
            confirmButton = {
                TextButton(onClick = {
                    askRebootAfterUninstall = false
                    vm.reboot()
                }) { Text(stringResource(R.string.common_reboot)) }
            },
            dismissButton = { TextButton(onClick = { askRebootAfterUninstall = false }) { Text(stringResource(R.string.common_later)) } },
        )
    }

    fullscreenShot?.let { (shots, index) ->
        ScreenshotDialog(shots, index) { fullscreenShot = null }
    }
}

/** Full-screen gallery for a module's screenshots (swipeable pager). */
@Composable
private fun ScreenshotDialog(shots: List<String>, initialIndex: Int, onDismiss: () -> Unit) {
    val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(0, shots.size - 1)) { shots.size }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val url = shots[page]
                var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(url) {
                    bitmap = runCatching {
                        withContext(Dispatchers.IO) {
                            val conn = URL(url).openConnection() as HttpURLConnection
                            conn.instanceFollowRedirects = true
                            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                            conn.connectTimeout = 15_000
                            conn.readTimeout = 20_000
                            if (conn.responseCode in 200..299 && CertPinner.verify(conn)) {
                                BitmapFactory.decodeStream(conn.inputStream)
                            } else {
                                null
                            }
                        }
                    }.getOrNull()
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = bitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            }
            Text(
                text = "${pagerState.currentPage + 1} / ${shots.size}",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .background(Color(0x99000000), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row {
        Text(label + ":", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LinkRow(label: String, url: String) {
    val context = LocalContext.current
    OutlinedButton(
        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
        onClick = { openUrl(context, url) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Throwable) {
        // ignore: no activity can handle this URL
    }
}
