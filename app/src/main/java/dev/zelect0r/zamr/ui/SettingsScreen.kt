package dev.zelect0r.zamr.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.zelect0r.zamr.data.RootManager

@OptIn(ExperimentalLayoutApi::class)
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
        Text(
            "Selected: ${THEMES.getOrElse(state.themeIndex) { THEMES[0] }.name}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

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
