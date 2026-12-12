package dev.zelect0r.zamr.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.zelect0r.zamr.R
import dev.zelect0r.zamr.data.HomeInfo
import dev.zelect0r.zamr.data.RootManager
import java.util.Locale

/**
 * Home tab: banner, root/system info, module statistics, storage usage and
 * support links. All data comes from [HomeInfo] (collected by MainViewModel).
 */
@Composable
fun HomeScreen(info: HomeInfo) {
    val context = LocalContext.current
    val openUrl: (String) -> Unit = { url ->
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.banner),
            contentDescription = stringResource(R.string.settings_banner_cd),
            modifier = Modifier.fillMaxWidth(),
            contentScale = ContentScale.FillWidth,
        )
        RootCard(info, Modifier.padding(horizontal = 16.dp))
        DeviceCard(info, Modifier.padding(horizontal = 16.dp))
        ModuleStatsCard(info, Modifier.padding(horizontal = 16.dp))
        StorageCard(info, Modifier.padding(horizontal = 16.dp))
        SupportCard(openUrl, Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun HomeCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            content = content,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun InfoRow(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun RootCard(info: HomeInfo, modifier: Modifier = Modifier) {
    HomeCard(modifier) {
        SectionTitle(stringResource(R.string.home_root_header))
        InfoRow(
            label = stringResource(R.string.home_root_access),
            value = stringResource(if (info.rootAvailable) R.string.home_granted else R.string.home_denied),
            valueColor = if (info.rootAvailable) {
                androidx.compose.ui.graphics.Color(0xFF2E7D32)
            } else {
                MaterialTheme.colorScheme.error
            },
        )
        InfoRow(
            label = stringResource(R.string.home_provider),
            value = rootManagerName(info.rootManager),
        )
        InfoRow(
            label = stringResource(R.string.home_version),
            value = info.rootVersion?.takeIf { it.isNotBlank() } ?: stringResource(R.string.home_unknown),
        )
    }
}

@Composable
private fun DeviceCard(info: HomeInfo, modifier: Modifier = Modifier) {
    HomeCard(modifier) {
        SectionTitle(stringResource(R.string.home_device_header))
        InfoRow(stringResource(R.string.home_kernel), info.kernelVersion.ifBlank { stringResource(R.string.home_unknown) })
        InfoRow(stringResource(R.string.home_architecture), info.architecture.ifBlank { stringResource(R.string.home_unknown) })
        InfoRow(stringResource(R.string.home_selinux), info.selinux.ifBlank { stringResource(R.string.home_unknown) })
    }
}

@Composable
private fun ModuleStatsCard(info: HomeInfo, modifier: Modifier = Modifier) {
    HomeCard(modifier) {
        SectionTitle(stringResource(R.string.home_modules_header))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                value = info.installedCount.toString(),
                label = stringResource(R.string.home_installed),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = info.updateCount.toString(),
                label = stringResource(R.string.home_updated),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                value = info.activeCount.toString(),
                label = stringResource(R.string.home_active),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = info.disabledCount.toString(),
                label = stringResource(R.string.home_disabled),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StorageCard(info: HomeInfo, modifier: Modifier = Modifier) {
    HomeCard(modifier) {
        SectionTitle(stringResource(R.string.home_storage))
        val usedBytes = info.modulesBytes + info.appBytes
        val fraction = if (info.totalBytes > 0) {
            (usedBytes.toFloat() / info.totalBytes).coerceIn(0f, 1f)
        } else {
            0f
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.home_storage_caption, formatBytes(usedBytes), formatBytes(info.totalBytes)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SupportCard(onOpenUrl: (String) -> Unit, modifier: Modifier = Modifier) {
    HomeCard(modifier) {
        SectionTitle(stringResource(R.string.home_support))
        Text(
            stringResource(R.string.home_support_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LinkText(stringResource(R.string.home_link_zamr), "https://github.com/zelect0r/zamr", onOpenUrl)
            LinkText(stringResource(R.string.home_link_zamrm), "https://github.com/zelect0r/zamrm", onOpenUrl)
            LinkText("☕ " + stringResource(R.string.home_link_kofi), "https://ko-fi.com/zelect0r", onOpenUrl)
        }
    }
}

@Composable
private fun LinkText(label: String, url: String, onOpenUrl: (String) -> Unit) {
    Text(
        label,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clickable { onOpenUrl(url) }
            .padding(4.dp),
    )
}

private fun rootManagerName(manager: RootManager): String = when (manager) {
    RootManager.MAGISK -> "Magisk"
    RootManager.KERNELSU -> "KernelSU"
    RootManager.APATCH -> "APatch"
    RootManager.UNKNOWN -> "-"
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    return when {
        bytes >= 1024L * 1024L * 1024L ->
            String.format(Locale.US, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
        bytes >= 1024L * 1024L ->
            String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        else -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}
