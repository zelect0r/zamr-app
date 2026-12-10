package dev.zelect0r.zamr.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import dev.zelect0r.zamr.BuildConfig
import dev.zelect0r.zamr.R
import dev.zelect0r.zamr.data.RootManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val root = state.rootStatus
    var repoUrl by remember { mutableStateOf(state.repoBaseUrl) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { vm.exportModuleList(it) } }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gzip"),
    ) { uri -> uri?.let { vm.backupModules(it) } }
    var confirmSafeMode by remember { mutableStateOf(false) }
    val dateStamp = remember { SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date()) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Appearance: theme mode + 16 accent color themes
        Text("Appearance", fontWeight = FontWeight.SemiBold)
        Text(
            "Theme mode",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ThemeMode.entries.forEach { mode ->
                val selected = mode == state.themeMode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
                        )
                        .then(
                            if (selected) {
                                Modifier.border(
                                    2.dp,
                                    MaterialTheme.colorScheme.onBackground,
                                    RoundedCornerShape(18.dp),
                                )
                            } else {
                                Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(18.dp),
                                )
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .clickable { vm.setThemeMode(mode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        mode.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        Text(
            "Accent color",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            THEMES.forEachIndexed { index, theme ->
                val onlyDark = index >= THEMES.size - 1
                val onlyLight = index == THEMES.size - 2
                val show = (!onlyDark && !onlyLight) || (onlyLight && !dark) || (onlyDark && dark)
                if (show) {
                    val selected = index == state.themeIndex
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(theme.primary)
                            .then(
                                if (selected) {
                                    Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                                } else {
                                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                }
                            )
                            .clickable { vm.setTheme(index) },
                    )
                }
            }
        }
        Text(
            "Selected: ${THEMES.getOrElse(state.themeIndex) { THEMES[0] }.name}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Material You", fontWeight = FontWeight.SemiBold)
                Text(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Use colors derived from your wallpaper."
                    } else {
                        "Requires Android 12 or newer."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.dynamicColor,
                onCheckedChange = { vm.setDynamicColor(it) },
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Tools: logs, backup/export, safe mode
        Text("Tools", fontWeight = FontWeight.SemiBold)
        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.openLogs() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Description, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Module logs")
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(onClick = { exportLauncher.launch("zamr-modules-$dateStamp.json") }) {
                Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export list")
            }
            OutlinedButton(onClick = { backupLauncher.launch("zamr-modules-$dateStamp.tar.gz") }) {
                Icon(Icons.Default.Archive, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Backup modules")
            }
        }
        OutlinedButton(
            onClick = { confirmSafeMode = true },
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
            border = BorderStroke(0.dp, Color.Transparent),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Warning, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Safe mode · disable all modules")
        }
        if (state.installed.isNotEmpty() && state.installed.all { !it.enabled }) {
            Text(
                "Safe mode is active — all modules are disabled.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { vm.restoreModules() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Re-enable all modules")
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Root status
        Text("Root status", fontWeight = FontWeight.SemiBold)
        val rootColor = if (root?.available == true) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
        Text(
            if (root?.available == true) "Root available" else "No root access",
            color = rootColor,
            fontWeight = FontWeight.SemiBold,
        )
        root?.let {
            if (it.available) {
                Text(
                    "Manager: ${managerLabel(it.manager)}" + (it.managerVersion?.let { v -> " · $v" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                it.detail?.takeIf { d -> d.isNotBlank() }?.let { d ->
                    Text(
                        d,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "Allow ZAMR in your root manager (Magisk/KernelSU/APatch), then tap Reload.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.refreshAll() }) {
            Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Reload")
        }

        Text("Root method", fontWeight = FontWeight.SemiBold)
        Text(
            "Select your root manager manually. \\",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val rootOptions = listOf(
                "" to "Auto",
                "magisk" to "Magisk",
                "kernelsu" to "KernelSU",
                "apatch" to "APatch",
            )
            rootOptions.forEach { (value, label) ->
                val selected = state.rootMethod == value
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
                        )
                        .then(
                            if (selected) {
                                Modifier.border(
                                    2.dp,
                                    MaterialTheme.colorScheme.onBackground,
                                    RoundedCornerShape(18.dp),
                                )
                            } else {
                                Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(18.dp),
                                )
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .clickable { vm.setRootMethod(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Repo URL
        Text("Repository", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = repoUrl,
            onValueChange = { repoUrl = it },
            label = { Text("Repo base URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.setRepoBaseUrl(repoUrl) }, modifier = Modifier.fillMaxWidth()) {
            Text("Load repo index")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // In-app updates
        Text("App updates", fontWeight = FontWeight.SemiBold)
        Text(
            "Installed version: v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                border = BorderStroke(0.dp, Color.Transparent),
                onClick = { vm.checkAppUpdate(manual = true) },
                enabled = !state.updateChecking,
            ) {
                Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (state.updateChecking) "Checking…" else "Check for updates")
            }
            if (state.updateDownloadedFile != null) {
                Button(onClick = { vm.installAppUpdate() }) {
                    Icon(Icons.Default.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Install v${state.updateDownloadedVersion}")
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Image(
            painter = painterResource(R.drawable.banner),
            contentDescription = "ZAMR banner",
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
        )

        Text("About", fontWeight = FontWeight.SemiBold)
        Text(
            "ZAMR · Module Manager v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "A mini-MMRL for the zamr repository (Magisk, KernelSU, APatch).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Actions and WebUIs are executed directly via su on the device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
        val context = LocalContext.current
        Row {
            Text(
                "zamr",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/zelect0r/zamr"))) }
                    .padding(4.dp),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                "zamr-app",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/zelect0r/zamr-app"))) }
                    .padding(4.dp),
            )
        }
    }

    if (confirmSafeMode) {
        AlertDialog(
            onDismissRequest = { confirmSafeMode = false },
            title = { Text("Enable safe mode?") },
            text = {
                Text(
                    "All installed modules will be disabled and a reboot is required. " +
                        "You can re-enable them later here or in the Installed tab.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSafeMode = false
                    vm.disableAllModules()
                }) { Text("Disable all") }
            },
            dismissButton = { TextButton(onClick = { confirmSafeMode = false }) { Text("Cancel") } },
        )
    }
}

private fun managerLabel(m: RootManager) = when (m) {
    RootManager.MAGISK -> "Magisk"
    RootManager.KERNELSU -> "KernelSU"
    RootManager.APATCH -> "APatch"
    RootManager.UNKNOWN -> "unknown"
}
