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
            }
        }
        OutlinedButton(onClick = { vm.refreshAll() }) {
            Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Reload")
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

        // Reboot
        Text("System", fontWeight = FontWeight.SemiBold)
        OutlinedButton(onClick = { vm.reboot() }, modifier = Modifier.fillMaxWidth()) {
            Text("Restart device")
        }
        Text(
            "After an installation via modules_update a reboot is required for the module to take effect.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Text("About", fontWeight = FontWeight.SemiBold)
        Text(
            "ZAMR · Module Manager v0.1.0\nA mini-MMRL for the zamr repository (Magisk, KernelSU, APatch).\nActions and WebUIs are executed directly via su on the device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun managerLabel(m: RootManager) = when (m) {
    RootManager.MAGISK -> "Magisk"
    RootManager.KERNELSU -> "KernelSU"
    RootManager.APATCH -> "APatch"
    RootManager.UNKNOWN -> "unknown"
}
