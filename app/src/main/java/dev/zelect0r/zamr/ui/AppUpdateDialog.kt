package dev.zelect0r.zamr.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.zelect0r.zamr.BuildConfig
import dev.zelect0r.zamr.data.AppRelease
import java.util.Locale

/** Dialog offering download + install of a newer ZAMR release. */
@Composable
fun AppUpdateDialog(
    update: AppRelease,
    downloading: Boolean,
    progress: Float,
    ready: Boolean,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("Update available · v${update.version}") },
        text = {
            Column {
                Text(
                    "ZAMR ${update.version} is available. You have v${BuildConfig.VERSION_NAME}.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (update.sizeBytes > 0) {
                    Text(
                        "Download size: ${formatBytes(update.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (update.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            update.notes,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                if (downloading) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Downloading… ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (ready) {
                TextButton(onClick = onInstall) { Text("Install") }
            } else {
                TextButton(onClick = onDownload, enabled = !downloading) {
                    Text(if (downloading) "Downloading…" else "Download")
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.htmlUrl)))
                    },
                ) { Text("Release notes") }
                TextButton(onClick = onDismiss, enabled = !downloading) { Text("Later") }
            }
        },
    )
}

private fun formatBytes(bytes: Long): String =
    if (bytes >= 1024 * 1024) {
        String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    } else {
        String.format(Locale.US, "%d KB", bytes / 1024)
    }
