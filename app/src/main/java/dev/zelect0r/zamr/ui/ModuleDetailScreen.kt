package dev.zelect0r.zamr.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.installFromZip(uri)
    }

    if (row == null) {
        Scaffold(topBar = { TopAppBar(title = { Text("Module") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }) {
            Text("Module not found", Modifier.padding(it).padding(16.dp))
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(row.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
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
                Text(row.author.ifEmpty { "Unknown author" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (repo?.verified == true) {
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.VerifiedUser, "verified", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(row.description.ifEmpty { "No description." }, style = MaterialTheme.typography.bodyMedium)

            // Versions
            if (row.isInstalled) {
                Spacer(Modifier.height(12.dp))
                Row {
                    Text("Installed" + ": ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(row.installedVersion, fontWeight = FontWeight.SemiBold)
                    if (row.updateAvailable) {
                        Spacer(Modifier.width(8.dp))
                        Text("(${"Update available"})", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!row.isEnabled) {
                    Text("Module is disabled", color = MaterialTheme.colorScheme.error)
                }
                val facts = buildList {
                    if (installed != null && installed.sizeBytes > 0) add("Size: " + formatSize(installed.sizeBytes))
                    if (installed != null && installed.installedAt > 0) add("Installed: " + formatShortDate(installed.installedAt))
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
                repo?.versions?.firstOrNull()?.changelog?.takeIf { it.isNotBlank() }?.let { changelog ->
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            "What's new in ${row.latestVersion}",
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
                        Icon(Icons.Default.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Install")
                    }
                } else {
                    if (row.updateAvailable) {
                        Button(onClick = { vm.installModule(moduleId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Update, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Update" + " to ${row.latestVersion}")
                        }
                    }
                    OutlinedButton(
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        border = BorderStroke(0.dp, Color.Transparent),
                        onClick = { reinstallConfirm = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Re-install")
                    }
                    if (row.hasWebUi) {
                        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { onOpenWebUi(deviceId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Web, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Open" + " " + "WebUI")
                        }
                    }
                    if (row.hasAction) {
                        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.runModuleAction(deviceId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Run action")
                        }
                    }
                    if (row.isEnabled) {
                        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.setModuleEnabled(deviceId, false) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PowerOff, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Disable")
                        }
                    } else {
                        Button(onClick = { vm.setModuleEnabled(deviceId, true) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Enable")
                        }
                    }
                    OutlinedButton(
                        onClick = { uninstallConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
        border = BorderStroke(0.dp, Color.Transparent),
                    ) {
                        Icon(Icons.Default.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Uninstall")
                    }
                }
                if (row.hasWebUi && !row.isInstalled) {
                    Text(
                        "WebUI available after installation.",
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
                MetaRow("Category", (repo.categories ?: listOf(repo.category ?: "")).filter { it.isNotBlank() }.joinToString(" · "))
                repo.license?.let { Spacer(Modifier.height(6.dp)); MetaRow("License", it) }
                repo.versions.firstOrNull()?.size?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow("Latest size", formatSize(it))
                }
                repo.size?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow("Repository size", formatSize(it))
                }
                installed?.let { m ->
                    if (m.sizeBytes > 0) {
                        Spacer(Modifier.height(6.dp))
                        MetaRow("Installed size", formatSize(m.sizeBytes))
                    }
                    if (m.installedAt > 0) {
                        Spacer(Modifier.height(6.dp))
                        MetaRow("Installed on", formatShortDate(m.installedAt))
                    }
                    Spacer(Modifier.height(6.dp))
                    MetaRow("Path", "/" + m.dir)
                }
                repo.added?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow("Added", formatShortDate((it * 1000).toLong()))
                }
                repo.maxApi?.let { Spacer(Modifier.height(6.dp)); MetaRow("Max API", it.toString()) }
                repo.permissions?.takeIf { it.isNotEmpty() }?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow("Permissions", it.joinToString(", "))
                }

                repo.readme?.takeIf { it.isNotBlank() }?.let { readme ->
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(16.dp))
                    Text("Links", fontWeight = FontWeight.SemiBold)
                    repo.homepage?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(8.dp))
                        LinkRow("Homepage", it)
                    }
                    repo.support?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(8.dp))
                        LinkRow("Support", it)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinkRow("Readme", readme)
                    repo.screenshots?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { shots ->
                        Spacer(Modifier.height(8.dp))
                        Text("Screenshots", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            shots.forEachIndexed { index, url ->
                                FilterChip(
                                    selected = false,
                                    onClick = { openUrl(context, url) },
                                    label = { Text("Screenshot ${index + 1}") },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(16.dp))
                Text("Versions", fontWeight = FontWeight.SemiBold)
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
                            if (index == 0) StatusChip("latest", enabled = true)
                            Spacer(Modifier.weight(1f))
                            v.size?.let {
                                Text(formatSize(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(6.dp))
                            }
                            Icon(
                                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (expanded) "Collapse version" else "Expand version",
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
                                LinkRow("Download zip", url)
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
            title = { Text("Uninstall?" + " ${row.name}?") },
            text = { Text("The module will be removed from the device.") },
            confirmButton = {
                TextButton(onClick = {
                    uninstallConfirm = false
                    vm.uninstallModule(deviceId) { askRebootAfterUninstall = true }
                }) { Text("Uninstall") }
            },
            dismissButton = { TextButton(onClick = { uninstallConfirm = false }) { Text("Cancel") } },
        )
    }

    if (reinstallConfirm) {
        AlertDialog(
            onDismissRequest = { reinstallConfirm = false },
            title = { Text("Re-install ${row.name}?") },
            text = {
                Text(
                    if (repo != null) "Download and re-install the latest version?"
                    else "Choose a ZIP file to re-install.",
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
                }) { Text("Re-install") }
            },
            dismissButton = { TextButton(onClick = { reinstallConfirm = false }) { Text("Cancel") } },
        )
    }

    if (askRebootAfterUninstall) {
        AlertDialog(
            onDismissRequest = { askRebootAfterUninstall = false },
            title = { Text("Reboot now?") },
            text = { Text("The module was uninstalled. A reboot is required for the changes to take effect.") },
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
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
