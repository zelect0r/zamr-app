package dev.zelect0r.zamr.ui
import androidx.compose.ui.res.stringResource

import android.app.Activity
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
import androidx.compose.material.icons.filled.Upload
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
    LaunchedEffect(Unit) { vm.refreshSafeModeStatus() }
    val root = state.rootStatus
    val appContext = LocalContext.current
    var repoUrl by remember { mutableStateOf(state.repoBaseUrl) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { vm.exportModuleList(it) } }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gzip"),
    ) { uri -> uri?.let { vm.backupModules(it) } }
    val settingsExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { vm.exportSettings(it) } }
    val settingsImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { vm.importSettings(it) } }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            confirmRestore = true
        }
    }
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
        Text(stringResource(R.string.settings_appearance), fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.settings_theme_mode),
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
            stringResource(R.string.settings_accent_color),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        var accentMenuOpen by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(THEMES.getOrElse(state.themeIndex) { THEMES[0] }.primary)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_accent_color), fontWeight = FontWeight.SemiBold)
                Text(
                    THEMES.getOrElse(state.themeIndex) { THEMES[0] }.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                OutlinedButton(onClick = { accentMenuOpen = true }, modifier = Modifier.width(168.dp)) {
                    Text(
                        THEMES.getOrElse(state.themeIndex) { THEMES[0] }.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (accentMenuOpen) {
                    DropdownMenu(
                        expanded = accentMenuOpen,
                        onDismissRequest = { accentMenuOpen = false },
                        modifier = Modifier.width(168.dp),
                    ) {
                        THEME_DISPLAY_ORDER.forEach { index ->
                            val theme = THEMES[index]
                            val onlyDark = theme.name == "White"
                            val onlyLight = theme.name == "Black"
                            val show = (!onlyDark && !onlyLight) || (onlyLight && !dark) || (onlyDark && dark)
                            if (show) {
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(theme.primary)
                                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(theme.name)
                                        }
                                    },
                                    onClick = {
                                        accentMenuOpen = false
                                        vm.setTheme(index)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_material_you), fontWeight = FontWeight.SemiBold)
                Text(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        stringResource(R.string.settings_material_you_sub)
                    } else {
                        stringResource(R.string.settings_material_you_requires12)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.dynamicColor,
                onCheckedChange = { vm.setDynamicColor(it) },
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                modifier = Modifier.semantics { contentDescription = appContext.getString(R.string.settings_material_you) },
            )
        }

        // Language selection
        var languageMenuOpen by remember { mutableStateOf(false) }
        val languageLabel = if (state.language == "system") {
            stringResource(R.string.settings_language_system)
        } else {
            Locale.forLanguageTag(state.language).getDisplayName(Locale.forLanguageTag(state.language))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_language), fontWeight = FontWeight.SemiBold)
                Text(
                    languageLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                OutlinedButton(onClick = { languageMenuOpen = true }, modifier = Modifier.width(168.dp)) {
                    Text(languageLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(
                    expanded = languageMenuOpen,
                    onDismissRequest = { languageMenuOpen = false },
                    modifier = Modifier.width(168.dp),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.settings_language_system)) },
                        onClick = {
                            languageMenuOpen = false
                            vm.setLanguage("system")
                            (appContext as? Activity)?.recreate()
                        },
                    )
                    listOf(
                        "ar", "cs", "da", "de", "el", "en", "es", "fi", "fr", "hi", "in", "it",
                        "ja", "ko", "nl", "no", "pl", "pt", "ru", "sv", "tr", "uk", "zh",
                    ).sortedBy { Locale.forLanguageTag(it).getDisplayName(Locale.forLanguageTag(it)) }.forEach { code ->
                        val displayName = Locale.forLanguageTag(code).getDisplayName(Locale.forLanguageTag(code))
                        DropdownMenuItem(
                            text = { Text(displayName) },
                            onClick = {
                                languageMenuOpen = false
                                vm.setLanguage(code)
                                (appContext as? Activity)?.recreate()
                            },
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_widget_accent), fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.settings_widget_accent_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.widgetAccentBackground,
                onCheckedChange = { vm.setWidgetAccentBackground(it) },
                modifier = Modifier.semantics { contentDescription = appContext.getString(R.string.settings_widget_accent) },
            )
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_recent_modules), fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.settings_recent_modules_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.recentModulesEnabled,
                onCheckedChange = { vm.setRecentModulesEnabled(it) },
                modifier = Modifier.semantics { contentDescription = appContext.getString(R.string.settings_recent_modules) },
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Tools: logs + safe mode
        Text(stringResource(R.string.settings_tools), fontWeight = FontWeight.SemiBold)
        OutlinedButton(
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            border = BorderStroke(0.dp, Color.Transparent),
            onClick = { vm.openLogs() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Description, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings_module_logs))
        }
        OutlinedButton(
            onClick = { confirmSafeMode = true },
            colors = ButtonDefaults.outlinedButtonColors(containerColor = StrongErrorRed, contentColor = Color.White),
            border = BorderStroke(0.dp, Color.Transparent),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Warning, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings_safe_mode_btn))
        }
        if (state.installed.isNotEmpty() && state.installed.all { !it.enabled }) {
            Text(
                stringResource(R.string.settings_safe_mode_active),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.safeModeBootCount > 0) {
                Text(
                    stringResource(
                        R.string.settings_safe_mode_boots,
                        state.safeModeBootCount,
                        dev.zelect0r.zamr.data.SafeModeGuard.MAX_BOOTS,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { vm.restoreModules() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_reenable_btn))
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Backup & transfer
        Text(stringResource(R.string.settings_backup_section), fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.settings_module_data),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { backupLauncher.launch("zamr-modules-$dateStamp.tar.gz") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Archive, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_backup_modules))
                }
                OutlinedButton(
                    onClick = { restoreLauncher.launch(arrayOf("application/gzip")) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Upload, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_restore_modules))
                }
            }
            OutlinedButton(onClick = { exportLauncher.launch("zamr-modules-$dateStamp.json") }) {
                Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_export_list))
            }
        }
        Text(
            stringResource(R.string.settings_app_settings),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(onClick = { settingsExportLauncher.launch("zamr-settings-$dateStamp.json") }) {
                Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_export_settings))
            }
            OutlinedButton(onClick = { settingsImportLauncher.launch(arrayOf("application/json")) }) {
                Icon(Icons.Default.Upload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_import_settings))
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Root status
        Text(stringResource(R.string.settings_root_status), fontWeight = FontWeight.SemiBold)
        val rootColor = if (root?.available == true) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
        Text(
            if (root?.available == true) stringResource(R.string.settings_root_available) else stringResource(R.string.settings_no_root_access),
            color = rootColor,
            fontWeight = FontWeight.SemiBold,
        )
        root?.let {
            if (it.available) {
                Text(
                    stringResource(R.string.settings_manager_line, managerLabel(it.manager) + (it.managerVersion?.let { v -> " · $v" } ?: "")),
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
                    stringResource(R.string.settings_root_hint),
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
            Text(stringResource(R.string.common_reload))
        }

        Text(stringResource(R.string.settings_root_method), fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.settings_root_method_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val rootOptions = listOf(
                "" to stringResource(R.string.root_auto),
                "magisk" to stringResource(R.string.root_magisk),
                "kernelsu" to stringResource(R.string.root_kernelsu),
                "apatch" to stringResource(R.string.root_apatch),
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
        Text(stringResource(R.string.settings_repository), fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = repoUrl,
            onValueChange = { repoUrl = it },
            label = { Text(stringResource(R.string.settings_repo_url_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.setRepoBaseUrl(repoUrl) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_load_index))
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // In-app updates
        Text(stringResource(R.string.settings_app_updates), fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.settings_installed_version, BuildConfig.VERSION_NAME),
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
                Text(if (state.updateChecking) stringResource(R.string.settings_checking) else stringResource(R.string.settings_check_for_updates))
            }
            if (state.updateDownloadedFile != null) {
                Button(onClick = { vm.installAppUpdate() }) {
                    Icon(Icons.Default.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_install_update, state.updateDownloadedVersion))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_module_update_notif), fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.settings_module_update_notif_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.moduleUpdateNotifications,
                onCheckedChange = { vm.setModuleUpdateNotifications(it) },
                modifier = Modifier.semantics { contentDescription = appContext.getString(R.string.settings_module_update_notif) },
            )
        }

        Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_third_party_updates), fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.settings_third_party_updates_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.thirdPartyUpdatesEnabled,
                    onCheckedChange = { vm.setThirdPartyUpdatesEnabled(it) },
                    modifier = Modifier.semantics { contentDescription = appContext.getString(R.string.settings_third_party_updates) },
                )
            }
            Text(
                stringResource(R.string.settings_third_party_updates_warn),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        var intervalMenuOpen by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_check_interval), fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.settings_check_interval_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                OutlinedButton(onClick = { intervalMenuOpen = true }, modifier = Modifier.width(168.dp)) {
                    Text(
                        checkIntervalLabel(state.updateCheckIntervalHours),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DropdownMenu(
                    expanded = intervalMenuOpen,
                    onDismissRequest = { intervalMenuOpen = false },
                    modifier = Modifier.width(168.dp),
                ) {
                    updaterIntervals.forEach { hours ->
                        DropdownMenuItem(
                            text = { Text(checkIntervalLabel(hours)) },
                            onClick = {
                                intervalMenuOpen = false
                                vm.setUpdateCheckInterval(hours)
                            },
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_wifi_only), fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.settings_wifi_only_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.wifiOnlyBackgroundChecks,
                onCheckedChange = { vm.setUpdateWifiOnly(it) },
                modifier = Modifier.semantics { contentDescription = appContext.getString(R.string.settings_wifi_only) },
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Image(
            painter = painterResource(R.drawable.banner),
            contentDescription = stringResource(R.string.settings_banner_cd),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
        )

        Text(stringResource(R.string.settings_about), fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.settings_version_line, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(R.string.settings_about_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.settings_about_actions),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            stringResource(R.string.home_support_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
        val context = LocalContext.current
        Row {
            Text(
                stringResource(R.string.home_link_zamr),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/zelect0r/zamr"))) }
                    .padding(4.dp),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                stringResource(R.string.home_link_zamrm),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/zelect0r/zamrm"))) }
                    .padding(4.dp),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                "☕ " + stringResource(R.string.home_link_kofi),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/zelect0r"))) }
                    .padding(4.dp),
            )
        }
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(stringResource(R.string.settings_restore_question)) },
            text = { Text(stringResource(R.string.settings_restore_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    pendingRestoreUri?.let { vm.restoreBackup(it) }
                    pendingRestoreUri = null
                }) { Text(stringResource(R.string.settings_restore_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (confirmSafeMode) {
        AlertDialog(
            onDismissRequest = { confirmSafeMode = false },
            title = { Text(stringResource(R.string.settings_safe_mode_question)) },
            text = {
                Text(
                    stringResource(R.string.settings_safe_mode_text),
                        
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSafeMode = false
                    vm.disableAllModules()
                }) { Text(stringResource(R.string.settings_disable_all)) }
            },
            dismissButton = { TextButton(onClick = { confirmSafeMode = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

private fun managerLabel(m: RootManager) = when (m) {
    RootManager.MAGISK -> "Magisk"
    RootManager.KERNELSU -> "KernelSU"
    RootManager.APATCH -> "APatch"
    RootManager.UNKNOWN -> "unknown"
}

private val updaterIntervals: List<Long> =
    listOf(1L, 2L, 3L, 4L, 6L, 8L, 12L, 24L, 48L, 72L, 96L, 120L, 144L, 168L, 336L, 720L)

@Composable
private fun checkIntervalLabel(hours: Long): String = when (hours) {
    1L -> stringResource(R.string.interval_hour_1)
    24L -> stringResource(R.string.interval_day_1)
    168L -> stringResource(R.string.interval_week_1)
    336L -> stringResource(R.string.interval_weeks_2)
    720L -> stringResource(R.string.interval_month_1)
    else -> if (hours < 24L) stringResource(R.string.interval_hours, hours)
    else stringResource(R.string.interval_days, hours / 24L)
}
