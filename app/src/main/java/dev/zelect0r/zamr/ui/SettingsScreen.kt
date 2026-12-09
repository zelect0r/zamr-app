package dev.zelect0r.zamr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.zelect0r.zamr.data.RootManager

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val root = state.rootStatus
    var repoUrl by remember { mutableStateOf(state.repoBaseUrl) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Root-Status
        Text("Root-Status", fontWeight = FontWeight.SemiBold)
        val rootColor = if (root?.available == true) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
        Text(
            if (root?.available == true) "Root verfügbar" else "Kein Root-Zugriff",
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
            }
        }
        OutlinedButton(onClick = { vm.refreshAll() }) {
            Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Neu laden")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Repo-URL
        Text("Repository", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = repoUrl,
            onValueChange = { repoUrl = it },
            label = { Text("Repo-Basis-URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.setRepoBaseUrl(repoUrl) }, modifier = Modifier.fillMaxWidth()) {
            Text("Repo-Index laden")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Reboot
        Text("System", fontWeight = FontWeight.SemiBold)
        OutlinedButton(onClick = { vm.reboot() }, modifier = Modifier.fillMaxWidth()) {
            Text("Gerät neu starten")
        }
        Text(
            "Nach einer Installation über modules_update ist ein Neustart nötig, damit der Modul angewendet wird.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Text("Über", fontWeight = FontWeight.SemiBold)
        Text(
            "ZAMR · Modul-Manager v0.1.0\nEin Mini-MMRL für das zamr-Repository (Magisk, KernelSU, APatch).\nAktionen und WebUIs werden direkt über su auf dem Gerät ausgeführt.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun managerLabel(m: RootManager) = when (m) {
    RootManager.MAGISK -> "Magisk"
    RootManager.KERNELSU -> "KernelSU"
    RootManager.APATCH -> "APatch"
    RootManager.UNKNOWN -> "unbekannt"
}
