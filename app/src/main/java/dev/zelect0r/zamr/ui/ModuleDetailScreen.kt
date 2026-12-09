package dev.zelect0r.zamr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModuleDetailScreen(vm: MainViewModel, moduleId: String, onBack: () -> Unit, onOpenWebUi: (String) -> Unit) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val row = state.rows.firstOrNull { it.id == moduleId }
    val repo = row?.repo
    val installed = row?.installed

    if (row == null) {
        Scaffold(topBar = { TopAppBar(title = { Text("Modul") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "zurück") } }) }) {
            Text("Modul nicht gefunden", Modifier.padding(it).padding(16.dp))
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(row.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "zurück") } },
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
            // Kopf
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.author.ifEmpty { "Unbekannter Autor" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (repo?.verified == true) {
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.VerifiedUser, "verifiziert", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(row.description.ifEmpty { "Keine Beschreibung." }, style = MaterialTheme.typography.bodyMedium)

            // Versionen
            if (row.isInstalled) {
                Spacer(Modifier.height(12.dp))
                Row {
                    Text("Installiert: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(row.installedVersion, fontWeight = FontWeight.SemiBold)
                    if (row.updateAvailable) {
                        Spacer(Modifier.width(8.dp))
                        Text("(Update verfügbar)", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!row.isEnabled) {
                    Text("Modul ist deaktiviert", color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(Modifier.height(16.dp))

            // Hauptaktionen
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!row.isInstalled) {
                    Button(onClick = { vm.installModule(moduleId) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Installieren")
                    }
                } else {
                    if (row.updateAvailable) {
                        Button(onClick = { vm.installModule(moduleId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Update, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Auf ${row.latestVersion} aktualisieren")
                        }
                    }
                    if (row.hasWebUi) {
                        OutlinedButton(onClick = { onOpenWebUi(moduleId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Web, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("WebUI öffnen")
                        }
                    }
                    if (row.hasAction) {
                        OutlinedButton(onClick = { vm.runModuleAction(moduleId) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Aktion ausführen")
                        }
                    }
                    if (row.isEnabled) {
                        OutlinedButton(onClick = { vm.setModuleEnabled(moduleId, false) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PowerOff, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Deaktivieren")
                        }
                    } else {
                        Button(onClick = { vm.setModuleEnabled(moduleId, true) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Aktivieren")
                        }
                    }
                    OutlinedButton(
                        onClick = { vm.uninstallModule(moduleId) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Icons.Default.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Deinstallieren")
                    }
                }
                if (row.hasWebUi && !row.isInstalled) {
                    Text(
                        "WebUI verfügbar nach Installation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Metadaten
            if (repo != null) {
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(16.dp))
                MetaRow("Kategorie", (repo.categories ?: listOf(repo.category ?: "")).filter { it.isNotBlank() }.joinToString(" · "))
                repo.license?.let { Spacer(Modifier.height(6.dp)); MetaRow("Lizenz", it) }
                repo.versions.firstOrNull()?.size?.let {
                    Spacer(Modifier.height(6.dp))
                    MetaRow("Größe", if (it > 1024 * 1024) "%.1f MB".format(it / 1024.0 / 1024.0) else "${it / 1024} KB")
                }
                repo.maxApi?.let { Spacer(Modifier.height(6.dp)); MetaRow("Max. API", it.toString()) }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(16.dp))
                Text("Versionen", fontWeight = FontWeight.SemiBold)
                repo.versions.forEachIndexed { index, v ->
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)).padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(v.version ?: "?", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(8.dp))
                            if (index == 0) StatusChip("neueste", enabled = true)
                        }
                        if (!v.changelog.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(v.changelog, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            repo?.homepage?.let { hp ->
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hp))) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Projekt: $hp")
                }
            }

            Spacer(Modifier.height(32.dp))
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
